package com.qnct.controller.national;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.qnct.common.Result;
import com.qnct.entity.NatFinalIssue;
import com.qnct.entity.NatMutualScan;
import com.qnct.mapper.NatFinalIssueMapper;
import com.qnct.mapper.NatMutualScanMapper;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@RestController
@RequestMapping("/api/v1/national/monitor")
public class NationalMonitorController {

    private final NatMutualScanMapper scanMapper;
    private final NatFinalIssueMapper issueMapper;

    public NationalMonitorController(NatMutualScanMapper scanMapper, NatFinalIssueMapper issueMapper) {
        this.scanMapper = scanMapper;
        this.issueMapper = issueMapper;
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

    @GetMapping("/trend")
    public Result<Map<String, Object>> trend() {
        List<NatMutualScan> scans = scanMapper.selectList(new LambdaQueryWrapper<NatMutualScan>());
        LocalDate start = LocalDate.now().minusDays(13);
        Map<LocalDate, int[]> counts = new HashMap<>();
        Map<String, Integer> countryCounts = new HashMap<>();
        for (NatMutualScan scan : scans) {
            if (scan.getScanTime() == null) continue;
            LocalDate day = scan.getScanTime().toLocalDate();
            if (!day.isBefore(start)) {
                int[] value = counts.computeIfAbsent(day, ignored -> new int[2]);
                value[0]++;
                if ("DISCREPANCY".equals(scan.getVerifyResult())) value[1]++;
            }
            countryCounts.merge(scan.getCountry(), 1, Integer::sum);
        }

        List<String> days = new ArrayList<>();
        List<Integer> total = new ArrayList<>();
        List<Integer> bad = new ArrayList<>();
        DateTimeFormatter formatter = DateTimeFormatter.ofPattern("MM-dd");
        for (int i = 0; i < 14; i++) {
            LocalDate day = start.plusDays(i);
            int[] value = counts.getOrDefault(day, new int[2]);
            days.add(day.format(formatter));
            total.add(value[0]);
            bad.add(value[1]);
        }
        List<Map.Entry<String, Integer>> top = countryCounts.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(5).toList();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("days", days);
        out.put("total", total);
        out.put("discrepancy", bad);
        out.put("topCountries", top.stream().map(Map.Entry::getKey).toList());
        out.put("topValues", top.stream().map(Map.Entry::getValue).toList());
        return Result.ok(out);
    }

    @GetMapping("/agreements")
    public Result<List<Map<String, Object>>> agreements() {
        return Result.ok(List.of(
                Map.of("country", "德国", "region", "欧盟", "standard", "CBAM / ISO 14067", "status", "生效中", "validUntil", "长期"),
                Map.of("country", "荷兰", "region", "欧盟", "standard", "CBAM / ISO 14067", "status", "生效中", "validUntil", "长期"),
                Map.of("country", "法国", "region", "欧盟", "standard", "CBAM / ISO 14067", "status", "生效中", "validUntil", "长期"),
                Map.of("country", "英国", "region", "欧洲", "standard", "UK CBAM / PAS 2050", "status", "试运行", "validUntil", "2027-12-31"),
                Map.of("country", "日本", "region", "东亚", "standard", "JIS Q 14067", "status", "协商中", "validUntil", "—"),
                Map.of("country", "韩国", "region", "东亚", "standard", "KS I ISO 14067", "status", "协商中", "validUntil", "—")));
    }

    @GetMapping("/reconcile")
    public Result<Map<String, Object>> reconcile() {
        List<NatMutualScan> scans = scanMapper.selectList(new LambdaQueryWrapper<NatMutualScan>());
        List<NatFinalIssue> issued = issueMapper.selectList(new LambdaQueryWrapper<NatFinalIssue>()
                .eq(NatFinalIssue::getStatus, "APPROVED").isNotNull(NatFinalIssue::getPassportNo));
        Map<String, NatFinalIssue> issuedByNo = new HashMap<>();
        for (NatFinalIssue issue : issued) {
            issuedByNo.put(issue.getPassportNo(), issue);
        }
        Map<String, List<NatMutualScan>> scansByNo = new HashMap<>();
        for (NatMutualScan scan : scans) {
            scansByNo.computeIfAbsent(scan.getPassportNo(), ignored -> new ArrayList<>()).add(scan);
        }

        Set<String> matched = new HashSet<>();
        Set<String> discrepancy = new HashSet<>();
        Set<String> scanOnly = new HashSet<>();
        for (Map.Entry<String, List<NatMutualScan>> entry : scansByNo.entrySet()) {
            if (issuedByNo.containsKey(entry.getKey())) matched.add(entry.getKey());
            else scanOnly.add(entry.getKey());
            if (entry.getValue().stream().anyMatch(scan -> "DISCREPANCY".equals(scan.getVerifyResult()))) {
                discrepancy.add(entry.getKey());
            }
        }
        List<Map<String, Object>> unmatchedList = issued.stream()
                .filter(issue -> !matched.contains(issue.getPassportNo()))
                .map(issue -> {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("passportNo", issue.getPassportNo());
                    row.put("entName", issue.getEntName());
                    row.put("productName", issue.getProductName());
                    row.put("issueTime", issue.getIssueTime());
                    return row;
                }).toList();
        List<Map<String, Object>> discrepancyList = discrepancy.stream().map(no -> {
            NatFinalIssue issue = issuedByNo.get(no);
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("passportNo", no);
            row.put("entName", issue == null ? "" : issue.getEntName());
            row.put("scans", scansByNo.getOrDefault(no, List.of()).size());
            return row;
        }).toList();
        List<Map<String, Object>> scanOnlyList = scanOnly.stream().map(no -> {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("passportNo", no);
            row.put("scans", scansByNo.getOrDefault(no, List.of()).size());
            return row;
        }).toList();

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("issued", issued.size());
        out.put("scanned", scansByNo.size());
        out.put("matched", matched.size());
        out.put("unmatchedIssued", unmatchedList.size());
        out.put("scanOnly", scanOnlyList.size());
        out.put("discrepancy", discrepancyList.size());
        out.put("matchRate", issuedByNo.isEmpty() ? 0
                : Math.round(matched.size() * 10000.0 / issuedByNo.size()) / 100.0);
        out.put("unmatchedList", unmatchedList.stream().limit(10).toList());
        out.put("discrepancyList", discrepancyList.stream().limit(10).toList());
        out.put("scanOnlyList", scanOnlyList.stream().limit(10).toList());
        out.put("rule", "已签发护照编号集合 ∩ 海外查验护照编号集合 = 互认核验通过；DISCREPANCY 记异常");
        return Result.ok(out);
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
