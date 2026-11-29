package com.qnct.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.common.Constants;
import com.qnct.entity.SysHashChain;
import com.qnct.mapper.SysHashChainMapper;
import com.qnct.service.HashChainService;
import com.qnct.util.Sha256Util;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class HashChainServiceImpl implements HashChainService {

    @Value("${app.hash.salt:QNCT-SITE-SALT-2026}")
    private String salt;

    private final SysHashChainMapper mapper;
    private final ObjectMapper objectMapper;

    public HashChainServiceImpl(SysHashChainMapper mapper, ObjectMapper objectMapper) {
        this.mapper = mapper;
        this.objectMapper = objectMapper;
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

    @Override
    @Transactional
    public synchronized SysHashChain append(String bizType, Long bizId, String bizNo,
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
