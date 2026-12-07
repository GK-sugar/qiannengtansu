package com.qnct.controller;

import com.qnct.audit.AuditLogWriter;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.config.RateLimit;
import com.qnct.entity.SysAuditLog;
import com.qnct.security.DataScopeContext;
import com.qnct.security.LoginUser;
import com.qnct.security.SecurityUtils;
import com.qnct.service.FileService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 文件下载/上传（需登录）：交付物文件的统一出入口。
 * 下载按 sys_file 登记路径读真实字节；企业角色只能下载本机构文件，gov 市州账号按归属市州校验。
 */
@RestController
@RequestMapping("/api/v1/files")
public class FileController {

    private static final Logger log = LoggerFactory.getLogger(FileController.class);
    private static final Set<String> ALLOWED_EXT = Set.of(
            "pdf", "png", "jpg", "jpeg", "csv", "txt", "xls", "xlsx", "doc", "docx");

    private final FileService files;
    private final JdbcTemplate jdbc;
    private final AuditLogWriter auditWriter;

    public FileController(FileService files, JdbcTemplate jdbc, AuditLogWriter auditWriter) {
        this.files = files;
        this.jdbc = jdbc;
        this.auditWriter = auditWriter;
    }

    /**
     * 通用上传（整改证据、扫描件等）。
     * 不在客户端请求里触发哈希链写入：存证业务由核算/报告/签章等后端流程按真实业务对象自行上链。
     */
    @PostMapping("/upload")
    @RateLimit(requests = 20, seconds = 60, key = "files:upload")
    public Result<Map<String, Object>> upload(@RequestParam("file") MultipartFile file,
                                              @RequestParam(defaultValue = "MISC") String bizType,
                                              @RequestParam(required = false) Long bizId) {
        if (file == null || file.isEmpty()) {
            throw new BizException(400, "上传文件为空");
        }
        LoginUser lu = SecurityUtils.current();
        String name = file.getOriginalFilename() == null ? "upload.bin" : file.getOriginalFilename();
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception e) {
            log.warn("读取上传文件流失败，fileName={} size={}", name, file.getSize(), e);
            throw new BizException(400, "读取上传文件失败，请重新上传");
        }
        validateUpload(name, bytes);
        var stored = files.store(bizType.toUpperCase(), bizId, name, ext(name), bytes,
                lu.getOrgId(), lu.getId());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fileId", stored.id());
        m.put("name", stored.fileName());
        m.put("size", stored.size());
        m.put("sha256", stored.sha256());
        return Result.ok(m);
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable long id) {
        LoginUser lu = SecurityUtils.current();
        Map<String, Object> meta;
        try {
            meta = files.find(id);
            String roleKey = lu.getRoleKey();
            String bizType = meta.get("biz_type") == null ? "" : String.valueOf(meta.get("biz_type"));
            boolean privileged = "admin".equals(roleKey) || "gov".equals(roleKey) || "national".equals(roleKey);
            // 注册资质附件由公开入口上传，sys_file.org_id 为空；必须只允许监管端下载，
            // 否则任意登录企业/机构都可通过自增 fileId 枚举并下载他人的营业执照。
            if ("REG_LICENSE".equalsIgnoreCase(bizType) && !privileged) {
                throw new BizException(403, "无权下载注册资质文件");
            }
            Object orgId = meta.get("org_id");
            // 企业/核查机构遇到无归属文件默认拒绝，避免凭自增 fileId 下载公开上传或其他无主文件
            boolean restrictedRole = "enterprise".equals(roleKey) || "agency".equals(roleKey);
            if (restrictedRole && orgId == null) {
                throw new BizException(403, "文件无归属，禁止下载");
            }
            // 市州 gov 账号只能下载本市州企业文件
            String city = "gov".equals(roleKey) ? DataScopeContext.regionCity() : null;
            if (city != null) {
                if (orgId == null) {
                    throw new BizException(403, "文件无归属，禁止下载");
                }
                Long ownerId = orgId instanceof Number number ? number.longValue()
                        : Long.valueOf(String.valueOf(orgId));
                List<String> orgCities = jdbc.queryForList(
                        "SELECT city FROM sys_org WHERE id=? AND deleted=0", String.class, ownerId);
                if (orgCities.isEmpty() || !city.equals(orgCities.get(0))) {
                    throw new BizException(403, "无权下载其他市州企业的文件");
                }
            }
            boolean sameOrg = orgId != null && String.valueOf(orgId).equals(String.valueOf(lu.getOrgId()));
            boolean ownerEnterprise = "enterprise".equals(roleKey) && sameOrg;
            // CBAM 证书仅签发端（国家级/超管）与证书所属企业可下载
            if ("CBAM_CERT".equalsIgnoreCase(bizType)) {
                boolean issuer = "admin".equals(roleKey) || "national".equals(roleKey);
                if (!issuer && !ownerEnterprise) {
                    throw new BizException(403, "无权下载该证书文件");
                }
            } else if ("enterprise".equals(roleKey) && orgId != null && !sameOrg) {
                throw new BizException(403, "无权下载其他机构的文件");
            }
            // 核查机构：仅可下载本机构文件，或被指派数据包所引用的文件
            if ("agency".equals(roleKey) && !sameOrg && !files.isAgencyPackageFile(id, lu.getOrgId())) {
                throw new BizException(403, "无权下载该文件");
            }
            byte[] bytes = files.read(meta);
            auditDownload(lu, id, 200, true);
            String name = String.valueOf(meta.get("file_name"));
            String cd = org.springframework.http.ContentDisposition.attachment()
                    .filename(name, java.nio.charset.StandardCharsets.UTF_8).build().toString();
            return ResponseEntity.ok()
                    .header(HttpHeaders.CONTENT_DISPOSITION, cd)
                    .contentType(guessType(name))
                    .body(bytes);
        } catch (BizException e) {
            auditDownload(lu, id, e.getCode(), false);
            throw e;
        }
    }

    private void auditDownload(LoginUser lu, long id, int status, boolean success) {
        try {
            SysAuditLog row = new SysAuditLog();
            row.setUserId(lu.getId());
            row.setUsername(lu.getUsername());
            row.setRealName(lu.getRealName());
            row.setOrgId(lu.getOrgId());
            row.setModule("FILE");
            row.setAction("DOWNLOAD");
            row.setResourceType("SYS_FILE");
            row.setResourceId(id);
            row.setMethod("GET");
            row.setUrl("/api/v1/files/" + id + "/download");
            row.setResponseStatus(status);
            row.setResult(success ? "SUCCESS" : "FAIL");
            row.setDurationMs(0);
            row.setOperateTime(LocalDateTime.now());
            auditWriter.persist(row, null);
        } catch (Exception e) {
            log.warn("文件下载审计写入失败 fileId={}: {}", id, e.getMessage());
        }
    }

    /** 扩展名白名单 + 魔数校验，拒绝 HTML/可执行文件与改扩展名伪装。 */
    private void validateUpload(String name, byte[] bytes) {
        String ext = ext(name);
        if (!ALLOWED_EXT.contains(ext)) {
            throw new BizException(400, "不支持的文件类型：" + ext);
        }
        boolean ok = switch (ext) {
            case "pdf" -> startsWith(bytes, "%PDF-".getBytes(java.nio.charset.StandardCharsets.US_ASCII));
            case "png" -> startsWith(bytes, new byte[]{(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A});
            case "jpg", "jpeg" -> startsWith(bytes, new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
            case "xlsx", "docx" -> startsWith(bytes, new byte[]{'P', 'K', 0x03, 0x04});
            case "xls", "doc" -> startsWith(bytes, new byte[]{(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0,
                    (byte) 0xA1, (byte) 0xB1, 0x1A, (byte) 0xE1});
            case "csv", "txt" -> !looksLikeHtml(bytes);
            default -> false;
        };
        if (!ok) {
            throw new BizException(400, "文件内容与扩展名不符或类型不受支持");
        }
    }

    private static boolean startsWith(byte[] bytes, byte[] prefix) {
        if (bytes.length < prefix.length) {
            return false;
        }
        for (int i = 0; i < prefix.length; i++) {
            if (bytes[i] != prefix[i]) {
                return false;
            }
        }
        return true;
    }

    private static boolean looksLikeHtml(byte[] bytes) {
        String head = new String(bytes, 0, Math.min(bytes.length, 512),
                java.nio.charset.StandardCharsets.UTF_8).toLowerCase(Locale.ROOT).trim();
        return head.startsWith("<!doctype html") || head.startsWith("<html")
                || head.contains("<script") || head.startsWith("mz");
    }

    private static MediaType guessType(String name) {
        String n = name.toLowerCase();
        if (n.endsWith(".pdf")) {
            return MediaType.APPLICATION_PDF;
        }
        if (n.endsWith(".html") || n.endsWith(".htm")) {
            return MediaType.parseMediaType("text/html;charset=UTF-8");
        }
        if (n.endsWith(".csv")) {
            return MediaType.parseMediaType("text/csv;charset=UTF-8");
        }
        return MediaType.APPLICATION_OCTET_STREAM;
    }

    private static String ext(String name) {
        int i = name.lastIndexOf('.');
        return i > 0 ? name.substring(i + 1).toLowerCase() : "bin";
    }
}
