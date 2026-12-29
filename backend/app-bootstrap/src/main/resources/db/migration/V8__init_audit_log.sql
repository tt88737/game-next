-- 管理员操作审计日志表与菜单权限

CREATE TABLE IF NOT EXISTS sys_audit_log (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    operator_id BIGINT NULL COMMENT '操作人ID',
    operator_name VARCHAR(64) NOT NULL DEFAULT '' COMMENT '操作人账号',
    module VARCHAR(50) NOT NULL COMMENT '操作模块',
    action VARCHAR(100) NOT NULL COMMENT '操作动作',
    target_id VARCHAR(64) NOT NULL DEFAULT '' COMMENT '目标资源ID',
    request_method VARCHAR(10) NOT NULL DEFAULT '' COMMENT 'HTTP请求方法',
    request_uri VARCHAR(255) NOT NULL DEFAULT '' COMMENT '请求URI',
    request_params TEXT COMMENT '脱敏请求参数',
    client_ip VARCHAR(64) NOT NULL DEFAULT '' COMMENT '客户端IP',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '1成功 0失败',
    error_msg VARCHAR(500) NOT NULL DEFAULT '' COMMENT '错误摘要',
    cost_ms BIGINT NOT NULL DEFAULT 0 COMMENT '耗时(ms)',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    INDEX idx_create_time (create_time),
    INDEX idx_operator_time (operator_id, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='管理员操作审计日志表';

INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(35, 2, '操作日志', '/system/audit-logs', 'system/audit-logs/index', 'Document', 'system:audit:list', 2, 5, 1, '2026-12-21 00:00:00');

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 35);
