package com.qnct.controller;

import com.qnct.common.Result;
import com.qnct.config.RateLimit;
import com.qnct.service.PassportService;
import com.qnct.service.impl.HashChainServiceImpl;
import com.qnct.util.Sha256Util;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 公开接口（免登录）：
 *  /verify/{token} 扫码验真页：护照信息 + 存证哈希 + 篡改判定（F10/F11）
 *  /verify/cert     CBAM 证书公开验真：证书编号 + 验真码 → 复算 verify_hash
 */
@RestController
@RequestMapping("/api/v1/public")
public class PublicController {

    private final PassportService passportService;
    private final HashChainServiceImpl hashChain;
    private final JdbcTemplate jdbc;

    public PublicController(PassportService passportService, HashChainServiceImpl hashChain, JdbcTemplate jdbc) {
        this.passportService = passportService;
        this.hashChain = hashChain;
        this.jdbc = jdbc;
    }

    @RateLimit(requests = 20, seconds = 60, key = "public_verify")
    @GetMapping("/verify/{token}")
    public Result<Map<String, Object>> verify(@PathVariable String token, HttpServletRequest request) {
        Map<String, Object> out;
        try {
            out = passportService.verify(token);
        } catch (RuntimeException e) {
            logVerify(token, null, false, request);
            throw e;
        }
        logVerify(token, passportNoOf(out), "VERIFIED".equals(String.valueOf(out.get("status"))), request);
        return Result.ok(out);
    }

    /** 公开验真访问留痕：只记录结果与来源，不改变验真返回；日志失败不阻断验真。 */
    private void logVerify(String token, String passportNo, boolean pass, HttpServletRequest request) {
        try {
            String t = token == null ? "" : (token.length() > 64 ? token.substring(0, 64) : token);
            String ua = request.getHeader("User-Agent");
            if (ua != null && ua.length() > 255) ua = ua.substring(0, 255);
            String ip = clientIp(request);
            if (ip.length() > 64) ip = ip.substring(0, 64);
            jdbc.update("INSERT INTO sys_verify_log (passport_id, passport_no, verify_token, result, ip, user_agent) "
                            + "VALUES (NULL, ?, ?, ?, ?, ?)",
                    passportNo, t, pass ? "PASS" : "FAIL", ip, ua);
        } catch (Exception ignored) {
        }
    }

    private String passportNoOf(Map<String, Object> out) {
        Object p = out == null ? null : out.get("passport");
        if (p instanceof Map<?, ?> m && m.get("passportNo") != null) {
            return String.valueOf(m.get("passportNo"));
        }
        return null;
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            int comma = forwarded.indexOf(',');
            return (comma > 0 ? forwarded.substring(0, comma) : forwarded).trim();
        }
        return request.getRemoteAddr() == null ? "" : request.getRemoteAddr();
    }

    /** CBAM 证书公开验真：编号 + 验真码复算 SHA-256，与签发时 verify_hash 比对 */
    @RateLimit(requests = 20, seconds = 60, key = "public_cert_verify")
    @GetMapping("/verify/cert")
    public Result<Map<String, Object>> verifyCert(@RequestParam String certNo,
                                                  @RequestParam(required = false) String code) {
        Map<String, Object> out = new LinkedHashMap<>();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id, cert_no, org_id, org_name, cn_code, product_name, period_year, volume_co2e, "
                        + "status, issue_time, verify_hash, verify_code, revoke_reason "
                        + "FROM cbam_certificate WHERE cert_no=? AND deleted=0", certNo);
        if (rows.isEmpty()) {
            out.put("found", false);
            out.put("message", "未找到该证书编号");
            return Result.ok(out);
        }
        Map<String, Object> r = rows.get(0);
        String stored = r.get("verify_hash") == null ? "" : String.valueOf(r.get("verify_hash"));
        String input = code == null ? "" : code.trim().toUpperCase();
        String expected = Sha256Util.hex(certNo + "|" + input + "|" + r.get("period_year")
                + "|" + r.get("org_id") + "|CBAM");
        boolean revoked = "REVOKED".equals(r.get("status"));
        boolean valid = !input.isEmpty() && expected.equalsIgnoreCase(stored) && !revoked;
        BigDecimal volumeT = r.get("volume_co2e") == null ? BigDecimal.ZERO
                : new BigDecimal(r.get("volume_co2e").toString()).divide(new BigDecimal("1000"), 4, RoundingMode.HALF_UP);
        Long blockSeq = null;
        try {
            blockSeq = jdbc.queryForObject(
                    "SELECT block_seq FROM sys_hash_chain WHERE biz_type='CBAM_CERT' AND biz_id=? "
                            + "ORDER BY block_seq DESC LIMIT 1", Long.class, r.get("id"));
        } catch (Exception ignored) {
        }
        out.put("found", true);
        out.put("valid", valid);
        out.put("certNo", r.get("cert_no"));
        out.put("orgName", r.get("org_name"));
        out.put("cnCode", r.get("cn_code"));
        out.put("productName", r.get("product_name"));
        out.put("periodYear", r.get("period_year"));
        out.put("volumeCo2eT", volumeT);
        out.put("status", r.get("status"));
        out.put("issueTime", r.get("issue_time"));
        out.put("verifyHash", stored);
        out.put("blockSeq", blockSeq);
        out.put("message", revoked ? "证书已吊销" + (r.get("revoke_reason") == null ? "" : "：" + r.get("revoke_reason"))
                : (valid ? "验真通过：证书编号与验真码匹配，且已在哈希链存证"
                : (input.isEmpty() ? "请填写证书上的 6 位验真码" : "验真失败：验真码不匹配或证书状态异常")));
        return Result.ok(out);
    }

    /** 公开公式示例（编号与前端 formulas.ts 的 F1–F13 完全一致） */
    @GetMapping("/formulas")
    public Result<List<Map<String, String>>> formulas() {
        return Result.ok(List.of(
                Map.of("no", "F1", "name", "碳排放基本公式", "formula", "E = AD × EF × GWP"),
                Map.of("no", "F2", "name", "化石燃料燃烧排放", "formula", "E = FC × NCV × CC × OF × 44/12"),
                Map.of("no", "F3", "name", "外购电力隐含排放", "formula", "E = 用电量 × 电网因子 ÷ 1000"),
                Map.of("no", "F4", "name", "运输环节排放", "formula", "E = Σ(载重 × 里程) × 运输因子"),
                Map.of("no", "F5", "name", "总量与碳强度", "formula", "E总 = Σ范围1 + Σ范围2 + Σ范围3；I = E总 ÷ Q产品"),
                Map.of("no", "F6", "name", "智能初审异常波动", "formula", "r = |X本期 − X基准| ÷ max(X基准, ε)"),
                Map.of("no", "F7", "name", "绿色金融信誉分", "formula", "S = 40×完整度 + 25×及时性 + 20×稳定性 + 15×合规"),
                Map.of("no", "F8", "name", "预授信额度", "formula", "Q = Q基准 × k等级"),
                Map.of("no", "F9", "name", "打卡离场判定", "formula", "d = 2R·asin(√(sin²Δφ/2 + cosφ1cosφ2sin²Δλ/2))"),
                Map.of("no", "F10", "name", "哈希链防篡改", "formula", "hᵢ = SHA256(hᵢ₋₁ ‖ dataᵢ ‖ salt)"),
                Map.of("no", "F11", "name", "护照验真签名", "formula", "token = SHA256(passport_no + \":\" + site_salt) 取前 16 位"),
                Map.of("no", "F12", "name", "大屏热力分级", "formula", "等级 = f(市州排放 ÷ 全省总量)，五级分位着色"),
                Map.of("no", "F13", "name", "CBAM 关税影响测算", "formula", "影响额 ≈ Q出口 × I产品 × (1 − f免费配额) × R税率")));
    }
}