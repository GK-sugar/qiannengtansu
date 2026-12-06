package com.qnct.controller.national;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.common.PageQuery;
import com.qnct.common.Result;
import com.qnct.entity.NatMutualScan;
import com.qnct.mapper.NatMutualScanMapper;
import com.qnct.security.LoginUser;
import com.qnct.security.SecurityUtils;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/national/monitor")
public class NationalMonitorController {

    private final NatMutualScanMapper scanMapper;

    public NationalMonitorController(NatMutualScanMapper scanMapper) {
        this.scanMapper = scanMapper;
    }

    @GetMapping("/summary")
    public Result<Map<String, Object>> summary() {
        List<NatMutualScan> scans = scanMapper.selectList(new LambdaQueryWrapper<NatMutualScan>());
        long total = scans.size();
        long bad = scans.stream().filter(scan -> "DISCREPANCY".equals(scan.getVerifyResult())).count();
        long countries = scans.stream().map(NatMutualScan::getCountry).distinct().count();
        long pending = scans.stream().filter(scan -> "DISCREPANCY".equals(scan.getVerifyResult())
                && "PENDING".equals(scan.getDispositionStatus())).count();
        long processing = scans.stream().filter(scan -> "DISCREPANCY".equals(scan.getVerifyResult())
                && "PROCESSING".equals(scan.getDispositionStatus())).count();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", total);
        out.put("countries", countries);
        out.put("discrepancy", bad);
        out.put("pending", pending);
        out.put("processing", processing);
        out.put("health", String.format("%.2f", total == 0 ? 0 : (total - bad) * 100.0 / total) + "%");
        return Result.ok(out);
    }

    @GetMapping("/scans")
    public Result<List<Map<String, Object>>> scans(@RequestParam(required = false) Integer page,
                                                   @RequestParam(required = false) Integer size) {
        if (!PageQuery.requested(page, size)) {
            List<NatMutualScan> rows = scanMapper.selectList(new LambdaQueryWrapper<NatMutualScan>()
                    .orderByDesc(NatMutualScan::getScanTime).last("LIMIT 60"));
            return Result.ok(rows.stream().map(this::toRow).toList());
        }
        PageQuery pq = PageQuery.of(page, size);
        Long total = scanMapper.selectCount(new LambdaQueryWrapper<>());
        List<NatMutualScan> rows = scanMapper.selectList(new LambdaQueryWrapper<NatMutualScan>()
                .orderByDesc(NatMutualScan::getScanTime)
                .last("LIMIT " + pq.size() + " OFFSET " + pq.offset()));
        return Result.okPage(rows.stream().map(this::toRow).toList(), total == null ? 0 : total);
    }

    private Map<String, Object> toRow(NatMutualScan scan) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", scan.getId());
        row.put("passportNo", scan.getPassportNo());
        row.put("country", scan.getCountry());
        row.put("city", scan.getCity());
        row.put("ip", scan.getIp());
        row.put("verifyResult", scan.getVerifyResult());
        row.put("dispositionStatus", scan.getDispositionStatus());
        row.put("handlerName", scan.getHandlerName());
        row.put("dispositionNote", scan.getDispositionNote());
        row.put("dispositionTime", scan.getDispositionTime());
        row.put("scanTime", scan.getScanTime());
        return row;
    }

    /** 国家级直接处置异常扫码：待处理/核查中 → 核查中/已处置/已驳回 */
    @PostMapping("/scans/{id}/disposition")
    public Result<Map<String, Object>> dispose(@PathVariable Long id, @RequestBody Map<String, String> body) {
        String status = body == null || body.get("status") == null ? "" : body.get("status").trim().toUpperCase();
        if (!Set.of("PROCESSING", "RESOLVED", "REJECTED").contains(status)) {
            return Result.fail(400, "处置状态必须为 PROCESSING、RESOLVED 或 REJECTED");
        }
        String note = body.get("note") == null ? "" : body.get("note").trim();
        if (note.length() > 500) return Result.fail(400, "处置意见最多 500 字");

        NatMutualScan scan = scanMapper.selectById(id);
        if (scan == null) return Result.fail(404, "扫码记录不存在");
        if (!"DISCREPANCY".equals(scan.getVerifyResult())) {
            return Result.fail(400, "仅异常扫码记录可处置");
        }
        String current = scan.getDispositionStatus();
        if ("RESOLVED".equals(current) || "REJECTED".equals(current)) {
            return Result.fail(400, "该异常已处置，不能重复操作");
        }
        if ("PROCESSING".equals(status) && !"PENDING".equals(current)) {
            return Result.fail(400, "仅待处理记录可开始核查");
        }

        LoginUser user = SecurityUtils.current();
        scan.setDispositionStatus(status);
        scan.setHandlerId(user.getId());
        scan.setHandlerName(user.getRealName());
        scan.setDispositionNote(note);
        scan.setDispositionTime(LocalDateTime.now());
        scan.setUpdateTime(LocalDateTime.now());
        scanMapper.updateById(scan);
        return Result.ok(toRow(scan));
    }
}
