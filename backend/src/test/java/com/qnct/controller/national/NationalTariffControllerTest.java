package com.qnct.controller.national;

import com.qnct.common.BizException;
import com.qnct.entity.NatTariffRule;
import com.qnct.mapper.NatTariffRuleMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class NationalTariffControllerTest {

    @Mock
    private NatTariffRuleMapper tariffRuleMapper;

    @Test
    void rejectsNegativeTariffRate() {
        NationalTariffController controller = new NationalTariffController(tariffRuleMapper);

        BizException error = assertThrows(BizException.class, () -> controller.addRule(Map.of(
                "industry", "钢铁",
                "tariffRate", "-1",
                "freeAllowance", "50",
                "effectiveFrom", "2026-01-01")));

        assertEquals(400, error.getCode());
        verify(tariffRuleMapper, never()).insert(any(NatTariffRule.class));
    }

    @Test
    void rejectsFreeAllowanceOutsideRange() {
        NationalTariffController controller = new NationalTariffController(tariffRuleMapper);

        BizException error = assertThrows(BizException.class, () -> controller.addRule(Map.of(
                "industry", "钢铁",
                "tariffRate", "10",
                "freeAllowance", "101",
                "effectiveFrom", "2026-01-01")));

        assertEquals(400, error.getCode());
        verify(tariffRuleMapper, never()).insert(any(NatTariffRule.class));
    }
}
