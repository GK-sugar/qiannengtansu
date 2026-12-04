package com.qnct.controller;

import com.qnct.common.BizException;
import com.qnct.security.LoginUser;
import com.qnct.service.FileService;
import com.qnct.service.HashChainService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

/**
 * CBAM 证书文件下载授权：签发端 + 所属企业可下载，其他角色 403。
 */
@ExtendWith(MockitoExtension.class)
class FileControllerDownloadAuthTest {

    private static final long FILE_ID = 88L;
    private static final long CERT_ORG_ID = 1001L;
    private static final byte[] CONTENT = "<html>cert</html>".getBytes(StandardCharsets.UTF_8);

    @Mock
    private FileService files;
    @Mock
    private HashChainService hashChain;

    private FileController controller;
    private Map<String, Object> meta;

    @BeforeEach
    void setUp() {
        controller = new FileController(files, hashChain);
        meta = new LinkedHashMap<>();
        meta.put("id", FILE_ID);
        meta.put("biz_type", "CBAM_CERT");
        meta.put("org_id", CERT_ORG_ID);
        meta.put("file_name", "cert.html");
        meta.put("file_path", "/tmp/cert.html");
        meta.put("sha256", "c".repeat(64));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void login(String roleKey, long orgId) {
        String authority = "ROLE_" + roleKey.toUpperCase();
        LoginUser user = new LoginUser(1L, roleKey, roleKey, roleKey, orgId, "org", authority, "SELF");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    private void stubFind() {
        when(files.find(FILE_ID)).thenReturn(meta);
    }

    private void stubRead() {
        when(files.read(meta)).thenReturn(CONTENT);
    }

    @Test
    void certificateOwnerEnterpriseCanDownload() {
        stubFind();
        stubRead();
        login("enterprise", CERT_ORG_ID);

        ResponseEntity<byte[]> response = controller.download(FILE_ID);

        assertEquals(200, response.getStatusCode().value());
        assertArrayEquals(CONTENT, response.getBody());
    }

    @Test
    void otherEnterpriseCannotDownloadCertificate() {
        stubFind();
        login("enterprise", 2002L);

        BizException ex = assertThrows(BizException.class, () -> controller.download(FILE_ID));

        assertEquals(403, ex.getCode());
    }

    @Test
    void nationalCanDownloadCertificate() {
        stubFind();
        stubRead();
        login("national", 1L);

        ResponseEntity<byte[]> response = controller.download(FILE_ID);

        assertEquals(200, response.getStatusCode().value());
        assertArrayEquals(CONTENT, response.getBody());
    }

    @Test
    void agencyCannotDownloadCertificateByDefault() {
        stubFind();
        login("agency", 2L);

        BizException ex = assertThrows(BizException.class, () -> controller.download(FILE_ID));

        assertEquals(403, ex.getCode());
    }
}
