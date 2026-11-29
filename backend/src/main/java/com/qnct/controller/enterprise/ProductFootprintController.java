package com.qnct.controller.enterprise;

import com.qnct.common.Result;
import com.qnct.dto.CalcItem;
import com.qnct.dto.CalcRequest;
import com.qnct.dto.CalcResultDto;
import com.qnct.security.SecurityUtils;
import com.qnct.service.CarbonCalcService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 企业端 · 产品碳足迹与 EPD 声明（G7.1 / G7.3）
 * 按 ISO 14067 / GB/T 24067：汇总活动数据排放 → 单位产品足迹 → 可发起 EPD 声明。
 */
@RestController
@RequestMapping("/api/v1/enterprise/product-footprint")
public class ProductFootprintController {

    private final JdbcTemplate jdbc;
    private final CarbonCalcService calcService;

    public ProductFootprintController(JdbcTemplate jdbc, CarbonCalcService calcService) {
        this.jdbc = jdbc;
        this.calcService = calcService;
    }

    @GetMapping("/list")
    public Result<List<Map<String, Object>>> list() {
        Long orgId = SecurityUtils.orgId(1001L);
        try {
            return Result.ok(jdbc.queryForList(
                    "SELECT * FROM ent_product_footprint WHERE org_id=? AND deleted=0 ORDER BY id DESC LIMIT 60", orgId));
        } catch (Exception e) {
            return Result.ok(List.of());
        }
    }

    /** 计算产品碳足迹：复用 F1~F5 核算引擎，按产量折算单位产品足迹 */
    @PostMapping("/compute")
    public Result<Map<String, Object>> compute(@RequestBody Map<String, Object> body) {
        Long orgId = SecurityUtils.orgId(1001L);
        String productName = str(body.get("productName"), "未命名产品");
        String period = str(body.get("period"), "2026-10");
        String unit = str(body.get("functionalUnit"), "1 t");
        BigDecimal output = num(body.get("output"));
        String standard = str(body.get("standard"), "ISO14067");
        String boundary = str(body.get("boundary"), "摇篮到大门（Cradle-to-Gate）");

        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rawItems = body.get("items") instanceof List<?> l ? (List<Map<String, Object>>) l : List.of();
        List<CalcItem> items = new ArrayList<>();
        for (Map<String, Object> it : rawItems) {
            items.add(new CalcItem(
                    str(it.get("activityType"), "MATERIAL"),
                    str(it.get("activityName"), "投入项"),
                    num(it.get("quantity")),
                    str(it.get("unit"), "t"),
                    num(it.get("factorValue")),
                    str(it.get("scope"), "1")));
        }
        if (items.isEmpty()) {
            return Result.fail(400, "请至少提供一条投入项");
        }
        if (output.compareTo(BigDecimal.ZERO) <= 0) {
            return Result.fail(400, "产量 output 必须大于 0");
        }

        CalcResultDto result = calcService.calc(new CalcRequest(period, output, unit, items));
        BigDecimal total = result.getTotal();
        BigDecimal perUnit = total.divide(output, 6, RoundingMode.HALF_UP);

        try {
            jdbc.update("INSERT INTO ent_product_footprint (org_id,product_name,functional_unit,period,output_qty,total_co2e,per_unit,standard,boundary,epd_status) VALUES (?,?,?,?,?,?,?,?,?, 'NONE')",
                    orgId, productName, unit, period, output, total, perUnit, standard, boundary);
        } catch (Exception e) {
            return Result.fail(500, "产品碳足迹保存失败，请稍后重试");
        }
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("saved", true);
        out.put("productName", productName);
        out.put("totalCo2e", total);
        out.put("perUnit", perUnit);
        out.put("unit", unit);
        out.put("scope1", result.getScope1());
        out.put("scope2", result.getScope2());
        out.put("scope3", result.getScope3());
        out.put("standard", standard);
        return Result.ok(out);
    }

    /** 发起 EPD 声明（G7.3），生成声明编号 */
    @PostMapping("/{id}/epd")
    public Result<Map<String, Object>> declareEpd(@PathVariable Long id) {
        Long orgId = SecurityUtils.orgId(1001L);
        String epdNo = "EPD-CN-" + java.time.Year.now() + "-" + String.format("%05d", id);
        try {
            int n = jdbc.update("UPDATE ent_product_footprint SET epd_no=?, epd_status='DECLARED' WHERE id=? AND org_id=? AND deleted=0",
                    epdNo, id, orgId);
            if (n == 0) {
                return Result.fail(404, "产品碳足迹记录不存在或无权操作");
            }
        } catch (Exception e) {
            return Result.fail(500, "EPD 声明失败，请稍后重试");
        }
        return Result.ok(Map.of("epdNo", epdNo, "status", "DECLARED",
                "note", "声明已生成，可提交第三方认证机构核验后置为 VERIFIED"));
    }

    private String str(Object v, String def) {
        return v == null || v.toString().isBlank() ? def : v.toString();
    }

    private BigDecimal num(Object v) {
        if (v == null) {
            return BigDecimal.ZERO;
        }
        try {
            return new BigDecimal(v.toString());
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }
}
