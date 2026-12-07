package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.security.SecurityUtils;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 企业端 · 煤矿瓦斯抽采/利用/销毁台账（G2.1）
 * 并做 GB 21522—2024 合规校验（G2.2）：浓度>8% 且 抽采纯量>10 m³/min 禁止排放。
 */
@RestController
@RequestMapping("/api/v1/enterprise/vam")
public class VamController {

    /** AR5 甲烷 GWP */
    private static final BigDecimal GWP_CH4 = new BigDecimal("28");
    /** 标准状态下甲烷密度 kg/m³ */
    private static final BigDecimal CH4_DENSITY = new BigDecimal("0.717");

    private final JdbcTemplate jdbc;

    public VamController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping("/list")
    public Result<List<Map<String, Object>>> list(@RequestParam(required = false) String period) {
        Long orgId = SecurityUtils.orgId();
        try {
            List<Map<String, Object>> rows = (period == null || period.isBlank())
                    ? jdbc.queryForList("SELECT * FROM ent_vam_record WHERE org_id=? AND deleted=0 ORDER BY period DESC, id DESC LIMIT 60", orgId)
                    : jdbc.queryForList("SELECT * FROM ent_vam_record WHERE org_id=? AND period=? AND deleted=0 ORDER BY id DESC", orgId, period);
            return Result.ok(rows);
        } catch (Exception e) {
            return Result.ok(List.of());
        }
    }

    @GetMapping("/thresholds")
    public Result<Map<String, Object>> thresholds() {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("ch4ConcGt", 8);
        m.put("pureFlowGt", 10);
        m.put("newMineDate", "2025-04-01");
        m.put("existMineDate", "2027-04-01");
        m.put("standard", "GB 21522—2024《煤层气（煤矿瓦斯）排放标准》");
        m.put("mineTypes", List.of(Map.of("value", "NEW", "label", "新建矿井"), Map.of("value", "EXISTING", "label", "现有矿井")));
        return Result.ok(m);
    }

    @PostMapping("/save")
    @Transactional(rollbackFor = Exception.class)
    public Result<Map<String, Object>> save(@RequestBody Map<String, Object> body) {
        Long orgId = SecurityUtils.orgId();
        String period = str(body.get("period"), LocalDate.now().toString().substring(0, 7));
        String mineType = str(body.get("mineType"), "EXISTING");
        BigDecimal drainage = requiredNonNegative(body, "drainageVolume", "瓦斯抽采量");
        BigDecimal conc = percent(body, "ch4Conc", "甲烷浓度");
        BigDecimal pureFlow = requiredNonNegative(body, "pureFlow", "抽采纯量");
        BigDecimal utilized = requiredNonNegative(body, "utilizationVolume", "利用量");
        BigDecimal destroyed = requiredNonNegative(body, "destroyedVolume", "销毁量");
        BigDecimal vam = requiredNonNegative(body, "vamVolume", "VAM 量");
        BigDecimal vamConc = body.get("vamConc") == null ? new BigDecimal("0.75")
                : percent(body, "vamConc", "VAM 甲烷浓度");
        BigDecimal gwp = body.get("gwpCh4") == null ? GWP_CH4
                : positive(body, "gwpCh4", "甲烷 GWP");

        // 逃逸排放 = (抽采纯甲烷 − 利用 − 销毁) × 密度 × GWP；VAM 按实际浓度估算后并入
        BigDecimal pureCh4 = drainage.multiply(new BigDecimal("10000")).multiply(conc).divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
        BigDecimal usedCh4 = utilized.add(destroyed).multiply(new BigDecimal("10000"))
                .multiply(conc).divide(new BigDecimal("100"), 4, RoundingMode.HALF_UP);
        BigDecimal net = pureCh4.subtract(usedCh4).max(BigDecimal.ZERO);
        BigDecimal vamCh4 = vam.multiply(new BigDecimal("10000")).multiply(vamConc).divide(new BigDecimal("100"), 6, RoundingMode.HALF_UP);
        BigDecimal emission = net.add(vamCh4).multiply(CH4_DENSITY).divide(new BigDecimal("1000"), 4, RoundingMode.HALF_UP).multiply(gwp)
                .setScale(4, RoundingMode.HALF_UP);

        // GB 21522 合规判定：新建矿井 2025-04-01 起、现有矿井 2027-04-01 起
        boolean overThreshold = conc.compareTo(new BigDecimal("8")) > 0 && pureFlow.compareTo(new BigDecimal("10")) > 0;
        LocalDate applicableDate = "NEW".equalsIgnoreCase(mineType)
                ? LocalDate.of(2025, 4, 1) : LocalDate.of(2027, 4, 1);
        String status = "COMPLIANT";
        String note = "未触发 GB 21522 禁止排放条件";
        if (overThreshold) {
            if (!LocalDate.now().isBefore(applicableDate)) {
                status = "VIOLATION";
                note = "浓度>8% 且抽纯量>10 m³/min，" + ("NEW".equalsIgnoreCase(mineType) ? "新建" : "现有")
                        + "矿井自 " + applicableDate + " 起禁止排放，须立即利用或销毁";
            } else {
                status = "WARNING";
                note = "已触发阈值，" + ("NEW".equalsIgnoreCase(mineType) ? "新建" : "现有")
                        + "矿井过渡期至 " + applicableDate + "，请提前建设利用/销毁设施";
            }
        }

        // 同一企业同一核算期只保留一条瓦斯台账：重复保存按 org_id + period 更新
        List<Map<String, Object>> existing = jdbc.queryForList(
                "SELECT id FROM ent_vam_record WHERE org_id=? AND period=? AND deleted=0 "
                        + "ORDER BY id DESC LIMIT 1 FOR UPDATE", orgId, period);
        boolean updated = !existing.isEmpty();
        if (updated) {
            long id = ((Number) existing.get(0).get("id")).longValue();
            jdbc.update("UPDATE ent_vam_record SET mine_name=?, mine_type=?, drainage_volume=?, ch4_conc=?, "
                            + "pure_flow=?, utilization_volume=?, destroyed_volume=?, vam_volume=?, vam_conc=?, "
                            + "gwp_ch4=?, emission_co2e=?, compliance_status=?, violation_note=?, update_time=NOW() "
                            + "WHERE id=? AND org_id=? AND deleted=0",
                    str(body.get("mineName"), "主矿井"), mineType, drainage, conc, pureFlow, utilized, destroyed, vam,
                    vamConc, gwp, emission, status, note, id, orgId);
        } else {
            jdbc.update("INSERT INTO ent_vam_record (org_id,period,mine_name,mine_type,drainage_volume,ch4_conc,pure_flow,utilization_volume,destroyed_volume,vam_volume,vam_conc,gwp_ch4,emission_co2e,compliance_status,violation_note) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    orgId, period, str(body.get("mineName"), "主矿井"), mineType, drainage, conc, pureFlow, utilized, destroyed, vam,
                    vamConc, gwp, emission, status, note);
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("saved", true);
        out.put("updated", updated);
        out.put("period", period);
        out.put("emissionCo2e", emission);
        out.put("complianceStatus", status);
        out.put("applicableDate", applicableDate.toString());
        out.put("note", note);
        return Result.ok(out);
    }

    private String str(Object v, String def) {
        return v == null || v.toString().isBlank() ? def : v.toString();
    }

    private BigDecimal requiredNonNegative(Map<String, Object> body, String key, String label) {
        BigDecimal value = decimal(body.get(key), label);
        if (value == null) {
            throw new BizException(400, label + " 必填");
        }
        if (value.signum() < 0) {
            throw new BizException(400, label + " 不能为负数");
        }
        return value;
    }

    private BigDecimal percent(Map<String, Object> body, String key, String label) {
        BigDecimal value = requiredNonNegative(body, key, label);
        if (value.compareTo(new BigDecimal("100")) > 0) {
            throw new BizException(400, label + " 必须在 0 到 100 之间");
        }
        return value;
    }

    private BigDecimal positive(Map<String, Object> body, String key, String label) {
        BigDecimal value = decimal(body.get(key), label);
        if (value == null) {
            throw new BizException(400, label + " 必填");
        }
        if (value.signum() <= 0) {
            throw new BizException(400, label + " 必须大于 0");
        }
        return value;
    }

    private BigDecimal decimal(Object raw, String label) {
        if (raw == null || raw.toString().isBlank()) {
            return null;
        }
        try {
            return new BigDecimal(raw.toString().trim());
        } catch (NumberFormatException e) {
            throw new BizException(400, label + " 必须是数字");
        }
    }
}
