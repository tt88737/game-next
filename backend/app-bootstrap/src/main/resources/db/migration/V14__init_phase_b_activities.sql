-- Phase B：高留存裂变活动闭环（口令红包 / 邀请裂变转盘 / 任务中心 / 亏损救济金）
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，金额 DECIMAL(19,4)，时间 DATETIME

-- 1. 口令红包/兑换码配置表
CREATE TABLE IF NOT EXISTS act_gift_code (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    batch_no VARCHAR(64) NOT NULL COMMENT '批次号',
    code VARCHAR(64) NOT NULL COMMENT '口令兑换码(唯一)',
    title VARCHAR(128) NOT NULL COMMENT '活动标题',
    reward_amount DECIMAL(19,4) NOT NULL COMMENT '单个红包金额',
    total_count INT NOT NULL COMMENT '总份数',
    remaining_count INT NOT NULL COMMENT '剩余份数',
    expire_time DATETIME NOT NULL COMMENT '过期时间(UTC)',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_gift_code (code),
    KEY idx_gift_batch (batch_no),
    KEY idx_gift_status (status, expire_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='口令红包配置表';

INSERT INTO act_gift_code (batch_no, code, title, reward_amount, total_count, remaining_count, expire_time, status, create_time)
SELECT 'BATCH_INIT', 'GAMENEXT88', '平台见面礼口令红包', 18.0000, 100, 100, '2099-12-31 23:59:59', 1, '2026-12-22 00:00:00'
WHERE NOT EXISTS (SELECT 1 FROM act_gift_code WHERE code = 'GAMENEXT88');

-- 2. 口令红包核销记录表
CREATE TABLE IF NOT EXISTS act_gift_claim (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    code_id BIGINT NOT NULL COMMENT '口令ID',
    code VARCHAR(64) NOT NULL COMMENT '口令兑换码',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    reward_amount DECIMAL(19,4) NOT NULL COMMENT '领取金额',
    order_no VARCHAR(64) NOT NULL COMMENT '业务单号',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '领取时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_gift_user (code_id, user_id),
    KEY idx_gift_claim_user (user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='口令红包核销记录表';

-- 3. 拼多多式邀请裂变大转盘进度表
CREATE TABLE IF NOT EXISTS act_pdd_wheel_progress (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    round_no INT NOT NULL DEFAULT 1 COMMENT '轮次号(从1开始)',
    target_amount DECIMAL(19,4) NOT NULL DEFAULT 100.0000 COMMENT '目标金额',
    current_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '当前已攒金额',
    spins_left INT NOT NULL DEFAULT 1 COMMENT '剩余可抽奖次数',
    last_sub_count INT NOT NULL DEFAULT 0 COMMENT '已结算下级人数快照',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0进行中 1可领 2已领',
    recent_prize DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '最近一次抽奖金额',
    order_no VARCHAR(64) NULL COMMENT '领奖业务单号',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_round (user_id, round_no),
    KEY idx_pdd_user_status (user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='邀请裂变大转盘进度表';

-- 4. 每日/每周任务配置表
CREATE TABLE IF NOT EXISTS act_task_config (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    task_code VARCHAR(64) NOT NULL COMMENT '任务编码(唯一)',
    task_type VARCHAR(16) NOT NULL COMMENT '任务类型：DAILY/WEEKLY',
    title VARCHAR(128) NOT NULL COMMENT '任务标题',
    target_bet DECIMAL(19,4) NOT NULL COMMENT '目标有效投注额',
    reward_amount DECIMAL(19,4) NOT NULL COMMENT '奖励金额',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序号',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_task_code (task_code),
    KEY idx_task_type_status (task_type, status, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='每日每周任务配置表';

INSERT INTO act_task_config (task_code, task_type, title, target_bet, reward_amount, sort_order, status, create_time, update_time)
SELECT 'DAILY_BET_500', 'DAILY', '每日有效打码满 500 赠 8 元', 500.0000, 8.0000, 1, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'
WHERE NOT EXISTS (SELECT 1 FROM act_task_config WHERE task_code = 'DAILY_BET_500');

INSERT INTO act_task_config (task_code, task_type, title, target_bet, reward_amount, sort_order, status, create_time, update_time)
SELECT 'DAILY_BET_2000', 'DAILY', '每日有效打码满 2000 赠 28 元', 2000.0000, 28.0000, 2, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'
WHERE NOT EXISTS (SELECT 1 FROM act_task_config WHERE task_code = 'DAILY_BET_2000');

INSERT INTO act_task_config (task_code, task_type, title, target_bet, reward_amount, sort_order, status, create_time, update_time)
SELECT 'WEEKLY_BET_10000', 'WEEKLY', '每周有效打码满 10000 赠 88 元', 10000.0000, 88.0000, 3, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'
WHERE NOT EXISTS (SELECT 1 FROM act_task_config WHERE task_code = 'WEEKLY_BET_10000');

-- 5. 任务领奖记录表
CREATE TABLE IF NOT EXISTS act_task_claim (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    task_id BIGINT NOT NULL COMMENT '任务ID',
    task_code VARCHAR(64) NOT NULL COMMENT '任务编码',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    period_key VARCHAR(32) NOT NULL COMMENT '周期键：yyyy-MM-dd 或 yyyy-Www',
    reward_amount DECIMAL(19,4) NOT NULL COMMENT '领取金额',
    order_no VARCHAR(64) NOT NULL COMMENT '业务单号',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '领取时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_task_user_period (task_id, user_id, period_key),
    KEY idx_task_claim_user (user_id, period_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='任务领奖记录表';

-- 6. 亏损救济金档位配置表
CREATE TABLE IF NOT EXISTS act_relief_config (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    min_loss_amount DECIMAL(19,4) NOT NULL COMMENT '昨日最低净亏损门槛',
    reward_amount DECIMAL(19,4) NOT NULL COMMENT '救济金金额',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序号',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_relief_status_sort (status, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='亏损救济金档位配置表';

INSERT INTO act_relief_config (min_loss_amount, reward_amount, sort_order, status, create_time, update_time)
SELECT 500.0000, 18.0000, 1, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'
WHERE NOT EXISTS (SELECT 1 FROM act_relief_config WHERE min_loss_amount = 500.0000);

INSERT INTO act_relief_config (min_loss_amount, reward_amount, sort_order, status, create_time, update_time)
SELECT 2000.0000, 68.0000, 2, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'
WHERE NOT EXISTS (SELECT 1 FROM act_relief_config WHERE min_loss_amount = 2000.0000);

INSERT INTO act_relief_config (min_loss_amount, reward_amount, sort_order, status, create_time, update_time)
SELECT 10000.0000, 288.0000, 3, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'
WHERE NOT EXISTS (SELECT 1 FROM act_relief_config WHERE min_loss_amount = 10000.0000);

-- 7. 新增后台菜单与按钮权限（挂载于活动运营 parent_id=21）
INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(44, 21, '口令红包', '/activity/gift-codes', 'activity/gift-codes/index', 'Ticket', 'activity:gift:list', 2, 6, 1, '2026-12-22 00:00:00'),
(45, 21, '任务与救济金', '/activity/tasks', 'activity/tasks/index', 'List', 'activity:task:list', 2, 7, 1, '2026-12-22 00:00:00'),
(130, 44, '口令红包管理', '', '', '', 'activity:gift:save', 3, 1, 1, '2026-12-22 00:00:00'),
(131, 45, '任务与救济金配置', '', '', '', 'activity:task:save', 3, 1, 1, '2026-12-22 00:00:00');

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 44),
(1, 45),
(1, 130),
(1, 131);
