package com.qnct.controller.national;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.common.Result;
import com.qnct.entity.NatMutualScan;
import com.qnct.mapper.NatMutualScanMapper;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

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
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("total", total);
        out.put("countries", countries);
        out.put("discrepancy", bad);
        out.put("health", String.format("%.2f", total == 0 ? 0 : (total - bad) * 100.0 / total) + "%");
        return Result.ok(out);
    }

    @GetMapping("/scans")
    public Result<List<Map<String, Object>>> scans() {
        List<NatMutualScan> rows = scanMapper.selectList(new LambdaQueryWrapper<NatMutualScan>()
                .orderByDesc(NatMutualScan::getScanTime).last("LIMIT 60"));
        return Result.ok(rows.stream().map(this::toRow).toList());
    }

    private Map<String, Object> toRow(NatMutualScan scan) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("passportNo", scan.getPassportNo());
        row.put("country", scan.getCountry());
        row.put("city", scan.getCity());
        row.put("ip", scan.getIp());
        row.put("verifyResult", scan.getVerifyResult());
        row.put("scanTime", scan.getScanTime());
        return row;
    }
}
