package com.qnct.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
@TableName("fin_credit_apply")
public class FinCreditApply {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String applyNo;
    private Long orgId;
    private String bankName;
    /** 申请额度（万元） */
    private BigDecimal applyQuota;
    /** 批复额度（万元），审批通过后回写 fin_credit_profile.credit_quota */
    private BigDecimal approvedQuota;
    private String purpose;
    private String remark;
    /** SUBMITTED / APPROVING / APPROVED / REJECTED */
    private String status;
    private Long reviewBy;
    private LocalDateTime reviewTime;
    private String reviewComment;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @TableLogic
    private Integer deleted;
}