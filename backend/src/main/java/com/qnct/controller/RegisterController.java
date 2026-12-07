package com.qnct.controller;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.config.RateLimit;
import com.qnct.service.FileService;
import com.qnct.service.RegisterService;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 公开注册入口（免登录）：企业 / 第三方核查机构提交申请、查询进度、上传资质附件。
 * 省级、国家级账号不可在此注册，由平台统一开通。
 */
@RestController
@RequestMapping("/api/v1/auth/register")
public class RegisterController {

    private static final Set<String> LICENSE_EXT = Set.of("pdf", "jpg", "jpeg", "png");
    private static final long MAX_LICENSE_SIZE = 10L * 1024 * 1024;

    private final RegisterService registerService;
    private final FileService files;

    public RegisterController(RegisterService registerService, FileService files) {
        this.registerService = registerService;
        this.files = files;
    }

    @RateLimit(requests = 5, seconds = 60, key = "register")
    @PostMapping("/apply")
    public Result<Map<String, Object>> apply(@RequestBody RegisterService.ApplyForm form) {
        return Result.ok(registerService.submit(form));
    }

    @RateLimit(requests = 10, seconds = 60, key = "register-query")
    @GetMapping("/query")
    public Result<Map<String, Object>> query(@RequestParam String applyNo, @RequestParam String phone) {
        return Result.ok(registerService.query(applyNo, phone));
    }

    /** 资质附件（营业执照 / 核查机构资质），仅允许 PDF/JPG/PNG 且不超过 10MB；返回一次性上传凭证 */
    @RateLimit(requests = 10, seconds = 60, key = "register-license")
    @PostMapping("/license")
    public Result<Map<String, Object>> license(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new BizException("上传文件为空");
        }
        if (file.getSize() > MAX_LICENSE_SIZE) {
            throw new BizException("资质文件不能超过 10MB");
        }
        String name = file.getOriginalFilename() == null ? "license" : file.getOriginalFilename();
        String ext = ext(name);
        if (!LICENSE_EXT.contains(ext)) {
            throw new BizException("资质文件仅支持 PDF、JPG、PNG 格式");
        }
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception e) {
            throw new BizException("读取上传文件失败");
        }
        long uploadToken = java.util.concurrent.ThreadLocalRandom.current().nextLong(Long.MAX_VALUE);
        var stored = files.store("REG_LICENSE", uploadToken, name, ext, bytes, null, null);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("fileId", stored.id());
        out.put("name", stored.fileName());
        out.put("size", stored.size());
        out.put("sha256", stored.sha256());
        out.put("uploadToken", uploadToken);
        return Result.ok(out);
    }

    private String ext(String name) {
        int i = name.lastIndexOf('.');
        return i < 0 ? "" : name.substring(i + 1).toLowerCase(Locale.ROOT);
    }
}
