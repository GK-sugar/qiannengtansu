package com.qnct.controller;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.config.RateLimit;
import com.qnct.config.RateLimitStore;
import com.qnct.security.ClientIpUtils;
import com.qnct.service.PassportService;
import com.qnct.service.impl.HashChainServiceImpl;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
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

    private static final Logger log = LoggerFactory.getLogger(PublicController.class);

    private final PassportService passportService;
    private final HashChainServiceImpl hashChain;
    private final JdbcTemplate jdbc;
    private final RateLimitStore rateLimitStore;

    /** 单证书维度尝试窗口：10 分钟内最多 10 次，超出返回 429 */
    private static final int CERT_MAX_ATTEMPTS = 10;
    private static final long CERT_WINDOW_SECONDS = 10 * 60L;

    public PublicController(PassportService passportService, HashChainServiceImpl hashChain,
                            JdbcTemplate jdbc, RateLimitStore rateLimitStore) {
        this.passportService = passportService;
        this.hashChain = hashChain;
        this.jdbc = jdbc;
        this.rateLimitStore = rateLimitStore;
    }

    private boolean certAttemptAllowed(String certNo) {
        return rateLimitStore.tryConsume("cert-verify:" + certNo, CERT_MAX_ATTEMPTS, CERT_WINDOW_SECONDS);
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

    /** 公开验真访问留痕：写 sys_verify_log，并把有效护照扫码写入跨国互认扫描表；失败不阻断验真。 */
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

            if (passportNo == null || passportNo.isBlank()) {
                return;
            }
            String country = firstHeader(request, "CF-IPCountry", "X-Country-Code", "X-Geo-Country");
            if (country.isBlank() || "XX".equalsIgnoreCase(country) || "T1".equalsIgnoreCase(country)) {
                country = "未知";
            }
            if (country.length() > 64) country = country.substring(0, 64);
            String city = firstHeader(request, "CF-IPCity", "X-Geo-City");
            if (city.length() > 80) city = city.substring(0, 80);
            String result = pass ? "VERIFIED" : "DISCREPANCY";
            // 10 分钟内同一护照 + IP + 国家 + 结果只记一条，避免刷新/重放刷屏
            Integer duplicates = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM nat_mutual_scan WHERE deleted=0 AND passport_no=? AND ip=? "
                            + "AND country=? AND verify_result=? "
                            + "AND scan_time >= DATE_SUB(NOW(), INTERVAL 10 MINUTE)",
                    Integer.class, passportNo, ip, country, result);
            if (duplicates == null || duplicates == 0) {
                jdbc.update("INSERT INTO nat_mutual_scan "
                                + "(passport_no, country, city, ip, verify_result, disposition_status, scan_time) "
                                + "VALUES (?,?,?,?,?,?,NOW())",
                        passportNo, country, city.isBlank() ? null : city, ip, result,
                        pass ? "N/A" : "PENDING");
            }
        } catch (Exception e) {
            log.warn("公开验真留痕写入失败，passportNo={}", passportNo, e);
        }
    }

    private String firstHeader(HttpServletRequest request, String... names) {
        for (String name : names) {
            String value = request.getHeader(name);
            if (value != null && !value.isBlank()) {
                return value.trim();
            }
        }
        return "";
    }

    private String passportNoOf(Map<String, Object> out) {
        Object p = out == null ? null : out.get("passport");
        if (p instanceof Map<?, ?> m && m.get("passportNo") != null) {
            return String.valueOf(m.get("passportNo"));
        }
        return null;
    }

    private String clientIp(HttpServletRequest request) {
        return ClientIpUtils.resolve(request);
    }

    /** CBAM 证书公开验真：编号 + 验真码校验，返回证书文件 SHA-256 作为 verify_hash */
    @RateLimit(requests = 20, seconds = 60, key = "public_cert_verify")
    @GetMapping("/verify/cert")
    public Result<Map<String, Object>> verifyCert(@RequestParam String certNo,
                                                  @RequestParam(required = false) String code) {
        String certKey = certNo == null ? "" : certNo.trim().toUpperCase();
        if (certKey.isEmpty()) {
            throw new BizException(400, "证书编号不能为空");
        }
        // 证书编号可枚举：除 IP 限流外，按证书维度再做尝试次数限制，防止验真码爆破
        if (!certAttemptAllowed(certKey)) {
            throw new BizException(429, "该证书验真尝试过于频繁，请 10 分钟后再试");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT c.id, c.cert_no, c.org_id, c.org_name, c.cn_code, c.product_name, c.period_year, c.volume_co2e, "
                        + "c.status, c.issue_time, c.verify_hash, c.verify_code, c.revoke_reason, f.sha256 AS file_sha256 "
                        + "FROM cbam_certificate c LEFT JOIN sys_file f ON f.id=c.pdf_file_id AND f.deleted=0 "
                        + "WHERE c.cert_no=? AND c.deleted=0", certNo);
        if (rows.isEmpty()) {
            out.put("found", false);
            out.put("message", "未找到该证书编号");
            return Result.ok(out);
        }
        Map<String, Object> r = rows.get(0);
        String stored = r.get("verify_hash") == null ? "" : String.valueOf(r.get("verify_hash")).trim();
        String fileSha = r.get("file_sha256") == null ? "" : String.valueOf(r.get("file_sha256")).trim();
        String storedCode = r.get("verify_code") == null ? "" : String.valueOf(r.get("verify_code")).trim();
        String input = code == null ? "" : code.trim().toUpperCase();
        boolean revoked = "REVOKED".equals(r.get("status"));
        boolean codeOk = !input.isEmpty() && input.equalsIgnoreCase(storedCode);
        // 新证书要求 sys_file.sha256 与证书 verify_hash 一致；历史证书 file_sha256 为空时放行
        boolean hashOk = fileSha.isEmpty() || fileSha.equalsIgnoreCase(stored);
        boolean valid = codeOk && !revoked && hashOk;
        String verifyHash = stored.isEmpty() ? fileSha : stored;
        BigDecimal volumeT = r.get("volume_co2e") == null ? BigDecimal.ZERO
                : new BigDecimal(r.get("volume_co2e").toString()).divide(new BigDecimal("1000"), 4, RoundingMode.HALF_UP);
        Long blockSeq = null;
        try {
            blockSeq = jdbc.queryForObject(
                    "SELECT block_seq FROM sys_hash_chain WHERE biz_type='CBAM_CERT' AND biz_id=? "
                            + "ORDER BY block_seq DESC LIMIT 1", Long.class, r.get("id"));
        } catch (Exception e) {
            log.warn("CBAM 证书验真：存证区块查询失败，certId={}", r.get("id"), e);
        }
        String message;
        if (revoked) {
            message = "证书已吊销" + (r.get("revoke_reason") == null ? "" : "：" + r.get("revoke_reason"));
        } else if (input.isEmpty()) {
            message = "请填写证书上的 6 位验真码";
        } else if (!codeOk) {
            message = "验真失败：验真码不匹配";
        } else if (!hashOk) {
            message = "验真失败：证书文件哈希与存证不一致";
        } else {
            message = "验真通过：证书编号与验真码匹配，证书文件 SHA-256 已存证";
        }
        out.put("found", true);
        out.put("valid", valid);
        out.put("certNo", r.get("cert_no"));
        // 6 位验真码作为持有证明：不匹配时不返回企业/产品/数量/哈希等商业详情，只给失败原因
        if (codeOk) {
            out.put("orgName", r.get("org_name"));
            out.put("cnCode", r.get("cn_code"));
            out.put("productName", r.get("product_name"));
            out.put("periodYear", r.get("period_year"));
            out.put("volumeCo2eT", volumeT);
            out.put("status", r.get("status"));
            out.put("issueTime", r.get("issue_time"));
            out.put("verifyHash", verifyHash);
            out.put("blockSeq", blockSeq);
        }
        out.put("message", message);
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