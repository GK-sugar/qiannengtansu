package com.qnct.service;

import java.util.List;
import java.util.Map;

/**
 * 能效对标：按单位产品能耗与行业限额对比，输出等级与超标倍数。
 */
public interface EnergyBenchmarkService {

    /** 按行业/产品/指标取基准定义 */
    List<Map<String, Object>> benchmarks(String industry, String product);

    /**
     * 对标计算（单条）：
     *   @param industry  INDUSTRY_TYPE item_value
     *   @param product   PRODUCT_CATEGORY item_value（可空）
     *   @param actual    企业实际能耗（单位必须和 benchmark_value 保持一致）
     */
    Map<String, Object> benchmark(String industry, String product, String metric, double actual);

    /** 按 org 所属行业返回基准列表，并用真实活动数据计算 actual；无数据时才返回 null/NO_DATA */
    List<Map<String, Object>> benchmarkOrg(Long orgId);

    /** 指定核算年度（YYYY 或 YYYY-MM）计算 actual；period 为空时取企业最新有活动数据的年度 */
    List<Map<String, Object>> benchmarkOrg(Long orgId, String period);
}
