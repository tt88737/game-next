package com.gamenext.common.api;

/**
 * 跨模块权限校验查询接口（由 module-system 实现）。
 */
public interface PermissionQueryApi {

    /**
     * 判断当前登录管理员是否拥有指定按钮/接口权限标识。
     */
    boolean hasPermission(String permission);
}
