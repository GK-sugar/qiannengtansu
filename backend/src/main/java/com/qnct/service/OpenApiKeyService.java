package com.qnct.service;

import java.util.List;
import java.util.Map;

/**
 * 开放 API Key 服务：存哈希、scope、rate_limit、调用日志。
 */
public interface OpenApiKeyService {

    /** 创建：返回明文 key（只在创建时显示一次）+ DB 存 hash；expireTime 为空时默认 365 天 */
    Map<String, Object> create(String keyName, Long orgId, String roleKey, String scope, Integer rateLimitPerMin,
                               String remark, java.time.LocalDateTime expireTime, Long createBy);

    /** 根据明文 key 查 DB（比对 SHA-256 哈希） */
    com.qnct.entity.SysApiKey resolve(String rawKey);

    /** 记录一次调用 */
    void invoke(Long keyId, String path);

    /** 列表（按 org 过滤） */
    List<com.qnct.entity.SysApiKey> list(Long orgId, String roleKey);

    /** 吊销；返回 true 表示此前已吊销（幂等），不存在抛 404 */
    boolean revoke(Long id, String reason);
    /** 内部工具：sha256 字符串 */
    String sha256(String raw);
}
