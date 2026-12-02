package com.qnct.service;

import com.qnct.service.impl.McoalComplianceServiceImpl.ComplianceResult;

public interface McoalComplianceService {
    ComplianceResult check(Long labReportId);
}
