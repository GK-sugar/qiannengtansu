package com.qnct.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.common.BizException;
import com.qnct.entity.CarbonPassport;
import com.qnct.entity.SysHashChain;
import com.qnct.entity.SysOrg;
import com.qnct.mapper.CarbonPassportMapper;
import com.qnct.mapper.SysOrgMapper;
import com.qnct.util.IdGen;
import com.qnct.util.Sha256Util;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class PassportService {

    private final CarbonPassportMapper passportMapper;
    private final SysOrgMapper orgMapper;
    private final HashChainService hashChain;

    public PassportService(CarbonPassportMapper passportMapper, SysOrgMapper orgMapper, HashChainService hashChain) {
        this.passportMapper = passportMapper;
        this.orgMapper = orgMapper;
        this.hashChain = hashChain;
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

    public Map<String, Object> verify(String token) {
        if (token == null || token.isBlank()) {
            throw new BizException(404, "护照不存在或验真令牌无效");
        }
        CarbonPassport passport = passportMapper.selectOne(new LambdaQueryWrapper<CarbonPassport>()
                .eq(CarbonPassport::getVerifyToken, token));
        if (passport == null) {
            throw new BizException(404, "护照不存在或验真令牌无效");
        }
        SysOrg org = orgMapper.selectById(passport.getOrgId());
        List<SysHashChain> blocks = hashChain.listByBiz("PASSPORT", passport.getId());
        boolean chainValid = !blocks.isEmpty()
                && passport.getHashValue() != null
                && passport.getHashValue().equals(blocks.get(blocks.size() - 1).getDataHash())
                && hashChain.verifyAll().stream().allMatch(HashChainService.HashVerifyResult::ok);
        String passportStatus = passportStatus(passport);
        boolean verified = "VALID".equals(passportStatus) && chainValid;

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("token", token);
        Map<String, Object> view = new LinkedHashMap<>();
        view.put("passportNo", passport.getPassportNo());
        view.put("productName", passport.getProductName());
        view.put("companyName", org == null ? "" : org.getName());
        view.put("standard", passport.getStandard());
        view.put("totalCo2e", passport.getTotalCo2e());
        view.put("intensity", passport.getIntensity());
        view.put("validFrom", passport.getValidFrom());
        view.put("validTo", passport.getValidTo());
        view.put("signer", passport.getSignerName());
        result.put("passport", view);
        result.put("passportStatus", passportStatus);
        result.put("chainStatus", chainValid ? "VERIFIED" : "DISCREPANCY");
        result.put("status", verified ? "VERIFIED" : "FAILED");
        result.put("chainHash", blocks.isEmpty() ? "" : blocks.get(blocks.size() - 1).getDataHash());
        result.put("chainSeq", blocks.isEmpty() ? null : blocks.get(blocks.size() - 1).getBlockSeq());
        result.put("checkedAt", LocalDateTime.now());
        return result;
    }

    private String passportStatus(CarbonPassport passport) {
        if (!"VALID".equals(passport.getStatus())) {
            return "REVOKED".equals(passport.getStatus()) ? "REVOKED" : "INVALID";
        }
        LocalDate today = LocalDate.now();
        if (passport.getValidFrom() != null && today.isBefore(passport.getValidFrom())) {
            return "INVALID";
        }
        if (passport.getValidTo() != null && today.isAfter(passport.getValidTo())) {
            return "EXPIRED";
        }
        return "VALID";
    }
}
