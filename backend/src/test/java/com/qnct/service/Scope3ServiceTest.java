package com.qnct.service;

import com.qnct.entity.ScMaterialFlow;
import com.qnct.entity.Scope3Rule;
import com.qnct.mapper.ScMaterialFlowMapper;
import com.qnct.mapper.Scope3RuleMapper;
import com.qnct.service.impl.Scope3ServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Scope 3 分摊：规则匹配（AVERAGE）+ 按 scope 汇总。
 */
@ExtendWith(MockitoExtension.class)
class Scope3ServiceTest {

    @Mock
    private ScMaterialFlowMapper flowMapper;
    @Mock
    private Scope3RuleMapper ruleMapper;

    private Scope3ServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new Scope3ServiceImpl(flowMapper, ruleMapper);
    }

    private ScMaterialFlow electricityFlow() {
        ScMaterialFlow flow = new ScMaterialFlow();
        flow.setId(1L);
        flow.setOrgId(1001L);
        flow.setMaterialName("外购电力");
        flow.setQuantity(new BigDecimal("100"));
        flow.setStatus("CONFIRMED");
        return flow;
    }

    private Scope3Rule electricityRule() {
        Scope3Rule rule = new Scope3Rule();
        rule.setCategory("ELECTRICITY");
        rule.setMethod("AVERAGE");
        rule.setFactorValue(new BigDecimal("0.5703"));
        rule.setScope(2);
        rule.setEnabled(1);
        rule.setDescription("贵州电网平均因子");
        return rule;
    }

    @Test
    void averageRuleIsApplied() {
        ScMaterialFlow flow = electricityFlow();
        when(flowMapper.selectList(any())).thenReturn(List.of(flow));
        when(ruleMapper.selectList(any())).thenReturn(List.of(electricityRule()));
        when(flowMapper.updateById(any(ScMaterialFlow.class))).thenReturn(1);

        Map<String, Object> out = service.calculateScope3(1001L);

        assertEquals(1, out.get("updated"));
        assertEquals(1, out.get("flowCount"));
        assertEquals(1, out.get("ruleCount"));
        assertEquals(0, new BigDecimal("57.03").compareTo((BigDecimal) out.get("totalAllocated")));
        assertEquals(0, new BigDecimal("57.030000").compareTo(flow.getAllocatedEmission()));
        verify(flowMapper).updateById(flow);
    }

    @Test
    void summaryGroupsByRuleScope() {
        ScMaterialFlow flow = electricityFlow();
        flow.setAllocatedEmission(new BigDecimal("57.03"));
        when(flowMapper.selectList(any())).thenReturn(List.of(flow));
        when(ruleMapper.selectList(any())).thenReturn(List.of(electricityRule()));

        List<Map<String, Object>> rows = service.getScope3Summary(1001L);

        assertEquals(1, rows.size());
        assertEquals(2, rows.get(0).get("scope"));
        assertEquals(0, new BigDecimal("57.03").compareTo((BigDecimal) rows.get(0).get("emission")));
        assertEquals("贵州电网平均因子", rows.get(0).get("description"));
    }
}
