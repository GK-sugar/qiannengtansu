package com.qnct.controller;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.config.RateLimit;
import com.qnct.security.LoginUser;
import com.qnct.security.SecurityUtils;
import com.qnct.service.FileService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 文件下载/上传（需登录）：交付物文件的统一出入口。
 * 下载按 sys_file 登记路径读真实字节；企业角色只能下载本机构文件。
 */
@RestController
@RequestMapping("/api/v1/files")
public class FileController {

    private static final Logger log = LoggerFactory.getLogger(FileController.class);

    private final FileService files;

    public FileController(FileService files) {
        this.files = files;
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
            throw new BizException("上传文件为空");
        }
        LoginUser lu = SecurityUtils.current();
        String name = file.getOriginalFilename() == null ? "upload.bin" : file.getOriginalFilename();
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception e) {
            log.warn("读取上传文件流失败，fileName={} size={}", name, file.getSize(), e);
            throw new BizException("读取上传文件失败，请重新上传");
        }
        var stored = files.store(bizType.toUpperCase(), bizId, name, ext(name), bytes,
                lu == null ? null : lu.getOrgId(), lu == null ? null : lu.getId());
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("fileId", stored.id());
        m.put("name", stored.fileName());
        m.put("size", stored.size());
        m.put("sha256", stored.sha256());
        return Result.ok(m);
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(@PathVariable long id) {
        Map<String, Object> meta = files.find(id);
        LoginUser lu = SecurityUtils.current();
        String roleKey = lu == null ? null : lu.getRoleKey();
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
        boolean sameOrg = lu != null && orgId != null
                && String.valueOf(orgId).equals(String.valueOf(lu.getOrgId()));
        boolean ownerEnterprise = lu != null && "enterprise".equals(roleKey) && sameOrg;
        // CBAM 证书仅签发端（国家级/超管）与证书所属企业可下载
        if ("CBAM_CERT".equalsIgnoreCase(bizType)) {
            boolean issuer = "admin".equals(roleKey) || "national".equals(roleKey);
            if (!issuer && !ownerEnterprise) {
                throw new BizException(403, "无权下载该证书文件");
            }
        } else if (lu != null && "enterprise".equals(roleKey) && orgId != null && !sameOrg) {
            throw new BizException(403, "无权下载其他机构的文件");
        }
        // 核查机构：仅可下载本机构文件，或被指派数据包所引用的文件
        if (lu != null && "agency".equals(roleKey) && !sameOrg
                && !files.isAgencyPackageFile(id, lu.getOrgId())) {
            throw new BizException(403, "无权下载该文件");
        }
        byte[] bytes = files.read(meta);
        String name = String.valueOf(meta.get("file_name"));
        String cd = org.springframework.http.ContentDisposition.attachment()
                .filename(name, java.nio.charset.StandardCharsets.UTF_8).build().toString();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, cd)
                .contentType(guessType(name))
                .body(bytes);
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
