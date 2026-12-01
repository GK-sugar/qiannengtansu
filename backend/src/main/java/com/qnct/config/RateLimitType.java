package com.qnct.config;

/** 限流维度。 */
public enum RateLimitType {

    /** 按客户端 IP 限流（接口未登录时的默认选择） */
    IP,

    /** 按登录用户 ID 限流（仅在接口已登录时生效；未登录回落到 IP） */
    USER,

    /** 优先用登录用户 ID，未登录则回落到 IP；两者同维度独立计数 */
    IP_OR_USER
}
