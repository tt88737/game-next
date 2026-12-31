package com.gamenext.system.security;

import com.gamenext.common.api.PermissionQueryApi;
import com.gamenext.common.security.SecurityUtils;
import com.gamenext.system.entity.SysMenu;
import com.gamenext.system.mapper.SysMenuMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 按钮级权限实时校验器，供 @PreAuthorize("@perm.has('...')") 调用。
 */
@Component("perm")
@RequiredArgsConstructor
public class PermissionChecker implements PermissionQueryApi {

    private final SysMenuMapper sysMenuMapper;

    @Override
    public boolean hasPermission(String permission) {
        return has(permission);
    }

    public boolean has(String permission) {
        if (!StringUtils.hasText(permission)) {
            return false;
        }
        if (SecurityUtils.hasRole("SUPER_ADMIN")) {
            return true;
        }
        Long userId = SecurityUtils.getCurrentUserId();
        List<SysMenu> menus = sysMenuMapper.selectMenusByUserId(userId);
        return menus.stream()
                .map(SysMenu::getPermission)
                .filter(StringUtils::hasText)
                .anyMatch(permission::equals);
    }
}
