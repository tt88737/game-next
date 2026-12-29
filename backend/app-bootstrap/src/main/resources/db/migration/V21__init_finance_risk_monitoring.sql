-- V21: 提现锁单、自动出款规则与反刷/派奖监控处罚

-- 1. finance_withdraw_order 新增锁单字段
ALTER TABLE finance_withdraw_order ADD COLUMN lock_admin_id BIGINT NULL COMMENT '锁单管理员ID';
ALTER TABLE finance_withdraw_order ADD COLUMN lock_admin_name VARCHAR(64) NULL COMMENT '锁单管理员账号';
ALTER TABLE finance_withdraw_order ADD COLUMN locked_at DATETIME NULL COMMENT '锁单时间(UTC)';

-- 2. sys_config 预置自动出款规则
INSERT IGNORE INTO sys_config (config_key, config_name, config_value, config_group, remark) VALUES
('auto_withdraw_enabled', '是否开启小额自动出款', 'false', 'finance', '开启后低于阈值且无风控黑名单的提现自动完成出款'),
('auto_withdraw_max_amount', '自动出款单笔金额上限', '100.00', 'finance', '自动出款最大允许单笔金额');

-- 3. 新增违规处罚记录表
CREATE TABLE IF NOT EXISTS risk_penalty_record (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    username VARCHAR(64) NOT NULL COMMENT '会员账号',
    penalty_type VARCHAR(32) NOT NULL COMMENT '处罚类型',
    amount_deducted DECIMAL(18,2) NOT NULL DEFAULT 0.00 COMMENT '扣款金额',
    reason VARCHAR(255) NOT NULL DEFAULT '' COMMENT '处罚原因',
    operator_name VARCHAR(64) NOT NULL COMMENT '操作管理员账号',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_risk_penalty_user_id (user_id),
    KEY idx_risk_penalty_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='风控违规处罚记录表';

-- 4. 后台菜单与按钮权限（会员管理 parent_id=5）
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(54, 5, '风险监控与处罚', '/member/monitoring', 'member/MonitoringView', 'Monitor', 'member:monitor:list', 2, 6, 1, '2026-12-25 00:00:00'),
(141, 54, '执行处罚', '', '', '', 'member:monitor:save', 3, 1, 1, '2026-12-25 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 54),
(1, 141);
