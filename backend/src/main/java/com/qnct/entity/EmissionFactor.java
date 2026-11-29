package com.qnct.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
@TableName("emission_factor")
public class EmissionFactor {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String factorCode;
    private String factorName;
    private String category;
    private BigDecimal factorValue;
    private String unit;
    private String scope;
    /** 因子发布年度（全国/省级口径按年更新） */
    private Integer factorYear;
    /** 地域口径：NATIONAL / PROVINCE_GZ / REGIONAL / CBAM_DEFAULT */
    private String geoScope;
    private String version;
    private String sourceOrg;
    private Long ownerOrgId;
    private String dataScope;
    private LocalDate validFrom;
    private LocalDate validTo;
    private String status;
    private Long auditBy;
    private LocalDateTime auditTime;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    @TableLogic
    private Integer deleted;
}