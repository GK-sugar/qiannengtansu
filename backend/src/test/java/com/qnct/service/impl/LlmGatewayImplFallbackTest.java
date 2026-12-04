package com.qnct.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.mapper.SysApiInvokeLogMapper;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class LlmGatewayImplFallbackTest {

    private final LlmGatewayImpl gateway =
            new LlmGatewayImpl(new ObjectMapper(), mock(SysApiInvokeLogMapper.class));

    @Test
    void offlineFormulaNumbersMatchPlatformLibrary() {
        assertTrue(gateway.chat("F1 是什么", null, null).startsWith("F1 碳排放基本公式"));
        assertTrue(gateway.chat("F2 是什么", null, null).startsWith("F2 化石燃料"));
        assertTrue(gateway.chat("F3 是什么", null, null).startsWith("F3 外购电力"));
        assertTrue(gateway.chat("F4 是什么", null, null).startsWith("F4 运输环节"));
        assertTrue(gateway.chat("F10 是什么", null, null).startsWith("F10 哈希链"));
        assertTrue(gateway.chat("范围二怎么算", null, null).contains("F3 外购电力"));
    }
}
