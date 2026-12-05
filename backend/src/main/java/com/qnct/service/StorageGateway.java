package com.qnct.service;

import com.qnct.common.BizException;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * 文件存储网关：默认本地磁盘（./data），配置 STORAGE_TYPE=oss 时走 OSS。
 * OSS【此处需填入API Key】申请：https://ram.console.aliyun.com/ AccessKey + OSS Bucket
 */
@Slf4j
@Service
public class StorageGateway {

    @Value("${app.storage.type:local}")
    private String type;

    @Value("${app.storage.local-dir:./data/prod}")
    private String localDir;

    @Value("${app.storage.oss.endpoint:}")
    private String endpoint;

    @Value("${app.storage.oss.bucket:}")
    private String bucket;

    @Value("${app.storage.oss.access-key-id:}")
    private String ak;

    @Value("${app.storage.oss.access-key-secret:}")
    private String sk;

    @PostConstruct
    void init() {
        if (!"local".equalsIgnoreCase(type) && !"oss".equalsIgnoreCase(type)) {
            throw new BizException("不支持的存储类型：" + type);
        }
        Path root = Paths.get(localDir).toAbsolutePath().normalize();
        if ("local".equalsIgnoreCase(type)) {
            try {
                Files.createDirectories(root);
            } catch (IOException e) {
                throw new BizException("本地存储目录创建失败：" + e.getMessage());
            }
        }
    }

    private static final Pattern DIR_PATTERN = Pattern.compile("[a-z0-9_-]{1,32}");
    private static final Pattern EXT_PATTERN = Pattern.compile("[a-z0-9+_-]{1,16}");

    /** 目录只允许单段安全字符，防止 bizType 等外部输入形成 ../ 穿越 */
    private static String requireDir(String dir) {
        String normalized = dir == null ? "" : dir.toLowerCase(Locale.ROOT);
        if (!DIR_PATTERN.matcher(normalized).matches()) {
            throw new BizException("非法存储目录");
        }
        return normalized;
    }

    /** 扩展名只保留安全字符，非法值降级为 bin，防止通过扩展名拼接路径 */
    private static String normalizeExt(String ext) {
        String normalized = ext == null ? "" : ext;
        if (normalized.startsWith(".")) {
            normalized = normalized.substring(1);
        }
        normalized = normalized.toLowerCase(Locale.ROOT);
        return EXT_PATTERN.matcher(normalized).matches() ? normalized : "bin";
    }

    /** 保存文件，返回访问相对路径（本地模式直接返回 /files/... 供前端预览） */
    public String save(String dir, String ext, byte[] content) {
        String safeDir = requireDir(dir);
        String safeExt = normalizeExt(ext);
        if ("oss".equalsIgnoreCase(type)) {
            String key = safeDir + "/" + UUID.randomUUID() + "." + safeExt;
            com.aliyun.oss.OSS client = null;
            try {
                client = new com.aliyun.oss.OSSClientBuilder().build(endpoint, ak, sk);
                client.putObject(bucket, key, new java.io.ByteArrayInputStream(content));
                return client.generatePresignedUrl(bucket, key, new java.util.Date(System.currentTimeMillis() + 86400000L)).toString();
            } catch (Exception e) {
                log.warn("OSS 上传失败，降级本地：{}", e.getMessage());
            } finally {
                if (client != null) {
                    client.shutdown();
                }
            }
        }
        Path root = Paths.get(localDir).toAbsolutePath().normalize();
        String fileName = UUID.randomUUID() + "." + safeExt;
        Path target = root.resolve(safeDir).resolve(fileName).normalize();
        if (!target.startsWith(root)) {
            throw new BizException("非法存储路径");
        }
        try {
            Files.createDirectories(target.getParent());
            Files.write(target, content);
            return "/files/" + safeDir + "/" + fileName;
        } catch (IOException e) {
            throw new BizException("文件保存失败：" + e.getMessage());
        }
    }

    public String type() {
        return type;
    }

    /** 读取已保存文件字节：/files/** 为本地映射路径，oss 模式走 getObject */
    public byte[] read(String savedPath) {
        if (savedPath == null || savedPath.isBlank()) {
            throw new com.qnct.common.BizException("文件路径为空");
        }
        if (savedPath.startsWith("http://") || savedPath.startsWith("https://")) {
            throw new com.qnct.common.BizException("OSS 文件请使用签名地址直接下载");
        }
        try {
            if (savedPath.startsWith("/files/")) {
                Path root = Paths.get(localDir).toAbsolutePath().normalize();
                Path target = root.resolve(savedPath.substring("/files/".length())).normalize();
                if (!target.startsWith(root)) {
                    throw new com.qnct.common.BizException("非法文件路径");
                }
                return Files.readAllBytes(target);
            }
            if ("oss".equalsIgnoreCase(type)) {
                com.aliyun.oss.OSS client = new com.aliyun.oss.OSSClientBuilder().build(endpoint, ak, sk);
                try (var in = client.getObject(bucket, savedPath).getObjectContent()) {
                    return in.readAllBytes();
                } finally {
                    client.shutdown();
                }
            }
            return Files.readAllBytes(Paths.get(savedPath));
        } catch (IOException e) {
            throw new com.qnct.common.BizException("文件读取失败：" + e.getMessage());
        }
    }

    /** 保存 Base64（mobile 拍照 / OCR） */
    public String saveBase64(String dir, String dataUrl) {
        if (dataUrl == null || dataUrl.isBlank()) {
            throw new BizException("图片内容为空");
        }
        int i = dataUrl.indexOf("base64,");
        String ext = "png";
        if (dataUrl.startsWith("data:image/")) {
            int semi = dataUrl.indexOf(';');
            if (semi > 11) {
                ext = dataUrl.substring(11, semi);
            }
        }
        if (i < 0) {
            return save(dir, ext, dataUrl.getBytes(StandardCharsets.UTF_8));
        }
        try {
            return save(dir, ext, Base64.getDecoder().decode(dataUrl.substring(i + 7)));
        } catch (IllegalArgumentException e) {
            throw new BizException("Base64 内容非法");
        }
    }
}