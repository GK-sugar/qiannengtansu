package com.qnct.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 证据链：业务→发票/磅单/运单/化验单/照片逐条关联
 */
@Data
@TableName("ent_evidence_chain")
public class EntEvidenceChain {
    @TableId(type = IdType.AUTO)
    private Long id;
    /** 业务类型：REPORT / PASSPORT / DECLARATION / CALC */
    private String bizType;
    /** 业务主表 id */
    private Long bizId;
    /** 证据类型：INVOICE / WEIGHT_TICKET / TRANSPORT / REPORT_PHOTO / LAB_REPORT / OTHER */
    private String evidenceType;
    /** 关联 sys_file */
    private Long fileId;
    /** 关联 lab_report */
    private Long labReportId;
    /** 发票号 / 磅单号 / 运单号 */
    private String ticketNo;
    /** 物料 / 产品名称 */
    private String materialName;
    /** 数量 / 金额 */
    private BigDecimal amount;
    private String remark;
    private Integer sort;
    private LocalDateTime createTime;
    private Long orgId;
    @TableLogic
    private Integer deleted;
}
