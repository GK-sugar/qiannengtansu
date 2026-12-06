package com.qnct.controller.gov;

import com.qnct.common.BizException;
import com.qnct.entity.EmissionFactor;
import com.qnct.mapper.EmissionFactorMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FactorControllerSaveTest {

    @Mock
    private EmissionFactorMapper mapper;
    @Mock
    private ApplicationEventPublisher events;

    @Test
    void negativeOrZeroFactorValueIsRejectedBeforeAnyWrite() {
        FactorController controller = new FactorController(mapper, events);

        assertEquals(400, assertThrows(BizException.class,
                () -> controller.save(factor("-5", "PENDING"))).getCode());
        assertEquals(400, assertThrows(BizException.class,
                () -> controller.save(factor("0", "PENDING"))).getCode());
        verifyNoInteractions(mapper);
    }

    @Test
    void duplicateVersionIsRejectedBeforeArchivingExistingEffectiveVersion() {
        when(mapper.selectCount(any())).thenReturn(1L);
        FactorController controller = new FactorController(mapper, events);

        BizException error = assertThrows(BizException.class,
                () -> controller.save(factor("5", "EFFECTIVE")));

        assertEquals(409, error.getCode());
        verify(mapper, never()).update(any(), any());
        verify(mapper, never()).insert(any(EmissionFactor.class));
    }

    @Test
    void duplicateKeyRaceMapsTo409() {
        when(mapper.selectCount(any())).thenReturn(0L);
        doThrow(new DuplicateKeyException("dup")).when(mapper).insert(any(EmissionFactor.class));
        FactorController controller = new FactorController(mapper, events);

        BizException error = assertThrows(BizException.class,
                () -> controller.save(factor("5", "PENDING")));

        assertEquals(409, error.getCode());
    }

    @Test
    void positiveFactorStillSaves() {
        when(mapper.selectCount(any())).thenReturn(0L);
        FactorController controller = new FactorController(mapper, events);

        var result = controller.save(factor("5", "PENDING"));

        assertEquals(0, result.getCode());
        verify(mapper).insert(any(EmissionFactor.class));
    }

    @Test
    void saveIsTransactional() throws Exception {
        assertTrue(FactorController.class.getMethod("save", EmissionFactor.class)
                .isAnnotationPresent(Transactional.class));
    }

    private EmissionFactor factor(String value, String status) {
        EmissionFactor factor = new EmissionFactor();
        factor.setFactorCode("TEST_FACTOR");
        factor.setFactorName("测试因子");
        factor.setCategory("ENERGY");
        factor.setFactorValue(new BigDecimal(value));
        factor.setUnit("kgCO2e/kWh");
        factor.setVersion("V1.1");
        factor.setStatus(status);
        return factor;
    }
}
