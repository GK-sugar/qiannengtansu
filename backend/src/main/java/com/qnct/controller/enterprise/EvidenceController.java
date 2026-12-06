package com.qnct.controller.enterprise;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.entity.EntEvidenceChain;
import com.qnct.security.SecurityUtils;
import com.qnct.service.EvidenceChainService;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/**
 * 企业端 · 证据链管理
 * 发票 / 磅单 / 运单 / 化验单 / 照片 逐条挂到业务（核算报告 / 护照 / 包 / 申报）
 */
@RestController
@RequestMapping("/api/v1/enterprise/evidence")
public class EvidenceController {

    private final EvidenceChainService service;

    public EvidenceController(EvidenceChainService service) {
        this.service = service;
    }

    /** 新增一条证据 */
    @PostMapping("/add")
    public Result<Map<String, Object>> add(@RequestBody Map<String, Object> body) {
        String bizType = (String) body.get("bizType");
        Object bizIdObj = body.get("bizId");
        if (bizType == null || bizType.isBlank() || bizIdObj == null) {
            return Result.fail(400, "bizType / bizId 不能为空");
        }
        EntEvidenceChain chain = new EntEvidenceChain();
        chain.setOrgId(SecurityUtils.orgId());
        chain.setBizType(bizType);
        chain.setBizId(((Number) bizIdObj).longValue());
        chain.setEvidenceType((String) body.getOrDefault("evidenceType", "OTHER"));
        Object fileId = body.get("fileId");
        if (fileId != null) chain.setFileId(((Number) fileId).longValue());
        Object labReportId = body.get("labReportId");
        if (labReportId != null) chain.setLabReportId(((Number) labReportId).longValue());
        chain.setTicketNo(str(body.get("ticketNo")));
        chain.setMaterialName(str(body.get("materialName")));
        Object amount = body.get("amount");
        if (amount != null) {
            try {
                chain.setAmount(new BigDecimal(amount.toString()));
            } catch (NumberFormatException e) {
                throw new BizException(400, "amount 格式不正确");
            }
        }
        chain.setRemark(str(body.get("remark")));
        Object sort = body.get("sort");
        chain.setSort(sort == null ? 0 : ((Number) sort).intValue());
        service.validateReferences(chain.getFileId(), chain.getLabReportId(), chain.getOrgId());
        service.add(chain);
        return Result.ok(Map.of("id", chain.getId()));
    }

    /** 按业务类型 + 业务主表 id 查询证据（仅本机构） */
    @GetMapping("/by-biz")
    public Result<List<EntEvidenceChain>> listByBiz(
            @RequestParam String type,
            @RequestParam Long id) {
        return Result.ok(service.listByBiz(type, id, SecurityUtils.orgId()));
    }

    /** 业务对象的完整证据链（关联 sys_file + lab_report，仅本机构；可限定业务类型） */
    @GetMapping("/preview-report/{reportId}")
    public Result<List<Map<String, Object>>> previewReport(@PathVariable Long reportId,
                                                           @RequestParam(required = false) String type) {
        return Result.ok(service.listAllForReport(reportId, SecurityUtils.orgId(), type));
    }

    /** 通用列表（未使用时可被 /by-biz 替代） */
    @GetMapping("/list")
    public Result<List<EntEvidenceChain>> list(
            @RequestParam(required = false) String type,
            @RequestParam(required = false) Long id) {
        if (type != null && id != null) {
            return Result.ok(service.listByBiz(type, id, SecurityUtils.orgId()));
        }
        return Result.ok(List.of());
    }

    /** 删除一条证据（校验归属机构） */
    @DeleteMapping("/{id}")
    public Result<Map<String, Object>> delete(@PathVariable Long id) {
        service.delete(id, SecurityUtils.orgId());
        return Result.ok(Map.of("deleted", true));
    }

    private String str(Object o) {
        return o == null ? null : o.toString();
    }
}
