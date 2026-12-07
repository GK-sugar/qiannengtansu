package com.qnct.controller.agency;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.security.SecurityUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/agency/packages")
public class AgencyPackageController {

    private final JdbcTemplate jdbc;

    public AgencyPackageController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public Result<List<Map<String, Object>>> list() {
        return Result.ok(jdbc.query("""
                SELECT p.package_no, o.name AS org_name, p.period, p.status,
                       COALESCE(p.submit_time, p.create_time) AS received_at,
                       COUNT(DISTINCT i.id) AS item_count
                FROM data_package p
                JOIN sys_org o ON o.id = p.org_id AND o.deleted = 0
                JOIN passport_application pa ON pa.data_package_id = p.id AND pa.deleted = 0
                LEFT JOIN data_package_item i ON i.package_id = p.id
                WHERE p.deleted = 0 AND (pa.agency_id IS NULL OR pa.agency_id = ?)
                  AND p.status IN ('SUBMITTED', 'REVIEWING', 'RETURNED', 'PASSED')
                GROUP BY p.id, p.package_no, o.name, p.period, p.status,
                         p.submit_time, p.create_time
                ORDER BY received_at DESC
                """, (rs, rowNum) -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("no", rs.getString("package_no"));
            row.put("org", rs.getString("org_name"));
            row.put("period", rs.getString("period"));
            row.put("rows", rs.getLong("item_count"));
            row.put("receivedAt", rs.getTimestamp("received_at"));
            row.put("status", rs.getString("status"));
            return row;
        }, SecurityUtils.orgId()));
    }

    /** 核查机构接收数据包：更新 data_package.status='REVIEWING' 并绑定 agency_id 到 passport_application */
    @PostMapping("/{no}/accept")
    @Transactional
    public Result<Map<String, Object>> accept(@PathVariable String no) {
        Long agencyId = SecurityUtils.orgId();
        // 查数据包归属，确保属于这个 agency
        List<Map<String, Object>> matches = jdbc.queryForList(
                "SELECT p.id, p.status FROM data_package p "
                        + "JOIN passport_application pa ON pa.data_package_id = p.id AND pa.deleted = 0 "
                        + "WHERE p.deleted = 0 AND p.package_no = ? "
                        + "AND (pa.agency_id IS NULL OR pa.agency_id = ?)",
                no, agencyId);
        if (matches.isEmpty()) {
            throw new BizException(404, "数据包不存在或不属于当前核查机构");
        }
        long pkgId = ((Number) matches.get(0).get("id")).longValue();
        String curStatus = (String) matches.get(0).get("status");
        // 已在 REVIEWING/ACCEPTED/PASSED 状态 → 幂等返回
        if ("REVIEWING".equals(curStatus) || "ACCEPTED".equals(curStatus) || "PASSED".equals(curStatus)) {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("no", no);
            m.put("accepted", true);
            m.put("status", curStatus);
            return Result.ok(m);
        }
        if (!"SUBMITTED".equals(curStatus) && !"RETURNED".equals(curStatus)) {
            throw new BizException(400, "当前状态 [" + curStatus + "] 不可接收");
        }
        // 更新数据包状态 + 绑定 agency
        jdbc.update("UPDATE data_package SET status='REVIEWING', update_time=NOW() WHERE id=?", pkgId);
        jdbc.update("UPDATE passport_application SET agency_id=? WHERE data_package_id=?", agencyId, pkgId);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("no", no);
        m.put("accepted", true);
        m.put("status", "REVIEWING");
        return Result.ok(m);
    }
}
