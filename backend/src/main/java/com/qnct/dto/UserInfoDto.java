package com.qnct.dto;

import java.util.List;

public record UserInfoDto(
        Long id,
        String username,
        String realName,
        String roleKey,
        Long orgId,
        String orgName,
        String dataScope,
        String homePath,
        List<String> permissions,
        List<String> menuPaths) {
}