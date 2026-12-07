package com.qnct.service;

import com.qnct.entity.GovInspectionTask;
import com.qnct.mapper.GovCheckinRecordMapper;
import com.qnct.mapper.GovInspectionTaskMapper;
import com.qnct.mapper.SysOrgMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.lang.reflect.Method;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(MockitoExtension.class)
class InspectionServiceViewTest {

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

    @Test
    void taskViewExposesTaskNoAndNumericIdForCheckinContract() throws Exception {
        InspectionService service = new InspectionService(
                taskMapper, checkinMapper, orgMapper, geo, storage, events, files, hashChain);
        GovInspectionTask task = new GovInspectionTask();
        task.setId(6521L);
        task.setTaskNo("HC-2026-0001");
        task.setTitle("出口产品碳数据核查");
        task.setStatus("PENDING");
        task.setRadiusM(200);

        Method view = InspectionService.class.getDeclaredMethod("view", GovInspectionTask.class, long.class);
        view.setAccessible(true);
        @SuppressWarnings("unchecked")
        Map<String, Object> out = (Map<String, Object>) view.invoke(service, task, 0L);

        assertEquals("HC-2026-0001", out.get("taskNo"));
        assertEquals(6521L, out.get("id"));
        assertEquals("HC-2026-0001", out.get("taskId"));
    }
}
