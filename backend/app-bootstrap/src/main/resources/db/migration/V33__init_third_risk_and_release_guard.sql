-- Spec 36: 三方厂商级准入黑名单与菜单权限

CREATE TABLE IF NOT EXISTS game_third_blacklist (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    provider_code VARCHAR(32) NOT NULL COMMENT '厂商编码(ALL或具体厂商)',
    reason VARCHAR(255) NOT NULL DEFAULT '' COMMENT '封禁原因',
    operator_name VARCHAR(64) NOT NULL DEFAULT 'admin' COMMENT '操作人',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_third_blacklist_user_provider (user_id, provider_code),
    KEY idx_third_blacklist_provider (provider_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='三方游戏厂商级准入黑名单表';

INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(78, 12, '三方风控与告警', '/game/third-risk', 'game/ThirdRiskView', 'WarnTriangleFilled', 'game:thirdrisk:list', 2, 12, 1, '2026-12-29 00:00:00'),
(161, 78, '操作三方黑名单', '', '', '', 'game:thirdrisk:save', 3, 1, 1, '2026-12-29 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES (1, 78), (1, 161);
