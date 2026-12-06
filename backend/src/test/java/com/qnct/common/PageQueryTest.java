package com.qnct.common;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PageQueryTest {

    @Test
    void defaultsAndClampsPagingParameters() {
        assertEquals(1, PageQuery.of(null, null).page());
        assertEquals(20, PageQuery.of(null, null).size());
        assertEquals(100, PageQuery.of(2, 999).size());
        assertEquals(1, PageQuery.of(0, 0).page());
        assertEquals(1, PageQuery.of(-3, -5).size());
        assertEquals(20, PageQuery.of(2, 20).offset());
    }

    @Test
    void requestedOnlyWhenEitherParameterPresent() {
        assertFalse(PageQuery.requested(null, null));
        assertTrue(PageQuery.requested(1, null));
        assertTrue(PageQuery.requested(null, 10));
    }

    @Test
    void pageResultCarriesTotalButNormalResultDoesNot() {
        Result<String> normal = Result.ok("data");
        assertEquals(null, normal.getTotal());
        Result<String> page = Result.okPage("data", 42);
        assertEquals(42L, page.getTotal());
        assertEquals("data", page.getData());
    }
}
