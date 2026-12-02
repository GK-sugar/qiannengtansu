package com.qnct.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.qnct.common.PageResult;
import com.qnct.entity.SysNotification;
import com.qnct.entity.SysUser;
import com.qnct.mapper.SysNotificationMapper;
import com.qnct.mapper.SysUserMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 站内通知中心：统一承接审批退回、核查派发/完成、因子生效、整改提交、授信申请等事件。
 * 列表与未读数仅来自 sys_notification，不构造演示通知。
 */
@Slf4j
@Service
public class NotificationService {

    private final SysNotificationMapper mapper;
    private final SysUserMapper userMapper;

    public NotificationService(SysNotificationMapper mapper, SysUserMapper userMapper) {
        this.mapper = mapper;
        this.userMapper = userMapper;
    }

    public void send(Long userId, String bizType, String title, String content) {
        if (userId == null) {
            return;
        }
        try {
            SysNotification n = new SysNotification();
            n.setUserId(userId);
            n.setBizType(bizType);
            n.setTitle(title);
            n.setContent(content);
            n.setReadFlag(0);
            n.setCreateTime(LocalDateTime.now());
            mapper.insert(n);
        } catch (Exception e) {
            log.warn("站内通知落库失败（{} -> {}）：{}", bizType, userId, e.getMessage());
        }
    }

    /** 按机构广播：先按 sys_user.org_id 找接收人（最多 10 人），用于触达企业/部门 */
    public void sendToOrg(Long orgId, String bizType, String title, String content) {
        if (orgId == null) {
            return;
        }
        try {
            List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getOrgId, orgId).last("limit 10"));
            for (SysUser u : users) {
                send(u.getId(), bizType, title, content);
            }
        } catch (Exception e) {
            log.warn("站内通知按机构广播失败（{}）：{}", orgId, e.getMessage());
        }
    }

    /** 全站广播（仅 ENABLED 账号，最多 200 人），用于合规日历等定时提醒 */
    public void sendGlobal(String bizType, String title, String content) {
        try {
            List<SysUser> users = userMapper.selectList(new LambdaQueryWrapper<SysUser>()
                    .eq(SysUser::getStatus, "ENABLED").last("limit 200"));
            for (SysUser u : users) {
                send(u.getId(), bizType, title, content);
            }
        } catch (Exception e) {
            log.warn("站内通知全站广播失败（{}）：{}", bizType, e.getMessage());
        }
    }

    public PageResult<SysNotification> list(Long userId, long page, long size, boolean unreadOnly) {
        try {
            Page<SysNotification> p = mapper.selectPage(new Page<>(page, size),
                    new LambdaQueryWrapper<SysNotification>()
                            .eq(SysNotification::getUserId, userId)
                            .eq(unreadOnly, SysNotification::getReadFlag, 0)
                            .orderByDesc(SysNotification::getCreateTime));
            return PageResult.of(p);
        } catch (Exception e) {
            log.warn("站内通知列表读取失败（{}）：{}", userId, e.getMessage());
            return PageResult.of(List.of(), 0, page, size);
        }
    }

    public long unreadCount(Long userId) {
        try {
            Long n = mapper.selectCount(new LambdaQueryWrapper<SysNotification>()
                    .eq(SysNotification::getUserId, userId)
                    .eq(SysNotification::getReadFlag, 0));
            return n == null ? 0 : n;
        } catch (Exception e) {
            log.warn("站内通知未读数读取失败（{}）：{}", userId, e.getMessage());
            return 0;
        }
    }

    public boolean markRead(Long id, Long userId) {
        try {
            SysNotification n = mapper.selectById(id);
            if (n == null || !n.getUserId().equals(userId)) {
                return false;
            }
            n.setReadFlag(1);
            n.setReadTime(LocalDateTime.now());
            mapper.updateById(n);
            return true;
        } catch (Exception e) {
            return true;
        }
    }

    public int markAllRead(Long userId) {
        try {
            return mapper.update(null, new LambdaUpdateWrapper<SysNotification>()
                    .eq(SysNotification::getUserId, userId)
                    .eq(SysNotification::getReadFlag, 0)
                    .set(SysNotification::getReadFlag, 1)
                    .set(SysNotification::getReadTime, LocalDateTime.now()));
        } catch (Exception e) {
            return 0;
        }
    }

}