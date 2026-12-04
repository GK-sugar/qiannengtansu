package com.qnct.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.when;

/**
 * sys_file 必须落库 SHA-256，供 CBAM 证书四值一致校验。
 */
@ExtendWith(MockitoExtension.class)
class FileServiceTest {

    @Mock
    private JdbcTemplate jdbc;
    @Mock
    private StorageGateway storage;

    @Test
    void storePersistsSha256IntoSystemFile() {
        byte[] content = "<html>cert</html>".getBytes(StandardCharsets.UTF_8);
        String expectedSha = FileService.sha256(content);

        when(storage.save("cbam_cert", "html", content)).thenReturn("/files/cbam_cert/x.html");
        when(jdbc.queryForObject("SELECT LAST_INSERT_ID()", Long.class)).thenReturn(99L);

        AtomicReference<String> sqlRef = new AtomicReference<>();
        AtomicReference<Object[]> argsRef = new AtomicReference<>();
        doAnswer(invocation -> {
            Object[] all = invocation.getArguments();
            sqlRef.set((String) all[0]);
            argsRef.set(java.util.Arrays.copyOfRange(all, 1, all.length));
            return 1;
        }).when(jdbc).update(anyString(), any(Object[].class));

        FileService service = new FileService(jdbc, storage);
        FileService.Stored stored = service.store("CBAM_CERT", 1L, "x.html", "html", content, 2L, 3L);

        assertEquals(expectedSha, stored.sha256());
        assertNotNull(sqlRef.get());
        assertTrue(sqlRef.get().contains("sha256"));
        assertNotNull(argsRef.get());
        assertEquals(expectedSha, argsRef.get()[7]);
        assertEquals("CBAM_CERT", argsRef.get()[9]);
    }
}
