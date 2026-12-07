package com.qnct.service;

import com.qnct.entity.GovCheckinRecord;
import com.qnct.entity.GovInspectionTask;
import com.qnct.entity.SysHashChain;
import com.qnct.mapper.GovCheckinRecordMapper;
import com.qnct.mapper.GovInspectionTaskMapper;
import com.qnct.mapper.SysOrgMapper;
import com.qnct.security.DataScopeContext;
import com.qnct.security.LoginUser;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** ISSUE-40：核查归档必须生成真实文件并上链，不能只返回 archived=true。 */
@ExtendWith(MockitoExtension.class)
class InspectionServiceArchiveTest {

    private static final long TASK_ID = 6501L;

    @Mock
    private GovInspectionTaskMapper taskMapper;
    @Mock
    private GovCheckinRecordMapper checkinMapper;
    @Mock
    private SysOrgMapper orgMapper;
    @Mock
    private GeoService geo;
    @Mock
    private StorageGateway storage;
    @Mock
    private ApplicationEventPublisher events;
    @Mock
    private FileService files;
    @Mock
    private HashChainService hashChain;

    private InspectionService service;

    @BeforeEach
    void setUp() {
        LoginUser user = new LoginUser(2L, "gov", "李处长", "gov",
                1L, "贵州省生态环境厅", "ROLE_GOV", "ALL");
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
        DataScopeContext.set(DataScopeContext.Scope.ALL, 1L, 2L, "gov", null);
        service = new InspectionService(taskMapper, checkinMapper, orgMapper, geo, storage,
                events, files, hashChain);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        DataScopeContext.clear();
    }

    private GovInspectionTask task() {
        GovInspectionTask t = new GovInspectionTask();
        t.setId(TASK_ID);
        t.setTaskNo("HC-2026-0101");
        t.setTitle("出口产品碳数据核查");
        t.setType("数据核查");
        t.setOrgId(1001L);
        t.setStatus("DONE");
        t.setFinishTime(LocalDateTime.now().minusHours(2));
        return t;
    }

    @Test
    void archiveStoresFileChainsAndPersistsFileId() {
        when(taskMapper.selectById(TASK_ID)).thenReturn(task());
        GovCheckinRecord a = new GovCheckinRecord();
        a.setCheckinTime(LocalDateTime.now().minusHours(3));
        a.setStatus("VALID");
        when(checkinMapper.selectList(any())).thenReturn(List.of(a));
        when(checkinMapper.selectCount(any())).thenReturn(1L);
        when(files.store(eq("INSPECTION_ARCHIVE"), eq(TASK_ID), anyString(), eq("html"),
                any(byte[].class), eq(1001L), eq(2L)))
                .thenReturn(new FileService.Stored(701L, "HC-2026-0101_核查归档.html",
                        "/tmp/hc.html", 512, "archive-sha"));
        SysHashChain block = new SysHashChain();
        block.setBlockSeq(740L);
        block.setDataHash("archive-hash");
        when(hashChain.append(eq("INSPECTION_ARCHIVE"), eq(TASK_ID), eq("HC-2026-0101"),
                anyMap(), eq(2L))).thenReturn(block);

        Map<String, Object> out = service.archive(TASK_ID);

        assertEquals(true, out.get("archived"));
        assertEquals(false, out.get("already"));
        assertEquals(701L, out.get("fileId"));
        assertEquals(740L, out.get("blockSeq"));
        verify(taskMapper).updateById(org.mockito.ArgumentMatchers.<GovInspectionTask>argThat(
                t -> t.getArchiveFileId() != null && t.getArchiveFileId() == 701L));
    }

    @Test
    void repeatedArchiveReturnsExistingFileWithoutNewChainBlock() {
        GovInspectionTask t = task();
        t.setArchiveFileId(701L);
        t.setArchiveTime(LocalDateTime.now().minusMinutes(5));
        when(taskMapper.selectById(TASK_ID)).thenReturn(t);
        when(checkinMapper.selectCount(any())).thenReturn(1L);

        Map<String, Object> out = service.archive(TASK_ID);

        assertEquals(true, out.get("already"));
        assertEquals(701L, out.get("fileId"));
        verify(files, never()).store(anyString(), any(), anyString(), anyString(),
                any(byte[].class), any(), any());
        verify(hashChain, never()).append(anyString(), any(), anyString(), anyMap(), any());
    }
}
