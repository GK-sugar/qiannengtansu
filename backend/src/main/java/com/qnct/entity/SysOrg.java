package com.qnct.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/** 组织/机构表；认证时只使用其启用状态与名称。 */
@Data
@TableName("sys_org")
public class SysOrg {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String orgType;
    private String name;
    private String shortName;
    private String orgCode;
    private Long parentId;
    private String province;
    private String city;
    private String district;
    private String address;
    private String industryCode;
    private String industryType;
    private String legalPerson;
    private String contactName;
    private String contactPhone;
    private String creditRating;
    private String logoUrl;
    private String licenseUrl;
    private String status;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
    private Long createBy;
    private Long updateBy;
    @TableLogic
    private Integer deleted;
}
