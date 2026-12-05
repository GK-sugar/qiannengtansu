package com.qnct.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.PreparedStatementCreator;
import org.springframework.jdbc.support.KeyHolder;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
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
        doAnswer(invocation -> {
            KeyHolder keyHolder = invocation.getArgument(1);
            keyHolder.getKeyList().add(java.util.Map.of("GENERATED_KEY", 99L));
            return 1;
        }).when(jdbc).update(any(PreparedStatementCreator.class), any(KeyHolder.class));

        FileService service = new FileService(jdbc, storage);
        FileService.Stored stored = service.store("CBAM_CERT", 1L, "x.html", "html", content, 2L, 3L);

        assertEquals(99L, stored.id());
        assertEquals(expectedSha, stored.sha256());
        assertEquals("/files/cbam_cert/x.html", stored.path());
    }
}
