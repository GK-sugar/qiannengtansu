package com.qnct.controller.gov;

import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.security.DataScopeContext;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * ISSUE-60：SELF 账号只能看到本人经办任务关联的意见书。
 */
@ExtendWith(MockitoExtension.class)
class SealControllerScopeTest {

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private FileService files;
    @Mock
    private HashChainService hashChain;

    private SealController controller;

    @BeforeEach
    void setUp() {
        controller = new SealController(jdbc, files, hashChain);
    }

    @AfterEach
    void tearDown() {
        DataScopeContext.clear();
    }

    @Test
    void selfScopeLettersFilterByReviewer() {
        DataScopeContext.set(DataScopeContext.Scope.SELF, 11L, 77L, "gov", null);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        Result<List<Map<String, Object>>> result = controller.letters(null, null);

        assertEquals(0, result.getCode());
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq(77L));
        assertTrue(sql.getValue().contains("t.reviewer_id = ?"),
                "SELF 账号的意见书列表必须按经办人过滤");
    }

    @Test
    void selfScopeCannotOpenLetterOfOtherReviewer() {
        DataScopeContext.set(DataScopeContext.Scope.SELF, 11L, 77L, "gov", null);
        when(jdbc.queryForList(anyString(), any(Object[].class))).thenReturn(List.of());

        BizException error = assertThrows(BizException.class, () -> controller.document(9L));

        assertTrue(error.getMessage().contains("意见书不存在"));
        ArgumentCaptor<String> sql = ArgumentCaptor.forClass(String.class);
        verify(jdbc).queryForList(sql.capture(), eq(9L), eq(77L));
        assertTrue(sql.getValue().contains("t.reviewer_id = ?"));
    }
}
