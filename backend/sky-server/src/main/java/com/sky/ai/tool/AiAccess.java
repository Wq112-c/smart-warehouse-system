package com.sky.ai.tool;

import java.util.Collection;
import java.util.TreeSet;

/** 一次请求的授权快照，异步工具线程不依赖登录线程上下文。 */
public final class AiAccess {
    private final Long userId;
    private final TreeSet<String> permissions;

    public AiAccess(Long userId, Collection<String> permissions) {
        this.userId = java.util.Objects.requireNonNull(userId);
        this.permissions = new TreeSet<>(permissions);
    }

    public Long userId() { return userId; }

    public boolean allows(String permission) {
        return permissions.contains(permission);
    }

    public String scope() {
        return userId + ":v2:" + String.join(",", permissions);
    }

    public String prompt() {
        return "仅使用此次提供的工具，未提供对应工具时说明无查询权限，不得猜测。"
                + (allows("order:listAll") ? "" : "订单统计只包含当前用户自己的订单。");
    }
}
