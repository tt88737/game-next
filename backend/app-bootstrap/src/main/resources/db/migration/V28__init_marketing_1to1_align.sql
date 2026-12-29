-- Spec 31: 1:1 对齐第二批（邀请阶梯、每日流水榜、存钱罐、日常复充返利与菜单权限）

-- 1. 邀请有效充值阶梯表
CREATE TABLE IF NOT EXISTS act_invitation_tier (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    invited_count INT NOT NULL COMMENT '需有效充值直属下级人数',
    min_recharge_amount DECIMAL(18,2) NOT NULL DEFAULT 100.00 COMMENT '下级累计充值门槛',
    reward_amount DECIMAL(18,2) NOT NULL DEFAULT 0.00 COMMENT '奖励金额',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_invitation_tier_status (status, invited_count)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='邀请有效充值阶梯配置表';

INSERT INTO act_invitation_tier (id, invited_count, min_recharge_amount, reward_amount, status) VALUES
(1, 1, 100.00, 18.00, 1),
(2, 5, 100.00, 88.00, 1),
(3, 20, 100.00, 388.00, 1)
ON DUPLICATE KEY UPDATE
    invited_count = VALUES(invited_count),
    min_recharge_amount = VALUES(min_recharge_amount),
    reward_amount = VALUES(reward_amount),
    status = VALUES(status);

-- 2. 存钱罐账户表
CREATE TABLE IF NOT EXISTS act_piggy_bank (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    saved_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '当前可提取蓄水金额',
    total_claimed DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '历史累计提取金额',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_piggy_bank_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员存钱罐表';

-- 3. 日常复充返利阶梯表
CREATE TABLE IF NOT EXISTS act_redeposit_tier (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    period_type VARCHAR(16) NOT NULL DEFAULT 'DAILY' COMMENT '周期类型：DAILY/WEEKLY',
    min_recharge_amount DECIMAL(18,2) NOT NULL DEFAULT 0.00 COMMENT '周期累计复充门槛',
    reward_amount DECIMAL(18,2) NOT NULL DEFAULT 0.00 COMMENT '奖励金额',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_redeposit_tier_status (status, period_type, min_recharge_amount)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='日常复充返利阶梯配置表';

INSERT INTO act_redeposit_tier (id, period_type, min_recharge_amount, reward_amount, status) VALUES
(1, 'DAILY', 500.00, 15.00, 1),
(2, 'DAILY', 2000.00, 68.00, 1)
ON DUPLICATE KEY UPDATE
    period_type = VALUES(period_type),
    min_recharge_amount = VALUES(min_recharge_amount),
    reward_amount = VALUES(reward_amount),
    status = VALUES(status);

-- 4. 系统参数预置（存钱罐与每日流水榜奖金）
INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark) VALUES
('piggy_bank_rate', '存钱罐蓄水比例', '0.005', 'activity', '每笔有效投注按比例自动蓄水'),
('piggy_bank_min_claim', '存钱罐最低提取额', '10.00', 'activity', '存钱罐满额提取最低门槛'),
('daily_rank_top1_bonus', '每日流水榜第1名奖金', '188.00', 'activity', '每日流水排行榜第1名奖励'),
('daily_rank_top2_bonus', '每日流水榜第2名奖金', '88.00', 'activity', '每日流水排行榜第2名奖励'),
('daily_rank_top3_bonus', '每日流水榜第3名奖金', '38.00', 'activity', '每日流水排行榜第3名奖励')
ON DUPLICATE KEY UPDATE
    config_name = VALUES(config_name),
    config_value = VALUES(config_value),
    config_group = VALUES(config_group),
    remark = VALUES(remark);

-- 5. 后台菜单与按钮权限（授权超级管理员 role_id = 1）
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(71, 21, '营销阶梯配置', '/activity/marketing-1to1', 'activity/Marketing1to1View', 'TrendCharts', 'activity:marketing:list', 2, 7, 1, '2026-12-25 00:00:00'),
(147, 71, '保存营销阶梯配置', '', '', '', 'activity:marketing:save', 3, 1, 1, '2026-12-25 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 71),
(1, 147);
