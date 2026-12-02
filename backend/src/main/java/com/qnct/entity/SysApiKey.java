package com.qnct.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("sys_api_key")
public class SysApiKey {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String keyName;
    private String apiKeyHash;
    private Long orgId;
    private String roleKey;
    private String scope;
    private Integer rateLimitPerMin;
    private String status;
    private LocalDateTime expireTime;
    private String remark;
    private Long createBy;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
