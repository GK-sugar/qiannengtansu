package com.qnct.config;

import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;

/**
 * 分页插件必须设置全局 maxLimit，避免 selectPage 大 size 绕过接口校验。
 */
class MybatisPlusConfigTest {

    @Test
    void paginationCapsEveryPageAt100Rows() {
        var interceptor = new MybatisPlusConfig().mybatisPlusInterceptor();

        var pagination = assertInstanceOf(PaginationInnerInterceptor.class,
                interceptor.getInterceptors().get(0));
        assertEquals(100L, pagination.getMaxLimit());
    }
}
