package com.qnct.service;

import com.qnct.QnctApplication;
import com.qnct.common.BizException;
import jakarta.annotation.PostConstruct;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Base64;
import java.util.UUID;

/**
 * 文件存储网关：默认本地磁盘（./data），配置 STORAGE_TYPE=oss 时走 OSS。
 * OSS【此处需填入API Key】申请：https://ram.console.aliyun.com/ AccessKey + OSS Bucket
 */
@Slf4j
@Service
public class StorageGateway {

    private final Environment environment;

    @Value("${app.storage.type:local}")
    private String type;

    @Value("${app.storage.local-dir:./data/prod}")
    private String localDir;

    @Value("${app.storage.production-local-dir:./data/prod}")
    private String productionLocalDir;

    @Value("${app.storage.oss.endpoint:}")
    private String endpoint;

    @Value("${app.storage.oss.bucket:}")
    private String bucket;

    @Value("${app.storage.oss.access-key-id:}")
    private String ak;

    @Value("${app.storage.oss.access-key-secret:}")
    private String sk;

    public StorageGateway(Environment environment) {
        this.environment = environment;
    }

    @PostConstruct
    void init() {
        if (isDemoMode()) {
            type = "local";
            log.info("Demo storage forced to local directory {}", localDir);
        }
        if (!"local".equalsIgnoreCase(type) && !"oss".equalsIgnoreCase(type)) {
            throw new BizException("不支持的存储类型：" + type);
        }
        Path root = Paths.get(localDir).toAbsolutePath().normalize();
        Path productionRoot = Paths.get(productionLocalDir).toAbsolutePath().normalize();
        if (isDemoMode() && (root.equals(productionRoot)
                || root.startsWith(productionRoot) || productionRoot.startsWith(root))) {
            throw new BizException("生产与演示本地存储目录必须平级且互不包含");
        }
        if ("local".equalsIgnoreCase(type)) {
            try {
                Files.createDirectories(root);
            } catch (IOException e) {
                throw new BizException("本地存储目录创建失败：" + e.getMessage());
            }
        }
    }

    private boolean isDemoMode() {
        return QnctApplication.isDemoRequested() && environment.acceptsProfiles(Profiles.of("demo"));
    }

    /** 保存文件，返回访问相对路径（本地模式直接返回 /files/... 供前端预览） */
    public String save(String dir, String ext, byte[] content) {
        if ("oss".equalsIgnoreCase(type)) {
            String key = dir + "/" + UUID.randomUUID() + (ext.startsWith(".") ? ext : "." + ext);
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
        String file = localDir + "/" + dir + "/" + UUID.randomUUID() + (ext.startsWith(".") ? ext : "." + ext);
        try {
            Path p = Paths.get(file);
            Files.createDirectories(p.getParent());
            Files.write(p, content);
            return "/files/" + dir + "/" + p.getFileName();
        } catch (IOException e) {
            throw new com.qnct.common.BizException("文件保存失败：" + e.getMessage());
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
                return Files.readAllBytes(Paths.get(localDir, savedPath.substring("/files/".length())));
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
        int i = dataUrl.indexOf("base64,");
        String ext = dataUrl.startsWith("data:image/") ? dataUrl.substring(11, dataUrl.indexOf(';')) : "png";
        if (i < 0) {
            return save(dir, ext, dataUrl.getBytes());
        }
        return save(dir, ext, Base64.getDecoder().decode(dataUrl.substring(i + 7)));
    }
}