package com.qnct.service;

import java.util.List;
import java.util.Map;

public interface Scope3Service {
    /** 遍历 org 的 sc_material_flow，按 sc_scope3_rule 计算每条的 allocated_emission 并写回 */
    Map<String, Object> calculateScope3(Long orgId);

    /** 按 Scope 3 子类别聚合 org 的总排放、物料数量、活动量 */
    List<Map<String, Object>> getScope3Summary(Long orgId);
}
