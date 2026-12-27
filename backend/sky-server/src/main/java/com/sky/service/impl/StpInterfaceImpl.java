package com.sky.service.impl;

import cn.dev33.satoken.stp.StpInterface;
import com.sky.mapper.PermissionMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class StpInterfaceImpl implements StpInterface {

    @Autowired
    private PermissionMapper permissionMapper;

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        return permissionMapper.listPermissionsByUserId(toLong(loginId));
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        return permissionMapper.listRolesByUserId(toLong(loginId));
    }

    private Long toLong(Object loginId) {
        if (loginId == null) {
            return null;
        }
        if (loginId instanceof Number) {
            return ((Number) loginId).longValue();
        }
        return Long.valueOf(String.valueOf(loginId));
    }
}
