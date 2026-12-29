-- 系统管理细化：新增 sys_config 参数表、预置常用系统参数、新增菜单管理与系统参数菜单并授权超级管理员

CREATE TABLE IF NOT EXISTS sys_config (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    config_key VARCHAR(100) NOT NULL COMMENT '参数键',
    config_name VARCHAR(100) NOT NULL COMMENT '参数名称',
    config_value VARCHAR(500) NOT NULL COMMENT '参数值',
    config_group VARCHAR(50) NOT NULL DEFAULT 'general' COMMENT '参数分组',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_config_key (config_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统参数配置表';

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark) VALUES
('site_name', '站点名称', 'Game Next', 'general', '平台展示名称'),
('min_withdraw_amount', '最低提现金额', '100', 'finance', '单笔提现最低金额限制'),
('safe_daily_rate', '保险箱日利率', '0.001', 'finance', '保险箱每日收益利率'),
('checkin_min_recharge', '签到日充门槛', '100', 'activity', '每日签到所需最低充值门槛'),
('lottery_fee_rate', '彩票抽水比例', '0.05', 'game', '彩票游戏平台抽水比例');

INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(33, 2, '菜单管理', '/system/menus', 'system/menus/index', 'Menu', 'system:menu:list', 2, 3, 1, '2026-12-21 00:00:00'),
(34, 2, '系统参数', '/system/configs', 'system/configs/index', 'Tools', 'system:config:list', 2, 4, 1, '2026-12-21 00:00:00');

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 33),
(1, 34);
