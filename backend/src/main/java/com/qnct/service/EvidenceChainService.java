package com.qnct.service;

import com.qnct.common.BizException;
import com.qnct.entity.EntEvidenceChain;
import com.qnct.mapper.EntEvidenceChainMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * 证据链业务服务：新增 / 列表 / 删除 / 报告完整链路查询（关联 sys_file）
 */
@Service
public class EvidenceChainService {

    private final EntEvidenceChainMapper mapper;
    private final JdbcTemplate jdbc;

    public EvidenceChainService(EntEvidenceChainMapper mapper, JdbcTemplate jdbc) {
        this.mapper = mapper;
        this.jdbc = jdbc;
    }

    /** 新增一条证据 */
    public EntEvidenceChain add(EntEvidenceChain chain) {
        mapper.insert(chain);
        return chain;
    }

    /** 校验证据引用的文件/化验单归属当前机构，防止跨机构挂接后经预览泄露名称 */
    public void validateReferences(Long fileId, Long labReportId, Long orgId) {
        if (labReportId != null) {
            Long n = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM lab_report WHERE id=? AND org_id=? AND deleted=0",
                    Long.class, labReportId, orgId);
            if (n == null || n == 0) throw new BizException(403, "无权关联其他机构的化验单");
        }
        if (fileId != null) {
            Long n = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM sys_file WHERE id=? AND org_id=? AND deleted=0",
                    Long.class, fileId, orgId);
            if (n == null || n == 0) throw new BizException(403, "无权关联其他机构的文件");
        }
    }

    /** 按业务（biz_type + biz_id）取全部证据，按 sort 排序；orgId 非空时强制机构隔离 */
    public List<EntEvidenceChain> listByBiz(String bizType, Long bizId, Long orgId) {
        return mapper.selectList(
                new com.baomidou.mybatisplus.core.conditions.query.QueryWrapper<EntEvidenceChain>()
                        .eq("biz_type", bizType)
                        .eq("biz_id", bizId)
                        .eq(orgId != null, "org_id", orgId)
                        .orderByAsc("sort")
                        .orderByDesc("id"));
    }

    /** 删除（校验归属机构；不存在 404，重复删除幂等） */
    public Map<String, Object> delete(Long id, Long orgId) {
        EntEvidenceChain row = mapper.selectById(id);
        if (row == null) {
            Long exists = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM ent_evidence_chain WHERE id=?", Long.class, id);
            if (exists == null || exists == 0) {
                throw new BizException(404, "证据不存在");
            }
            return Map.of("deleted", true, "already", true);
        }
        if (orgId != null && !orgId.equals(row.getOrgId())) {
            throw new BizException(403, "无权删除其他机构的证据");
        }
        mapper.deleteById(id);
        return Map.of("deleted", true, "already", false);
    }

    /**
     * 业务对象完整证据链查询：关联 sys_file 拿文件名与下载地址
     * bizType 非空时同时限定业务类型，避免不同业务表 id 相同串数据。
     */
    public List<Map<String, Object>> listAllForReport(Long reportId, Long orgId, String bizType) {
        String sql = "SELECT e.id, e.biz_type, e.biz_id, e.evidence_type, e.file_id, e.lab_report_id, "
                + "e.ticket_no, e.material_name, e.amount, e.remark, e.sort, e.create_time, e.org_id, "
                + "f.file_name AS file_name, f.file_size, f.file_type AS mime_type, "
                + "CASE WHEN e.file_id IS NULL THEN NULL ELSE CONCAT('/api/v1/files/', e.file_id, '/download') END AS file_url, "
                + "l.report_no AS lab_report_no, l.report_name AS lab_product "
                + "FROM ent_evidence_chain e "
                + "LEFT JOIN sys_file f ON f.id = e.file_id AND f.deleted = 0 AND f.org_id = e.org_id "
                + "LEFT JOIN lab_report l ON l.id = e.lab_report_id AND l.deleted = 0 AND l.org_id = e.org_id "
                + "WHERE e.biz_id = ? AND e.deleted = 0 "
                + (orgId == null ? "" : " AND e.org_id = ? ")
                + (bizType == null || bizType.isBlank() ? "" : " AND e.biz_type = ? ")
                + "ORDER BY e.sort ASC, e.id DESC";
        java.util.List<Object> args = new java.util.ArrayList<>();
        args.add(reportId);
        if (orgId != null) args.add(orgId);
        if (bizType != null && !bizType.isBlank()) args.add(bizType);
        return jdbc.queryForList(sql, args.toArray());
    }
}
