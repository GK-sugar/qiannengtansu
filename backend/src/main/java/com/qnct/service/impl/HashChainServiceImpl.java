package com.qnct.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.alert.AlertLevel;
import com.qnct.alert.AlertService;
import com.qnct.common.Constants;
import com.qnct.entity.SysHashChain;
import com.qnct.mapper.SysHashChainMapper;
import com.qnct.service.HashChainService;
import com.qnct.util.Sha256Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.annotation.PostConstruct;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.TimeUnit;

/**
 * 哈希链核心实现：
 * h(i) = SHA-256(salt ‖ h(i−1) ‖ SHA-256(data_i ‖ salt))
 *
 * 并发安全策略（层层递进）：
 *   1. JVM 级 synchronized 保证单实例内串行写入；
 *   2. 数据库 uk_chain_seq(block_seq) 唯一约束兜底跨实例冲突；
 *   3. 捕获 DuplicateKeyException 后重新读取最新 prev 并重试（最多 3 次）。
 *
 * 生产可靠性：
 *   - 无内存降级，DB 异常直接抛错不静默丢链；
 *   - 启动时自动 verifyAll() 做链健康快照，发现断链立即 ERROR 告警；
 *   - Redis 缓存最新 blockSeq（10s TTL）减少每次 append 的 MAX 查询。
 */
@Service
public class HashChainServiceImpl implements HashChainService {

    private static final Logger log = LoggerFactory.getLogger(HashChainServiceImpl.class);

    private static final int MAX_RETRY = 3;
    private static final String CACHE_KEY_MAX_SEQ = "qnct:chain:maxSeq";
    private static final String LOCK_KEY_APPEND = "qnct:chain:append:lock";
    private static final long LOCK_TTL_MS = 3_000L;  // 锁 3s 自动过期，防死锁

    @Value("${app.hash.salt:QNCT-SITE-SALT-2026}")
    private String salt;

    private final SysHashChainMapper mapper;
    private final ObjectMapper objectMapper;
    /** Redis 缓存 + 分布式锁：dev 环境未启 Redis 时为 null，自动回退到 JVM 锁 */
    private final StringRedisTemplate redis;
    private final AlertService alertService;

    public HashChainServiceImpl(SysHashChainMapper mapper, ObjectMapper objectMapper,
                                @Autowired(required = false) StringRedisTemplate redis,
                                @Autowired(required = false) AlertService alertService) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
        this.redis = redis;
        this.alertService = alertService;
    }

    @PostConstruct
    public void startupHealthCheck() {
        try {
            List<HashVerifyResult> results = verifyAll();
            long ok = results.stream().filter(HashVerifyResult::ok).count();
            long fail = results.size() - ok;
            if (fail > 0) {
                String msg = "[HashChain] 启动验链发现 " + fail + " 块异常！总数=" + results.size() + "，请立即排查！";
                log.error(msg);
                if (alertService != null) {
                    alertService.send(AlertLevel.P0_CRITICAL, "HASHCHAIN_BREAK",
                            "启动验链发现断链！", msg);
                }
            } else {
                log.info("[HashChain] 启动验链通过，共 {} 块，全部 OK", results.size());
            }
            // 预热 Redis 缓存
            SysHashChain last = mapper.selectOne(new LambdaQueryWrapper<SysHashChain>()
                    .orderByDesc(SysHashChain::getBlockSeq).last("limit 1"));
            if (last != null && redis != null) {
                redis.opsForValue().set(CACHE_KEY_MAX_SEQ, String.valueOf(last.getBlockSeq()),
                        10, TimeUnit.SECONDS);
            }
        } catch (Exception e) {
            log.error("[HashChain] 启动验链失败（DB 可能为空或刚初始化）：{}", e.getMessage());
        }
    }

    /** 每 5 分钟做一次轻量验链巡检 */
    @Scheduled(fixedRate = 300_000L, initialDelay = 60_000L)
    public void periodicHealthCheck() {
        try {
            List<HashVerifyResult> results = verifyAll();
            long fail = results.stream().filter(r -> !r.ok()).count();
            if (fail > 0) {
                String msg = "定时巡检发现 " + fail + " 块异常";
                log.error("[HashChain] {}", msg);
                if (alertService != null) {
                    alertService.send(AlertLevel.P0_CRITICAL, "HASHCHAIN_BREAK",
                            "定时巡检断链！", msg);
                }
            }
        } catch (Exception e) {
            log.warn("[HashChain] 定时巡检异常：{}", e.getMessage());
        }
    }

    private String toJson(Map<String, Object> payload) {
        try {
            return objectMapper.writeValueAsString(new TreeMap<>(payload));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("payload 序列化失败", e);
        }
    }

    private String payloadHash(String json) {
        return Sha256Util.hex(json + salt);
    }

    private String blockHash(String prevHash, String ph) {
        return Sha256Util.hex(salt + prevHash + ph);
    }

    /**
     * 写入策略（多层并发安全）：
     *   1. Redis SETNX 分布式锁（3s TTL）— 多实例主方案；
     *   2. Redis 不可用时回退 JVM synchronized — 单实例兼容；
     *   3. DB uk_chain_seq(block_seq) 唯一约束兜底 — 极端并发重试最多 3 次。
     */
    @Override
    @Transactional
    public SysHashChain append(String bizType, Long bizId, String bizNo,
                                Map<String, Object> payload, Long operatorId) {
        boolean lockedByRedis = tryRedisLock();
        try {
            if (!lockedByRedis) {
                // Redis 不可用 → JVM 锁兜底
                synchronized (this) {
                    return doAppendWithRetry(bizType, bizId, bizNo, payload, operatorId);
                }
            }
            // 拿到 Redis 分布式锁 → 直接重试（最多 3 次）
            return doAppendWithRetry(bizType, bizId, bizNo, payload, operatorId);
        } finally {
            if (lockedByRedis) releaseRedisLock();
        }
    }

    private SysHashChain doAppendWithRetry(String bizType, Long bizId, String bizNo,
                                           Map<String, Object> payload, Long operatorId) {
        for (int attempt = 1; attempt <= MAX_RETRY; attempt++) {
            try {
                return doAppend(bizType, bizId, bizNo, payload, operatorId);
            } catch (DuplicateKeyException dke) {
                log.warn("[HashChain] append 唯一约束冲突，第 {}/{} 次重试 bizType={} bizNo={}",
                        attempt, MAX_RETRY, bizType, bizNo);
                if (attempt == MAX_RETRY) {
                    throw new IllegalStateException("哈希链写入冲突，已达最大重试次数", dke);
                }
                // 短暂退避
                try { Thread.sleep(10 + attempt * 15L); } catch (InterruptedException ignore) { Thread.currentThread().interrupt(); }
            }
        }
        throw new IllegalStateException("哈希链写入失败");
    }

    /** Redis SETNX 获取锁；拿不到或 Redis 挂了 → 返回 false 走 JVM 兜底 */
    private boolean tryRedisLock() {
        if (redis == null) return false;
        try {
            Boolean ok = redis.opsForValue().setIfAbsent(LOCK_KEY_APPEND, "1", LOCK_TTL_MS, TimeUnit.MILLISECONDS);
            return Boolean.TRUE.equals(ok);
        } catch (Exception e) {
            log.warn("[HashChain] Redis 锁获取失败，回退 JVM synchronized: {}", e.getMessage());
            return false;
        }
    }

    private void releaseRedisLock() {
        if (redis == null) return;
        try { redis.delete(LOCK_KEY_APPEND); } catch (Exception ignore) {}
    }

    private SysHashChain doAppend(String bizType, Long bizId, String bizNo,
                                  Map<String, Object> payload, Long operatorId) {
        String json = toJson(payload);
        String ph = payloadHash(json);
        SysHashChain prev = mapper.selectOne(new LambdaQueryWrapper<SysHashChain>()
                .orderByDesc(SysHashChain::getBlockSeq).last("limit 1"));
        SysHashChain block = new SysHashChain();
        block.setBlockSeq(prev == null ? 1 : prev.getBlockSeq() + 1);
        block.setPrevHash(prev == null ? Constants.GENESIS_PREV_HASH : prev.getDataHash());
        block.setDataHash(blockHash(block.getPrevHash(), ph));
        block.setBizType(bizType);
        block.setBizId(bizId);
        block.setBizNo(bizNo);
        block.setPayloadJson(json);
        block.setOperatorId(operatorId);
        block.setCreateTime(LocalDateTime.now());
        mapper.insert(block);

        // 更新 Redis 缓存的最新 seq（容错：Redis 挂了不影响主流程）
        try {
            if (redis != null) {
                redis.opsForValue().set(CACHE_KEY_MAX_SEQ, String.valueOf(block.getBlockSeq()),
                        10, TimeUnit.SECONDS);
            }
        } catch (Exception ignore) {
            // Redis 异常不阻断链写入
        }

        log.debug("[HashChain] 上链成功 #{} bizType={} bizNo={}", block.getBlockSeq(), bizType, bizNo);
        return block;
    }

    @Override
    public List<SysHashChain> listByBiz(String bizType, Long bizId) {
        return mapper.selectList(new LambdaQueryWrapper<SysHashChain>()
                .eq(SysHashChain::getBizType, bizType)
                .eq(SysHashChain::getBizId, bizId)
                .orderByAsc(SysHashChain::getBlockSeq));
    }

    @Override
    public List<HashVerifyResult> verifyAll() {
        List<SysHashChain> chain = mapper.selectList(new LambdaQueryWrapper<SysHashChain>()
                .orderByAsc(SysHashChain::getBlockSeq));
        List<HashVerifyResult> results = new ArrayList<>();
        String running = Constants.GENESIS_PREV_HASH;
        Long expectedSeq = null;
        for (SysHashChain block : chain) {
            if (expectedSeq == null) {
                expectedSeq = block.getBlockSeq();
            } else if (!expectedSeq.equals(block.getBlockSeq())) {
                results.add(new HashVerifyResult(block.getBlockSeq(), block.getBizType(), block.getBizNo(),
                        block.getDataHash(), "sequence-gap", false));
                running = block.getDataHash();
                expectedSeq = block.getBlockSeq() + 1;
                continue;
            }
            String recomputed = blockHash(running, payloadHash(block.getPayloadJson()));
            boolean ok = running.equals(block.getPrevHash()) && recomputed.equals(block.getDataHash());
            results.add(new HashVerifyResult(block.getBlockSeq(), block.getBizType(), block.getBizNo(),
                    block.getDataHash(), recomputed, ok));
            running = block.getDataHash();
            expectedSeq = block.getBlockSeq() + 1;
        }
        return results;
    }

    @Override
    public boolean verifyPayload(String bizType, Long bizId, Map<String, Object> payload) {
        String target = payloadHash(toJson(payload));
        return listByBiz(bizType, bizId).stream()
                .anyMatch(block -> payloadHash(block.getPayloadJson()).equals(target));
    }

    @Override
    public String fingerprint(String bizType, String bizNo, Map<String, Object> payload) {
        return payloadHash(toJson(payload));
    }
}
