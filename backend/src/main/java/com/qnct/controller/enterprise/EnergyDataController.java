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
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.LocalDateTime;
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
        Long orgId = currentOrgId();
        var q = new LambdaQueryWrapper<EntActivityData>()
                .eq(period != null && !period.isBlank(), EntActivityData::getPeriod, period)
                .eq(EntActivityData::getOrgId, orgId)
                .orderByDesc(EntActivityData::getCreateTime);
        return Result.ok(PageResult.of(mapper.selectPage(new Page<>(page, size), q)));
    }

    /** 保存活动数据 —— 校验必填字段、写入 orgId、异常向上抛出 */
    @PostMapping("/save")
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
        if (data.getProductId() == null) {
            return Result.fail(400, "产品 productId 必填");
        }

        // 数据隔离：强制写入当前企业 orgId，前端伪造也无效
        Long orgId = currentOrgId();
        Long productCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM ent_product WHERE id=? AND org_id=? AND deleted=0",
                Long.class, data.getProductId(), orgId);
        if (productCount == null || productCount == 0) {
            return Result.fail(400, "产品不存在或不属于当前企业");
        }
        data.setOrgId(orgId);
        data.setDataStatus(data.getDataStatus() == null ? "DRAFT" : data.getDataStatus());
        // period_type 为库表必填，按月填报缺省补 MONTH
        if (data.getPeriodType() == null || data.getPeriodType().isBlank()) {
            data.setPeriodType(data.getPeriod() != null && data.getPeriod().length() == 4 ? "YEAR" : "MONTH");
        }
        data.setCreateTime(LocalDateTime.now());
        // 计算排放量并落库：emission_co2e = quantity × factorValue，供报告聚合与 AI 上下文使用
        BigDecimal factor = data.getFactorValue() == null ? BigDecimal.ZERO : data.getFactorValue();
        data.setEmissionCo2e(data.getQuantity().multiply(factor).setScale(4, java.math.RoundingMode.HALF_UP));

        if (data.getId() == null) {
            mapper.insert(data);
        } else {
            // 更新时也强制锁死 orgId，防止跨企业篡改
            EntActivityData existing = mapper.selectById(data.getId());
            if (existing != null && !existing.getOrgId().equals(orgId)) {
                throw new BizException(403, "无权修改其他企业的数据");
            }
            data.setUpdateTime(LocalDateTime.now());
            mapper.updateById(data);
        }

        return Result.ok(Map.of(
                "id", data.getId() == null ? System.currentTimeMillis() : data.getId(),
                "bizNo", IdGen.bizNo("AD"),
                "saved", true));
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
