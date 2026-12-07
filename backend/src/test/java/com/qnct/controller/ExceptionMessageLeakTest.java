package com.qnct.controller;

import com.qnct.common.BizException;
import com.qnct.audit.AuditLogWriter;
import com.qnct.controller.gov.FactorController;
import com.qnct.mapper.EmissionFactorMapper;
import com.qnct.security.LoginUser;
import com.qnct.service.FileService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * ISSUE-1 回归：底层异常文本不得透传客户端。
 */
class ExceptionMessageLeakTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void uploadReadFailureDoesNotLeakFilePath() throws Exception {
        MultipartFile file = mock(MultipartFile.class);
        when(file.isEmpty()).thenReturn(false);
        when(file.getOriginalFilename()).thenReturn("scan.pdf");
        when(file.getSize()).thenReturn(128L);
        when(file.getBytes()).thenThrow(new IOException("open failed: /opt/qnct/secret/scan.pdf"));

        LoginUser user = new LoginUser(4L, "enterprise", "王总", "enterprise", 1001L,
                "贵州黔能矿业有限责任公司", "ROLE_ENTERPRISE", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));

        FileController controller = new FileController(mock(FileService.class),
                mock(JdbcTemplate.class), mock(AuditLogWriter.class));
        BizException error = assertThrows(BizException.class,
                () -> controller.upload(file, "EVIDENCE", 1L));

        assertTrue(error.getMessage().contains("读取上传文件失败"));
        assertFalse(error.getMessage().contains("/opt/qnct/secret"));
    }

    @Test
    void factorLookupFailureDoesNotLeakSql() {
        EmissionFactorMapper mapper = mock(EmissionFactorMapper.class);
        when(mapper.selectById(99L)).thenThrow(new RuntimeException(
                "SQLSyntaxErrorException: SELECT * FROM emission_factor WHERE id = 99"));

        FactorController controller = new FactorController(mapper, mock(ApplicationEventPublisher.class));
        BizException error = assertThrows(BizException.class, () -> controller.activate(99L));

        assertTrue(error.getMessage().contains("因子库暂时不可用"));
        assertFalse(error.getMessage().contains("SELECT"));
        assertFalse(error.getMessage().contains("emission_factor"));
    }
}
