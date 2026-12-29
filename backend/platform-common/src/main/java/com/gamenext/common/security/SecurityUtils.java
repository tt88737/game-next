package com.gamenext.common.security;

import com.gamenext.common.exception.BizException;
import com.gamenext.common.exception.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 安全上下文工具类，统一从服务端获取当前登录用户。
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static LoginUser getCurrentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser loginUser)) {
            throw new BizException(ErrorCode.UNAUTHORIZED);
        }
        return loginUser;
    }

    public static Long getCurrentUserId() {
        return getCurrentUser().getUserId();
    }

    public static String getCurrentAccount() {
        return getCurrentUser().getAccount();
    }

    public static boolean isAdmin() {
        return LoginUser.TYPE_ADMIN.equals(getCurrentUser().getUserType());
    }

    public static boolean isH5() {
        return LoginUser.TYPE_H5.equals(getCurrentUser().getUserType());
    }

    public static boolean hasRole(String roleCode) {
        if (roleCode == null) {
            return false;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser loginUser)) {
            return false;
        }
        return loginUser.getRoles() != null && loginUser.getRoles().contains(roleCode);
    }
}
