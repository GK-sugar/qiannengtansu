package com.qnct.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.common.BizException;
import com.qnct.entity.CarbonPassport;
import com.qnct.entity.SysHashChain;
import com.qnct.entity.SysOrg;
import com.qnct.mapper.CarbonPassportMapper;
import com.qnct.mapper.SysOrgMapper;
import com.qnct.security.SecurityUtils;
import com.qnct.util.IdGen;
import com.qnct.util.Sha256Util;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

@Service
public class PassportService {

    private static final Logger log = LoggerFactory.getLogger(PassportService.class);

    private final CarbonPassportMapper passportMapper;
    private final SysOrgMapper orgMapper;
    private final HashChainService hashChain;
    private final String salt;

    public PassportService(CarbonPassportMapper passportMapper, SysOrgMapper orgMapper,
                           HashChainService hashChain,
                           @Value("${app.hash.salt:QNCT-SITE-SALT-2026}") String salt) {
        this.passportMapper = passportMapper;
        this.orgMapper = orgMapper;
        this.hashChain = hashChain;
        this.salt = salt;
    }

    /**
     * 签发护照：入参使用 kgCO2e（产品/护照存储基准）。先落库拿到真实主键，
     * 再以该主键作为哈希链 bizId 上链，最后把链上 data_hash 回写为护照锚点。
     * 链写入失败时整单回滚，避免“有令牌、无存证”的护照。
     */
    @Transactional(rollbackFor = Exception.class)
    public Map<String, Object> issue(Long orgId, Long applicationId, String productName, String standard,
                                     BigDecimal totalCo2eKg, BigDecimal intensityKg, String signer, Long operatorId) {
        if (applicationId == null) {
            throw new BizException(400, "护照签发缺少关联申请单");
        }
        String no = IdGen.passportNo();
        String tokenSalt = "QNCT-PASSPORT-SALT-2026";
        String token = Sha256Util.hex(no + ThreadLocalRandom.current().nextLong() + tokenSalt).substring(0, 48);
        LocalDateTime now = LocalDateTime.now();
        CarbonPassport p = new CarbonPassport();
        p.setPassportNo(no);
        p.setApplicationId(applicationId);
        p.setOrgId(orgId);
        p.setProductName(productName);
        p.setStandard(standard);
        p.setTotalCo2e(totalCo2eKg);
        p.setIntensity(intensityKg);
        p.setValidFrom(now.toLocalDate());
        p.setValidTo(now.toLocalDate().plusYears(1));
        p.setVerifyToken(token);
        p.setSignerName(signer);
        p.setStatus("VALID");
        p.setIssueTime(now);
        p.setCreateTime(now);

        Map<String, Object> snap = new LinkedHashMap<>();
        snap.put("passportNo", no);
        snap.put("productName", productName);
        snap.put("standard", standard);
        snap.put("totalCo2e", totalCo2eKg);
        snap.put("intensity", intensityKg);
        snap.put("status", "VALID");

        // 先落库生成真实护照主键；公开验真按 carbon_passport.id 对账链块，bizId 不能再用固定值
        passportMapper.insert(p);

        var block = appendPassportBlock(p, no, snap, operatorId);
        // F10 锚点：hash_value 即链上区块 data_hash，公开验真按此对账
        p.setHashValue(block.getDataHash());
        passportMapper.updateById(p);

        Map<String, Object> m = new LinkedHashMap<>();
        m.put("passportId", p.getId());
        m.put("passportNo", no);
        m.put("verifyToken", token);
        m.put("hashValue", p.getHashValue());
        m.put("hashChainSeq", block.getBlockSeq());
        m.put("chainHash", block.getDataHash());
        m.put("validFrom", p.getValidFrom());
        m.put("validTo", p.getValidTo());
        return m;
    }

    private SysHashChain appendPassportBlock(CarbonPassport p, String no,
                                             Map<String, Object> snap, Long operatorId) {
        SysHashChain block;
        try {
            block = hashChain.append("PASSPORT", p.getId(), no, snap, operatorId);
        } catch (RuntimeException e) {
            log.error("护照哈希链存证失败，passportNo={} passportId={}", no, p.getId(), e);
            throw new BizException(500, "护照哈希链存证失败，签发已回滚，请稍后重试");
        }
        if (block == null || block.getDataHash() == null) {
            throw new BizException(500, "护照哈希链存证失败，签发已回滚");
        }
        return block;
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
        // 只校验该护照自身 blocks 的链内一致性，不依赖系统其他链块
        boolean selfChainOk = verifyBlocksLocal(blocks);
        boolean headMatches = !blocks.isEmpty()
                && passport.getHashValue() != null
                && passport.getHashValue().equals(blocks.get(blocks.size() - 1).getDataHash());
        boolean chainValid = !blocks.isEmpty() && selfChainOk && headMatches;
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

    /**
     * 仅针对该护照自身的 blocks 做局部一致性校验：
     *  - 每块 dataHash 可由 (salt + prevHash + payloadHash) 重算得到；
     *  - 若有多块，块与块之间 prevHash → dataHash 链应闭合。
     * 注：不校验首块 prevHash 是否等于创世哈希，因为首块的 prevHash
     *     可能指向全局链中其他 biz 的 block（演示数据常见）。
     */
    private boolean verifyBlocksLocal(List<SysHashChain> blocks) {
        if (blocks == null || blocks.isEmpty()) return false;
        for (SysHashChain block : blocks) {
            String recomputed = Sha256Util.hex(salt + block.getPrevHash() + payloadHash(block.getPayloadJson()));
            if (!recomputed.equals(block.getDataHash())) {
                return false;
            }
        }
        // 多块场景：块间闭合校验
        for (int i = 1; i < blocks.size(); i++) {
            String prevDataHash = blocks.get(i - 1).getDataHash();
            String curPrevHash = blocks.get(i).getPrevHash();
            if (prevDataHash == null || !prevDataHash.equals(curPrevHash)) {
                return false;
            }
        }
        return true;
    }

    private String payloadHash(String json) {
        return Sha256Util.hex(json + salt);
    }
}
