package com.qnct.controller.national;

import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.UpdateWrapper;
import com.qnct.common.Result;
import com.qnct.entity.NatBlacklist;
import com.qnct.mapper.NatBlacklistMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 国家级审批部门 · 黑名单通报系统
 *   - 涉嫌数据造假 / 违规企业：标记、冻结权限、通报，全国省市县三级联动可见
 */
@RestController
@RequestMapping("/api/v1/national/blacklist")
public class NationalBlacklistController {

    private static final Logger log = LoggerFactory.getLogger(NationalBlacklistController.class);

    private final NatBlacklistMapper blacklistMapper;

    public NationalBlacklistController(NatBlacklistMapper blacklistMapper) {
        this.blacklistMapper = blacklistMapper;
    }

    @GetMapping("/list")
    public Result<List<Map<String, Object>>> list() {
        List<Map<String, Object>> out = new ArrayList<>();
        try {
            List<NatBlacklist> rows = blacklistMapper.selectList(
                    new QueryWrapper<NatBlacklist>().orderByDesc("create_time"));
            if (rows != null) {
                for (NatBlacklist r : rows) {
                    out.add(toRow(r));
                }
            }
        } catch (Exception e) {
            log.warn("黑名单查询失败，返回空列表", e);
        }
        return Result.ok(out);
    }

    /** 冻结违规企业权限（全国/省/市三级同步生效） */
    @PostMapping("/freeze")
    public Result<Map<String, Object>> freeze(@RequestBody Map<String, String> body) {
        return changePenaltyStatus(body, "FROZEN", "frozen");
    }

    /** 解除冻结 / 移出黑名单（转为观察名单） */
    @PostMapping("/release")
    public Result<Map<String, Object>> release(@RequestBody Map<String, String> body) {
        return changePenaltyStatus(body, "OBSERVING", "released");
    }

    /**
     * 统一的冻结/解除逻辑：
     * - id 或 entName 至少一个，空 entName 且无 id → 400；
     * - 记录不存在（含已逻辑删除）→ 404；
     * - 已是目标状态 → 幂等返回 already=true；
     * - 更新影响 0 行 → 404，不再把无效操作当成功。
     */
    private Result<Map<String, Object>> changePenaltyStatus(Map<String, String> body,
                                                            String targetStatus, String resultKey) {
        Long id = parseLong(body.get("id"), null);
        String entName = body.getOrDefault("entName", "").trim();
        if (id == null && entName.isEmpty()) {
            return Result.fail(400, "id 或 entName 至少填写一个，entName 不能为空");
        }

        Map<String, Object> m = new LinkedHashMap<>();
        boolean already;
        if (id != null) {
            NatBlacklist existing = blacklistMapper.selectById(id);
            if (existing == null) {
                return Result.fail(404, "黑名单记录不存在");
            }
            m.put("entName", existing.getEntName());
            already = targetStatus.equals(existing.getPenaltyStatus());
            if (!already) {
                NatBlacklist r = new NatBlacklist();
                r.setId(id);
                r.setPenaltyStatus(targetStatus);
                r.setUpdateTime(LocalDateTime.now());
                if (blacklistMapper.updateById(r) == 0) {
                    return Result.fail(404, "黑名单记录不存在");
                }
            }
        } else {
            List<NatBlacklist> matches = blacklistMapper.selectList(
                    new QueryWrapper<NatBlacklist>().eq("ent_name", entName));
            if (matches.isEmpty()) {
                return Result.fail(404, "未找到企业黑名单记录：" + entName);
            }
            already = matches.stream().allMatch(r -> targetStatus.equals(r.getPenaltyStatus()));
            if (!already) {
                int updated = blacklistMapper.update(null, new UpdateWrapper<NatBlacklist>()
                        .eq("ent_name", entName)
                        .set("penalty_status", targetStatus)
                        .set("update_time", LocalDateTime.now()));
                if (updated == 0) {
                    return Result.fail(404, "未找到企业黑名单记录：" + entName);
                }
            }
            m.put("entName", entName);
        }
        m.put(resultKey, true);
        m.put("already", already);
        m.put("effectiveAt", LocalDateTime.now().toString());
        return Result.ok(m);
    }

    /** 新增通报记录 */
    @PostMapping("/add")
    public Result<Map<String, Object>> add(@RequestBody Map<String, String> body) {
        NatBlacklist r = new NatBlacklist();
        r.setEntName(body.getOrDefault("entName", "").trim());
        r.setReason(body.getOrDefault("reason", ""));
        r.setSeverity(body.getOrDefault("severity", "MEDIUM"));
        r.setPenaltyStatus("NOTIFIED");
        r.setSource(body.getOrDefault("source", "数据核查"));
        r.setEvidenceNo(body.getOrDefault("evidenceNo", ""));
        r.setCreateTime(LocalDateTime.now());
        r.setUpdateTime(LocalDateTime.now());
        r.setOrgId(parseLong(body.getOrDefault("orgId", ""), 0L));
        blacklistMapper.insert(r);
        return Result.ok(toRow(r));
    }

    private Map<String, Object> toRow(NatBlacklist r) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("id", r.getId());
        m.put("entName", r.getEntName());
        m.put("reason", r.getReason());
        m.put("severity", r.getSeverity());
        m.put("penaltyStatus", r.getPenaltyStatus());
        m.put("source", r.getSource());
        m.put("evidenceNo", r.getEvidenceNo());
        m.put("createTime", r.getCreateTime());
        return m;
    }

    private Long parseLong(String s, Long def) {
        try {
            return Long.parseLong(s);
        } catch (Exception e) {
            return def;
        }
    }
}