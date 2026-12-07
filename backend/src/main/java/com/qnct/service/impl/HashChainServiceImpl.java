package com.qnct.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.alert.AlertLevel;
import com.qnct.alert.AlertService;
import com.qnct.common.BizException;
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
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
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
 * 并发安全策略：
 *   - 数据库单行序列表 sys_chain_sequence 作为唯一串行点；
 *   - append 在事务内 SELECT ... FOR UPDATE 锁住序列行，分配 block_seq 后再读写链；
 *   - uk_chain_seq 唯一约束仅作为外部写入的兜底，冲突时校正序列并重试；
 *   - Redis 只做最新序号缓存，不作为锁，Redis 故障不影响链写入。
 *
 * 生产可靠性：
 *   - 无内存降级，DB 异常直接抛错不静默丢链；
 *   - 启动时自动 verifyAll() 做链健康快照，发现断链立即 ERROR 告警；
 *   - Redis 缓存最新 blockSeq（10s TTL）减少查询开销。
 */
@Service
public class HashChainServiceImpl implements HashChainService {

    private static final Logger log = LoggerFactory.getLogger(HashChainServiceImpl.class);

    private static final int MAX_RETRY = 3;
    private static final String CACHE_KEY_MAX_SEQ = "qnct:chain:maxSeq";

    @Value("${app.hash.salt:QNCT-SITE-SALT-2026}")
    private String salt;

    private final SysHashChainMapper mapper;
    private final ObjectMapper objectMapper;
    private final JdbcTemplate jdbc;
    /** Redis 仅做最新序号缓存；不作为分布式锁 */
    private final StringRedisTemplate redis;
    private final AlertService alertService;

    public HashChainServiceImpl(SysHashChainMapper mapper, ObjectMapper objectMapper, JdbcTemplate jdbc,
                                @Autowired(required = false) StringRedisTemplate redis,
                                @Autowired(required = false) AlertService alertService) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
        this.jdbc = jdbc;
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
     * 写入策略：数据库序列表是唯一串行点。
     *   1. 事务内 SELECT next_seq ... FOR UPDATE 锁住序列行；
     *   2. 自增 next_seq，读取最后一个区块；
     *   3. 插入区块；uk_chain_seq 仅作为外部写入兜底。
     */
    @Override
    @Transactional
    public SysHashChain append(String bizType, Long bizId, String bizNo,
                                Map<String, Object> payload, Long operatorId) {
        return doAppendWithRetry(bizType, bizId, bizNo, payload, operatorId);
    }

    private SysHashChain doAppendWithRetry(String bizType, Long bizId, String bizNo,
                                           Map<String, Object> payload, Long operatorId) {
        for (int attempt = 1; attempt <= MAX_RETRY; attempt++) {
            try {
                return doAppend(bizType, bizId, bizNo, payload, operatorId);
            } catch (DuplicateKeyException dke) {
                log.warn("[HashChain] append 唯一约束冲突，第 {}/{} 次重试 bizType={} bizNo={}",
                        attempt, MAX_RETRY, bizType, bizNo);
                resyncSequence();
                if (attempt == MAX_RETRY) {
                    throw new IllegalStateException("哈希链写入冲突，已达最大重试次数", dke);
                }
                // 短暂退避
                try { Thread.sleep(10 + attempt * 15L); } catch (InterruptedException ignore) { Thread.currentThread().interrupt(); }
            } catch (PessimisticLockingFailureException ple) {
                // 行锁等待超时 / 死锁：序列行锁在高并发下可能出现短时争用
                log.warn("[HashChain] append 锁等待失败，第 {}/{} 次重试 bizType={} bizNo={}：{}",
                        attempt, MAX_RETRY, bizType, bizNo, ple.getMessage());
                resyncSequence();
                if (attempt == MAX_RETRY) {
                    throw new BizException(409, "哈希链写入繁忙，请稍后重试");
                }
                try { Thread.sleep(20L * attempt); } catch (InterruptedException ignore) { Thread.currentThread().interrupt(); }
            }
        }
        throw new IllegalStateException("哈希链写入失败");
    }

    /**
     * 外部写入或历史数据导致序列落后时，把 next_seq 校正到 MAX(block_seq)+1。
     * 使用 UPDATE 写操作读取最新已提交值，避免 REPEATABLE READ 快照问题。
     */
    private void resyncSequence() {
        jdbc.update("UPDATE sys_chain_sequence "
                + "SET next_seq = GREATEST(next_seq, "
                + "(SELECT COALESCE(MAX(block_seq), 0) + 1 FROM sys_hash_chain)) "
                + "WHERE id = 1");
    }

    private SysHashChain doAppend(String bizType, Long bizId, String bizNo,
                                  Map<String, Object> payload, Long operatorId) {
        Long seq;
        try {
            seq = jdbc.queryForObject(
                    "SELECT next_seq FROM sys_chain_sequence WHERE id = 1 FOR UPDATE", Long.class);
        } catch (org.springframework.dao.EmptyResultDataAccessException e) {
            throw new IllegalStateException("哈希链序号未初始化，请检查 sys_chain_sequence", e);
        }
        if (seq == null || seq <= 0) {
            throw new IllegalStateException("哈希链序号非法: " + seq);
        }
        jdbc.update("UPDATE sys_chain_sequence SET next_seq = next_seq + 1 WHERE id = 1");

        String json = toJson(payload);
        String ph = payloadHash(json);
        // 关键：REPEATABLE READ 下普通 SELECT 复用事务开始时的快照，并发时会读到旧链尾导致分叉；
        // 这里用锁定读，始终拿最新已提交的链尾。
        SysHashChain prev = mapper.selectOne(new LambdaQueryWrapper<SysHashChain>()
                .orderByDesc(SysHashChain::getBlockSeq).last("limit 1 FOR UPDATE"));
        if (prev != null && prev.getBlockSeq() >= seq) {
            // 序列落后于链（外部写入/历史数据），校正后重试
            throw new DuplicateKeyException("sequence behind chain: seq=" + seq + ", max=" + prev.getBlockSeq());
        }
        SysHashChain block = new SysHashChain();
        block.setBlockSeq(seq);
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
