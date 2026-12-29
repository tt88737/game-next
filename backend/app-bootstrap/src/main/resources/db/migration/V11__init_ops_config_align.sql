-- 运营核心配置对齐（支付通道 / 活动与转盘规则 / 代理返佣比例）
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，时间 DATETIME

CREATE TABLE IF NOT EXISTS finance_pay_channel (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    channel_code VARCHAR(32) NOT NULL COMMENT '通道编码',
    channel_name VARCHAR(64) NOT NULL COMMENT '通道名称',
    channel_type VARCHAR(16) NOT NULL COMMENT '通道类型：BANK/USDT/FAST',
    account_name VARCHAR(64) NOT NULL DEFAULT '' COMMENT '收款户名',
    account_no VARCHAR(128) NOT NULL DEFAULT '' COMMENT '收款账号/地址',
    min_amount DECIMAL(18,2) NOT NULL DEFAULT 10.00 COMMENT '单笔最小金额',
    max_amount DECIMAL(18,2) NOT NULL DEFAULT 50000.00 COMMENT '单笔最大金额',
    bonus_rate DECIMAL(8,4) NOT NULL DEFAULT 0.0000 COMMENT '充值赠送比例',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_channel_code (channel_code),
    KEY idx_channel_status_sort (status, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付/充值通道配置表';

CREATE TABLE IF NOT EXISTS act_tier_config (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    act_code VARCHAR(32) NOT NULL COMMENT '活动编码：CHECK_IN/FIRST_RECHARGE/NEW_USER',
    tier_no INT NOT NULL COMMENT '档位序号',
    tier_name VARCHAR(64) NOT NULL COMMENT '档位名称',
    threshold_amount DECIMAL(18,2) NOT NULL DEFAULT 0.00 COMMENT '门槛金额（首充金额/累计有效投注）',
    reward_amount DECIMAL(18,2) NOT NULL DEFAULT 0.00 COMMENT '奖励金额',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_act_tier (act_code, tier_no),
    KEY idx_act_status (act_code, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动档位规则配置表';

CREATE TABLE IF NOT EXISTS act_turntable_slot (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    slot_no INT NOT NULL COMMENT '格子序号(1~8)',
    label VARCHAR(64) NOT NULL COMMENT '奖品名称',
    reward_amount DECIMAL(18,2) NOT NULL DEFAULT 0.00 COMMENT '奖励金额',
    weight INT NOT NULL DEFAULT 0 COMMENT '抽奖权重',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_slot_no (slot_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='幸运大转盘格子配置表';

CREATE TABLE IF NOT EXISTS member_rebate_config (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    level_no INT NOT NULL COMMENT '代理层级(1~6)',
    level_name VARCHAR(64) NOT NULL COMMENT '层级名称',
    rebate_rate DECIMAL(8,4) NOT NULL DEFAULT 0.0000 COMMENT '返佣比例',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_level_no (level_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='代理返佣比例配置表';

-- 预置支付通道（3 条）
INSERT INTO finance_pay_channel (id, channel_code, channel_name, channel_type, account_name, account_no, min_amount, max_amount, bonus_rate, sort_order, status, remark, create_time, update_time) VALUES
(1, 'BANK_TRANSFER', '银行卡转账', 'BANK', '平台财务专户', '6222020012345678', 100.00, 50000.00, 0.0000, 1, 1, '支持各大银行网银/手机银行转账', '2026-12-22 00:00:00', '2026-12-22 00:00:00'),
(2, 'USDT_TRC20', 'USDT-TRC20', 'USDT', 'TRC20 收款地址', 'T9yD14Nj9j7xAB4dbGeiX9h8unkKHxuWwb', 100.00, 100000.00, 0.0100, 2, 1, 'TRC20 链路充值额外赠送 1%', '2026-12-22 00:00:00', '2026-12-22 00:00:00'),
(3, 'ONLINE_FAST', '网银快捷', 'FAST', '快捷支付通道', 'FAST-PAY-MCH-001', 50.00, 20000.00, 0.0000, 3, 1, '小额极速到账', '2026-12-22 00:00:00', '2026-12-22 00:00:00');

-- 预置活动档位（签到 7 天 + 首充 4 档 + 新人礼包 3 档）
INSERT INTO act_tier_config (act_code, tier_no, tier_name, threshold_amount, reward_amount, status, update_time) VALUES
('CHECK_IN', 1, '第1天', 0.00, 10.00, 1, '2026-12-22 00:00:00'),
('CHECK_IN', 2, '第2天', 0.00, 20.00, 1, '2026-12-22 00:00:00'),
('CHECK_IN', 3, '第3天', 0.00, 30.00, 1, '2026-12-22 00:00:00'),
('CHECK_IN', 4, '第4天', 0.00, 50.00, 1, '2026-12-22 00:00:00'),
('CHECK_IN', 5, '第5天', 0.00, 80.00, 1, '2026-12-22 00:00:00'),
('CHECK_IN', 6, '第6天', 0.00, 120.00, 1, '2026-12-22 00:00:00'),
('CHECK_IN', 7, '第7天', 0.00, 288.00, 1, '2026-12-22 00:00:00'),
('FIRST_RECHARGE', 1, '首充200档', 200.00, 28.00, 1, '2026-12-22 00:00:00'),
('FIRST_RECHARGE', 2, '首充1000档', 1000.00, 88.00, 1, '2026-12-22 00:00:00'),
('FIRST_RECHARGE', 3, '首充5000档', 5000.00, 388.00, 1, '2026-12-22 00:00:00'),
('FIRST_RECHARGE', 4, '首充10000档', 10000.00, 888.00, 1, '2026-12-22 00:00:00'),
('NEW_USER', 1, '新人500打码档', 500.00, 18.00, 1, '2026-12-22 00:00:00'),
('NEW_USER', 2, '新人2000打码档', 2000.00, 58.00, 1, '2026-12-22 00:00:00'),
('NEW_USER', 3, '新人10000打码档', 10000.00, 188.00, 1, '2026-12-22 00:00:00');

-- 预置大转盘 8 格
INSERT INTO act_turntable_slot (slot_no, label, reward_amount, weight, status, update_time) VALUES
(1, '谢谢参与', 0.00, 30, 1, '2026-12-22 00:00:00'),
(2, '1元红包', 1.00, 25, 1, '2026-12-22 00:00:00'),
(3, '5元红包', 5.00, 18, 1, '2026-12-22 00:00:00'),
(4, '8元红包', 8.00, 12, 1, '2026-12-22 00:00:00'),
(5, '18元红包', 18.00, 8, 1, '2026-12-22 00:00:00'),
(6, '38元红包', 38.00, 4, 1, '2026-12-22 00:00:00'),
(7, '88元红包', 88.00, 2, 1, '2026-12-22 00:00:00'),
(8, '188元大奖', 188.00, 1, 1, '2026-12-22 00:00:00');

-- 预置代理 1~6 级返佣比例
INSERT INTO member_rebate_config (level_no, level_name, rebate_rate, status, update_time) VALUES
(1, '一级代理', 0.0060, 1, '2026-12-22 00:00:00'),
(2, '二级代理', 0.0030, 1, '2026-12-22 00:00:00'),
(3, '三级代理', 0.0020, 1, '2026-12-22 00:00:00'),
(4, '四级代理', 0.0015, 1, '2026-12-22 00:00:00'),
(5, '五级代理', 0.0010, 1, '2026-12-22 00:00:00'),
(6, '六级代理', 0.0005, 1, '2026-12-22 00:00:00');

-- 菜单与按钮权限
INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(39, 7, '支付通道', '/finance/channels', 'finance/channels/index', 'CreditCard', 'finance:channel:list', 2, 6, 1, '2026-12-22 00:00:00'),
(40, 21, '活动与转盘配置', '/activity/rules', 'activity/rules/index', 'Setting', 'activity:rule:list', 2, 5, 1, '2026-12-22 00:00:00'),
(41, 16, '返佣比例配置', '/growth/rebate-config', 'growth/rebate-config/index', 'TrendCharts', 'growth:rebate:list', 2, 4, 1, '2026-12-22 00:00:00'),
(124, 39, '保存支付通道', '', '', '', 'finance:channel:save', 3, 1, 1, '2026-12-22 00:00:00'),
(125, 40, '保存活动与转盘配置', '', '', '', 'activity:rule:save', 3, 1, 1, '2026-12-22 00:00:00'),
(126, 41, '保存返佣比例', '', '', '', 'growth:rebate:save', 3, 1, 1, '2026-12-22 00:00:00');

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 39), (1, 40), (1, 41),
(1, 124), (1, 125), (1, 126);
