package com.qnct.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.entity.CarbonPassport;
import com.qnct.entity.NatFinalIssue;
import com.qnct.entity.SysHashChain;
import com.qnct.mapper.NatFinalIssueMapper;
import com.qnct.mapper.SysHashChainMapper;
import com.qnct.service.impl.HashChainServiceImpl;
import com.qnct.util.IdGen;
import com.qnct.util.Sha256Util;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 护照签发服务：状态机 + F11 防伪令牌：
 *   verifyToken = SHA-256(护照号 ‖ 随机数 ‖ 盐) 前 48 位
 *   验真页 /api/v1/public/verify/{token} 免登录，可复算哈希链存证。
 */
@Slf4j
@Service
public class PassportService {

    private final HashChainServiceImpl hashChain;
    private final NatFinalIssueMapper finalIssueMapper;
    private final SysHashChainMapper chainMapper;
    private final ObjectMapper objectMapper;

    @Value("${app.hash.salt:QNCT-SITE-SALT-2026}")
    private String hashSalt;

    public PassportService(HashChainServiceImpl hashChain, NatFinalIssueMapper finalIssueMapper,
                           SysHashChainMapper chainMapper, ObjectMapper objectMapper) {
        this.hashChain = hashChain;
        this.finalIssueMapper = finalIssueMapper;
        this.chainMapper = chainMapper;
        this.objectMapper = objectMapper;
    }

    public Map<String, Object> issue(Long orgId, String productName, String standard,
                                     BigDecimal totalCo2e, BigDecimal intensity, String signer) {
        String no = IdGen.passportNo();
        String salt = "QNCT-PASSPORT-SALT-2026";
        String token = Sha256Util.hex(no + ThreadLocalRandom.current().nextLong() + salt).substring(0, 48);
        CarbonPassport p = new CarbonPassport();
        p.setPassportNo(no);
        p.setOrgId(orgId);
        p.setProductName(productName);
        p.setStandard(standard);
        p.setTotalCo2e(totalCo2e);
        p.setIntensity(intensity);
        p.setValidFrom(LocalDate.now());
        p.setValidTo(LocalDate.now().plusYears(1));
        p.setVerifyToken(token);
        p.setSignerName(signer);
        p.setStatus("VALID");
        p.setIssueTime(LocalDateTime.now());
        p.setHashValue(Sha256Util.hex(no + totalCo2e + salt));

        // 上链存证（F10）：护照关键字段快照
        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("passportNo", no);
        snap.put("productName", productName);
        snap.put("standard", standard);
        snap.put("totalCo2e", totalCo2e);
        snap.put("intensity", intensity);
        snap.put("status", "VALID");
        Long blockSeq = null;
        String chainHash = p.getHashValue();
        try {
            var block = hashChain.append("PASSPORT", 1000000041L, no, snap, 3L);
            if (block != null) {
                blockSeq = block.getBlockSeq();
                if (block.getDataHash() != null) chainHash = block.getDataHash();
            }
        } catch (Exception ignored) {
            // 链不可用时不影响发证，blockSeq 留空由调用方处理
        }

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("passportNo", no);
        m.put("verifyToken", token);
        m.put("hashValue", p.getHashValue());
        m.put("hashChainSeq", blockSeq);
        m.put("chainHash", chainHash);
        m.put("validFrom", p.getValidFrom());
        m.put("validTo", p.getValidTo());
        return m;
    }

    /**
     * 公开验真：按 F11 令牌查询真实签发记录（兼容直接用护照编号访问），
     * 再按 F10 复算该护照存证区块并与链上哈希比对。
     */
    public Map<String, Object> verify(String token) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("token", token);
        out.put("checkedAt", LocalDateTime.now().toString());

        NatFinalIssue rec = null;
        try {
            rec = finalIssueMapper.selectOne(new LambdaQueryWrapper<NatFinalIssue>()
                    .eq(NatFinalIssue::getVerifyToken, token)
                    .eq(NatFinalIssue::getStatus, "APPROVED")
                    .last("limit 1"));
            if (rec == null) {
                rec = finalIssueMapper.selectOne(new LambdaQueryWrapper<NatFinalIssue>()
                        .eq(NatFinalIssue::getPassportNo, token.toUpperCase())
                        .eq(NatFinalIssue::getStatus, "APPROVED")
                        .last("limit 1"));
            }
        } catch (Exception e) {
            log.warn("护照验真查询失败：{}", e.getMessage());
        }

        if (rec == null) {
            out.put("valid", false);
            out.put("chainStatus", "NOT_FOUND");
            out.put("reason", "未查询到该令牌对应的有效护照，可能已被撤销或令牌有误");
            out.put("passport", null);
            out.put("blocks", List.of());
            return out;
        }

        List<SysHashChain> chainBlocks = new ArrayList<>();
        try {
            chainBlocks = chainMapper.selectList(new LambdaQueryWrapper<SysHashChain>()
                    .eq(SysHashChain::getBizType, "PASSPORT")
                    .eq(SysHashChain::getBizNo, rec.getPassportNo())
                    .orderByAsc(SysHashChain::getBlockSeq));
        } catch (Exception e) {
            log.warn("护照存证链读取失败：{}", e.getMessage());
        }

        boolean chainOk = !chainBlocks.isEmpty();
        List<Map<String, Object>> blocks = new ArrayList<>();
        String chainHash = null;
        for (SysHashChain b : chainBlocks) {
            boolean ok = verifyBlock(b);
            if (b.getBlockSeq() != null && b.getBlockSeq() > 1) {
                try {
                    SysHashChain prev = chainMapper.selectOne(new LambdaQueryWrapper<SysHashChain>()
                            .eq(SysHashChain::getBlockSeq, b.getBlockSeq() - 1).last("limit 1"));
                    if (prev == null || !prev.getDataHash().equals(b.getPrevHash())) {
                        ok = false;
                    }
                } catch (Exception ignored) {
                    ok = false;
                }
            }
            chainOk &= ok;
            chainHash = b.getDataHash();

            Map<String, Object> item = new LinkedHashMap<>();
            item.put("seq", b.getBlockSeq());
            item.put("name", "护照签发存证");
            item.put("data", payloadText(b.getPayloadJson()));
            item.put("hash", shorten(b.getDataHash()));
            item.put("ok", ok);
            blocks.add(item);
        }
        if (chainBlocks.isEmpty()) {
            chainOk = false;
        }

        LocalDate issueDate = rec.getIssueTime() == null ? LocalDate.now() : rec.getIssueTime().toLocalDate();
        LocalDate validTo = issueDate.plusYears(1);
        boolean expired = LocalDate.now().isAfter(validTo);
        String chainStatus = !chainOk ? "DISCREPANCY" : expired ? "EXPIRED" : "VERIFIED";

        Map<String, Object> passport = new LinkedHashMap<>();
        passport.put("passportNo", rec.getPassportNo());
        passport.put("companyName", rec.getEntName());
        passport.put("productName", rec.getProductName());
        passport.put("period", rec.getPeriod());
        passport.put("standard", "ISO 14067 / EU CBAM");
        passport.put("totalCo2e", rec.getTotalCo2e());
        passport.put("intensity", rec.getIntensity());
        passport.put("validFrom", issueDate.toString());
        passport.put("validTo", validTo.toString());
        passport.put("signer", rec.getSignerName());
        passport.put("status", expired ? "EXPIRED" : rec.getStatus());
        passport.put("issueTime", rec.getIssueTime());

        out.put("valid", chainOk && !expired);
        out.put("chainStatus", chainStatus);
        out.put("chainSeq", rec.getHashChainSeq());
        out.put("chainHash", chainHash);
        out.put("passport", passport);
        out.put("blocks", blocks);
        out.put("scopes", List.of());
        return out;
    }

    private boolean verifyBlock(SysHashChain b) {
        try {
            String payloadHash = Sha256Util.hex(canonical(b.getPayloadJson()) + hashSalt);
            String expected = Sha256Util.hex(hashSalt + b.getPrevHash() + payloadHash);
            return expected.equals(b.getDataHash());
        } catch (Exception e) {
            return false;
        }
    }

    /** MySQL JSON 列会重排键并加空格，需按上链时的 TreeMap 紧凑写法归一化后再算哈希 */
    private String canonical(String json) throws Exception {
        Map<String, Object> map = objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
        return objectMapper.writeValueAsString(new java.util.TreeMap<>(map));
    }

    private String payloadText(String json) {
        try {
            Map<String, Object> map = objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {});
            StringBuilder sb = new StringBuilder();
            new java.util.TreeMap<>(map).forEach((k, v) -> {
                if (sb.length() > 0) sb.append(" ｜ ");
                sb.append(k).append('=').append(v);
            });
            return sb.toString();
        } catch (Exception e) {
            return String.valueOf(json);
        }
    }

    private String shorten(String hash) {
        if (hash == null || hash.length() < 34) return hash;
        return "0x" + hash.substring(0, 26) + "…" + hash.substring(hash.length() - 8);
    }
}