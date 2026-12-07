package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.common.PageResult;
import com.qnct.common.Result;
import com.qnct.entity.EntActivityData;
import com.qnct.mapper.EntActivityDataMapper;
import com.qnct.security.SecurityUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.qnct.util.IdGen;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 企业端 · 碳数据填报（范围一/二/三活动数据）
 * 数据从 ent_activity_data 表按当前登录企业实时读取。
 */
@RestController
@RequestMapping("/api/v1/enterprise/energy-data")
public class EnergyDataController {

    private final EntActivityDataMapper mapper;
    private final JdbcTemplate jdbc;

    public EnergyDataController(EntActivityDataMapper mapper, JdbcTemplate jdbc) {
        this.mapper = mapper;
        this.jdbc = jdbc;
    }

    /** 从有效登录身份取当前企业 orgId；缺失时失败关闭。 */
    private Long currentOrgId() {
        return SecurityUtils.orgId();
    }

    @GetMapping("/list")
    public Result<PageResult<EntActivityData>> list(@RequestParam(defaultValue = "1") long page,
                                                    @RequestParam(defaultValue = "10") long size,
                                                    @RequestParam(required = false) String period) {
        if (page < 1) throw new BizException(400, "page 必须大于等于 1");
        if (size < 1) throw new BizException(400, "size 必须大于等于 1");
        if (size > 100) throw new BizException(400, "size 不能超过 100");
        Long orgId = currentOrgId();
        var q = new LambdaQueryWrapper<EntActivityData>()
                .eq(period != null && !period.isBlank(), EntActivityData::getPeriod, period)
                .eq(EntActivityData::getOrgId, orgId)
                .orderByDesc(EntActivityData::getCreateTime);
        return Result.ok(PageResult.of(mapper.selectPage(new Page<>(page, size), q)));
    }

    /** 企业可用现行因子：平台因子 + 本企业因子，仅返回当前生效且在有效期内的版本。 */
    @GetMapping("/factors")
    public Result<List<Map<String, Object>>> factors() {
        Long orgId = currentOrgId();
        return Result.ok(jdbc.queryForList("""
                SELECT id, factor_code AS factorCode, factor_name AS factorName, category,
                       factor_value AS factorValue, unit, scope, factor_year AS factorYear,
                       geo_scope AS geoScope, version, source_org AS sourceOrg
                FROM emission_factor
                WHERE deleted=0 AND status='EFFECTIVE'
                  AND data_scope IN ('PLATFORM','ENTERPRISE')
                  AND (valid_from IS NULL OR valid_from <= CURDATE())
                  AND (valid_to IS NULL OR valid_to >= CURDATE())
                  AND (owner_org_id IS NULL OR owner_org_id = ?)
                ORDER BY scope, factor_year DESC, id DESC
                """, orgId));
    }

    /** 保存活动数据 —— 校验必填字段、按因子库校准因子、按业务键 upsert、写入 orgId */
    @PostMapping("/save")
    @Transactional(rollbackFor = Exception.class)
    public Result<Map<String, Object>> save(@RequestBody EntActivityData data) {
        // 必填校验（不依赖 @Validated，因为演示模式前端可能漏传）
        if (data.getPeriod() == null || data.getPeriod().isBlank()) {
            return Result.fail(400, "核算期 period 必填");
        }
        if (data.getActivityName() == null || data.getActivityName().isBlank()) {
            return Result.fail(400, "活动名称 activityName 必填");
        }
        if (data.getQuantity() == null || data.getQuantity().compareTo(BigDecimal.ZERO) <= 0) {
            return Result.fail(400, "活动数据量 quantity 必须大于 0");
        }
        if (data.getGwp() != null && data.getGwp().compareTo(BigDecimal.ZERO) <= 0) {
            return Result.fail(400, "GWP 必须大于 0");
        }
        if (data.getProductId() == null) {
            return Result.fail(400, "产品 productId 必填");
        }
        if (data.getFactorId() == null) {
            return Result.fail(400, "排放因子 factorId 必填");
        }

        // 数据隔离：强制写入当前企业 orgId，前端伪造也无效
        Long orgId = currentOrgId();
        Long productCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ent_product WHERE id=? AND org_id=? AND deleted=0",
                Long.class, data.getProductId(), orgId);
        if (productCount == null || productCount == 0) {
            return Result.fail(400, "产品不存在或不属于当前企业");
        }
        // 因子值/单位/范围一律以因子库现行版本为准，忽略客户端传入的 factorValue
        List<Map<String, Object>> factors = jdbc.queryForList("""
                SELECT factor_value AS factorValue, unit, scope FROM emission_factor
                WHERE id=? AND deleted=0 AND status='EFFECTIVE'
                  AND data_scope IN ('PLATFORM','ENTERPRISE')
                  AND (valid_from IS NULL OR valid_from <= CURDATE())
                  AND (valid_to IS NULL OR valid_to >= CURDATE())
                  AND (owner_org_id IS NULL OR owner_org_id = ?)
                """, data.getFactorId(), orgId);
        if (factors.isEmpty()) {
            return Result.fail(400, "排放因子不存在、未生效或不可用");
        }
        Map<String, Object> factor = factors.get(0);
        BigDecimal factorValue = factor.get("factorValue") == null
                ? null : new BigDecimal(factor.get("factorValue").toString());
        if (factorValue == null || factorValue.compareTo(BigDecimal.ZERO) <= 0) {
            return Result.fail(400, "排放因子值无效");
        }
        data.setFactorValue(factorValue);
        if (factor.get("unit") != null) {
            data.setUnit(factor.get("unit").toString());
        }
        if (factor.get("scope") != null) {
            data.setScope(factor.get("scope").toString());
        }
        data.setOrgId(orgId);
        data.setDataStatus(data.getDataStatus() == null ? "DRAFT" : data.getDataStatus());
        // period_type 为库表必填，按月填报缺省补 MONTH
        if (data.getPeriodType() == null || data.getPeriodType().isBlank()) {
            data.setPeriodType(data.getPeriod() != null && data.getPeriod().length() == 4 ? "YEAR" : "MONTH");
        }
        data.setCreateTime(LocalDateTime.now());
        // 计算排放量并落库：emission_co2e = quantity × 因子库现行因子，供报告聚合与 AI 上下文使用
        data.setEmissionCo2e(data.getQuantity().multiply(factorValue).setScale(4, java.math.RoundingMode.HALF_UP));

        // 同一表单重复保存：按 org+period+product+活动名+设施+范围定位已有行，改为更新而不是新增
        if (data.getId() == null) {
            Long existingId = findExistingActivityId(orgId, data);
            if (existingId != null) {
                data.setId(existingId);
            }
        }
        if (data.getId() == null) {
            mapper.insert(data);
        } else {
            // 更新时也强制锁死 orgId，防止跨企业篡改
            EntActivityData existing = mapper.selectById(data.getId());
            if (existing != null && !existing.getOrgId().equals(orgId)) {
                throw new BizException(403, "无权修改其他企业的数据");
            }
            if (existing != null && ("SUBMITTED".equals(existing.getDataStatus())
                    || "CONFIRMED".equals(existing.getDataStatus()))) {
                data.setDataStatus(existing.getDataStatus());
            }
            data.setCreateTime(null);
            data.setUpdateTime(LocalDateTime.now());
            mapper.updateById(data);
        }

        return Result.ok(Map.of(
                "id", data.getId() == null ? System.currentTimeMillis() : data.getId(),
                "bizNo", IdGen.bizNo("AD"),
                "saved", true));
    }

    /** 业务键查找已有活动数据：设施/范围允许为空，避免每个空值组合都算不同行。 */
    private Long findExistingActivityId(Long orgId, EntActivityData data) {
        StringBuilder sql = new StringBuilder(
                "SELECT id FROM ent_activity_data WHERE deleted=0 AND org_id=? AND period=? "
                        + "AND product_id=? AND activity_name=? AND facility_id ");
        List<Object> args = new ArrayList<>();
        args.add(orgId);
        args.add(data.getPeriod());
        args.add(data.getProductId());
        args.add(data.getActivityName());
        if (data.getFacilityId() == null) {
            sql.append("IS NULL");
        } else {
            sql.append("=?");
            args.add(data.getFacilityId());
        }
        sql.append(" AND scope <=> ? ORDER BY id DESC LIMIT 1");
        args.add(data.getScope());
        List<Long> ids = jdbc.queryForList(sql.toString(), Long.class, args.toArray());
        return ids.isEmpty() ? null : ids.get(0);
    }

    /** 提交活动数据 —— 状态改为 SUBMITTED，返回后续核算引用 */
    @PostMapping("/submit/{id}")
    public Result<Map<String, Object>> submit(@PathVariable Long id) {
        Long orgId = currentOrgId();
        EntActivityData existing = mapper.selectById(id);
        if (existing == null) {
            return Result.fail(404, "活动数据不存在");
        }
        if (!existing.getOrgId().equals(orgId)) {
            return Result.fail(403, "无权操作其他企业的数据");
        }
        existing.setDataStatus("SUBMITTED");
        existing.setUpdateTime(LocalDateTime.now());
        mapper.updateById(existing);
        // 触发核算任务（演示模式：仅返回引用，后续由定时任务或事件驱动）
        return Result.ok(Map.of(
                "id", id,
                "status", "SUBMITTED",
                "calcTaskNo", "CALC-" + IdGen.bizNo("T"),
                "note", "已提交，等待后台核算引擎 F1~F5 自动汇总"));
    }
}
