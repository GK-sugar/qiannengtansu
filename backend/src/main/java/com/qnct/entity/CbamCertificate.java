package com.qnct.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("cbam_certificate")
public class CbamCertificate {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String certNo;
    private Long orgId;
    private String orgName;
    private Long reportId;
    private String cnCode;
    private String productName;
    private Integer periodYear;
    private Double volumeCo2e;
    private Double euaPriceEur;
    private String status;
    private Long issueBy;
    private LocalDateTime issueTime;
    private Long revokeBy;
    private LocalDateTime revokeTime;
    private String revokeReason;
    private String verifyHash;
    private String verifyCode;
    private Long pdfFileId;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Integer deleted;
}
