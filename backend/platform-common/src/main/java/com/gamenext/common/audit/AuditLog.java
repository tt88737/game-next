package com.gamenext.common.audit;

import java.lang.annotation.*;

/**
 * 管理员操作审计日志注解。
 */
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface AuditLog {

    /**
     * 操作模块（如：系统管理、财务管理、认证中心）。
     */
    String module() default "";

    /**
     * 操作动作描述（如：管理员登录、修改系统参数、审核充值通过）。
     */
    String action() default "";
}
