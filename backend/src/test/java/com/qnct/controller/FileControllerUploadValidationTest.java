package com.qnct.controller;

import com.qnct.audit.AuditLogWriter;
import com.qnct.common.BizException;
import com.qnct.common.Result;
import com.qnct.security.LoginUser;
import com.qnct.service.FileService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FileControllerUploadValidationTest {

    private static final long ORG_ID = 1001L;
    private static final long USER_ID = 4L;

    @Mock
    private FileService files;
    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private AuditLogWriter auditWriter;

    private FileController controller;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(USER_ID, "enterprise", "王矿长", "enterprise",
                ORG_ID, "贵州黔能矿业", "ROLE_ENTERPRISE", "ORG");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        controller = new FileController(files, jdbc, auditWriter);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void rejectsHtmlExtension() {
        MockMultipartFile file = file("evil.html", "<html><script>alert(1)</script>".getBytes(StandardCharsets.UTF_8));

        BizException error = assertThrows(BizException.class,
                () -> controller.upload(file, "EVIDENCE", null));

        assertEquals(400, error.getCode());
        verify(files, never()).store(anyString(), any(), anyString(), anyString(), any(), any(), any());
    }

    @Test
    void rejectsExecutableDisguisedAsPdf() {
        MockMultipartFile file = file("scan.pdf", "MZ\u0090\u0000executable".getBytes(StandardCharsets.ISO_8859_1));

        BizException error = assertThrows(BizException.class,
                () -> controller.upload(file, "EVIDENCE", null));

        assertEquals(400, error.getCode());
        verify(files, never()).store(anyString(), any(), anyString(), anyString(), any(), any(), any());
    }

    @Test
    void rejectsHtmlDisguisedAsPdf() {
        MockMultipartFile file = file("scan.pdf", "<!DOCTYPE html><html></html>".getBytes(StandardCharsets.UTF_8));

        BizException error = assertThrows(BizException.class,
                () -> controller.upload(file, "EVIDENCE", null));

        assertEquals(400, error.getCode());
        verify(files, never()).store(anyString(), any(), anyString(), anyString(), any(), any(), any());
    }

    @Test
    void acceptsRealPdfAndCsv() {
        when(files.store(eq("EVIDENCE"), isNull(), anyString(), eq("pdf"), any(byte[].class),
                eq(ORG_ID), eq(USER_ID)))
                .thenReturn(new FileService.Stored(88L, "scan.pdf", "/tmp/scan.pdf", 10L, "sha"));
        Result<Map<String, Object>> pdf = controller.upload(
                file("scan.pdf", "%PDF-1.7\ncontent".getBytes(StandardCharsets.US_ASCII)), "EVIDENCE", null);

        assertEquals(0, pdf.getCode());
        assertEquals(88L, pdf.getData().get("fileId"));

        when(files.store(eq("EVIDENCE"), isNull(), anyString(), eq("csv"), any(byte[].class),
                eq(ORG_ID), eq(USER_ID)))
                .thenReturn(new FileService.Stored(89L, "data.csv", "/tmp/data.csv", 10L, "sha"));
        Result<Map<String, Object>> csv = controller.upload(
                file("data.csv", "a,b\n1,2".getBytes(StandardCharsets.UTF_8)), "EVIDENCE", null);

        assertEquals(0, csv.getCode());
        assertEquals(89L, csv.getData().get("fileId"));
    }

    private MockMultipartFile file(String name, byte[] content) {
        return new MockMultipartFile("file", name, "application/octet-stream", content);
    }
}
