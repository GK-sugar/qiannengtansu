package com.qnct.service;

import com.qnct.common.BizException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 交付物文件登记：生成的报告 / 数据包 / 盖章回传件统一落 sys_file，
 * 返回 SHA-256 供哈希链存证（F10），下载走 /api/v1/files/{id}/download（需登录）。
 */
@Service
public class FileService {

    private static final Logger log = LoggerFactory.getLogger(FileService.class);

    private final JdbcTemplate jdbc;
    private final StorageGateway storage;

    public FileService(JdbcTemplate jdbc, StorageGateway storage) {
        this.jdbc = jdbc;
        this.storage = storage;
    }

    public record Stored(long id, String fileName, String path, long size, String sha256) {}

    /** 保存字节 + sys_file 落库，返回文件 id 与 SHA-256 */
    public Stored store(String bizType, Long bizId, String fileName, String ext,
                        byte[] content, Long orgId, Long userId) {
        String path = storage.save(bizType.toLowerCase(Locale.ROOT), ext, content);
        String md5 = digest("MD5", content);
        String sha = sha256(content);
        String sql = "INSERT INTO sys_file (org_id,user_id,file_name,file_path,file_type,file_size,md5,sha256,storage_type,biz_type,biz_id) "
                + "VALUES (?,?,?,?,?,?,?,?,?,?,?)";
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setObject(1, orgId);
            ps.setObject(2, userId);
            ps.setString(3, fileName);
            ps.setString(4, path);
            ps.setString(5, ext);
            ps.setLong(6, content.length);
            ps.setString(7, md5);
            ps.setString(8, sha);
            ps.setString(9, "oss".equalsIgnoreCase(storage.type()) ? "OSS" : "LOCAL");
            ps.setString(10, bizType);
            ps.setObject(11, bizId);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null || key.longValue() <= 0) {
            throw new BizException("文件登记失败：未获取文件ID");
        }
        long id = key.longValue();
        return new Stored(id, fileName, path, content.length, sha);
    }

    public Map<String, Object> find(long id) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT * FROM sys_file WHERE id=? AND deleted=0", id);
        if (rows.isEmpty()) {
            throw new BizException("文件不存在或已删除");
        }
        return rows.get(0);
    }

    public byte[] read(Map<String, Object> meta) {
        return storage.read(String.valueOf(meta.get("file_path")));
    }

    /** 核查机构是否可凭数据包授权访问该文件（文件须为已指派给该机构的数据包文件） */
    public boolean isAgencyPackageFile(long fileId, Long agencyOrgId) {
        if (agencyOrgId == null) return false;
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM data_package p "
                        + "JOIN passport_application pa ON pa.data_package_id = p.id AND pa.deleted = 0 "
                        + "WHERE p.deleted = 0 AND p.package_file_id = ? AND pa.agency_id = ?",
                Long.class, fileId, agencyOrgId);
        return count != null && count > 0;
    }

    public static String sha256(byte[] content) {
        return digest("SHA-256", content);
    }

    /** UTF-8 文本 → 存储字节 */
    public static byte[] utf8(String text) {
        return text.getBytes(StandardCharsets.UTF_8);
    }

    /** 防 XSS / 防文档注入：所有动态文本先转义再拼 HTML */
    public static String esc(Object s) {
        if (s == null) {
            return "";
        }
        return String.valueOf(s)
                .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String digest(String algo, byte[] content) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance(algo).digest(content));
        } catch (Exception e) {
            log.error("文件摘要计算失败，algo={}", algo, e);
            throw new BizException(500, "文件摘要计算失败，请稍后重试");
        }
    }
}
