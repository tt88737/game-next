-- Phase 3：代理裂变返佣、VIP 成长礼金与会员洗码池初始化脚本
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，金额 DECIMAL(19,4)，时间 DATETIME

-- 1. 会员表增量字段
ALTER TABLE member_user ADD COLUMN invite_code VARCHAR(16) NULL COMMENT '我的邀请码';
ALTER TABLE member_user ADD COLUMN parent_id BIGINT NOT NULL DEFAULT 0 COMMENT '直属上级ID';
ALTER TABLE member_user ADD COLUMN vip_level INT NOT NULL DEFAULT 0 COMMENT '当前VIP等级';
ALTER TABLE member_user ADD COLUMN vip_exp BIGINT NOT NULL DEFAULT 0 COMMENT '当前VIP经验';

UPDATE member_user
SET invite_code = CONCAT('U', LPAD(CAST(id AS CHAR), 7, '0'))
WHERE invite_code IS NULL OR invite_code = '';

ALTER TABLE member_user MODIFY COLUMN invite_code VARCHAR(16) NOT NULL COMMENT '我的邀请码';
CREATE UNIQUE INDEX uk_member_invite_code ON member_user (invite_code);

-- 2. 代理 1~6 级闭包关系表
CREATE TABLE IF NOT EXISTS member_agent_relation (
    user_id BIGINT NOT NULL COMMENT '下级会员ID',
    ancestor_id BIGINT NOT NULL COMMENT '上级代理ID',
    distance TINYINT NOT NULL COMMENT '层级距离：1~6',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (user_id, ancestor_id),
    KEY idx_agent_ancestor_dist (ancestor_id, distance)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员代理1~6级闭包关系表';

-- 3. 代理返佣钱包表
CREATE TABLE IF NOT EXISTS member_rebate_wallet (
    user_id BIGINT NOT NULL COMMENT '会员ID(主键)',
    pending_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '待领取返佣金额',
    total_claimed_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '累计已领取返佣金额',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员代理返佣钱包表';

-- 4. 代理返佣明细表
CREATE TABLE IF NOT EXISTS member_rebate_record (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '来源注单号',
    beneficiary_id BIGINT NOT NULL COMMENT '获佣上级ID',
    from_user_id BIGINT NOT NULL COMMENT '贡献下级ID',
    distance TINYINT NOT NULL COMMENT '代理层级：1~6',
    game_kind VARCHAR(32) NOT NULL COMMENT '游戏类型/编码',
    bet_amount DECIMAL(19,4) NOT NULL COMMENT '有效投注额',
    rebate_rate DECIMAL(10,6) NOT NULL COMMENT '返佣比例',
    rebate_amount DECIMAL(19,4) NOT NULL COMMENT '返佣金额',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_rebate_beneficiary (beneficiary_id, id),
    KEY idx_rebate_order (order_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='代理返佣明细表';

-- 5. VIP 等级配置表（预置 VIP0~10）
CREATE TABLE IF NOT EXISTS member_vip_config (
    level_id INT NOT NULL COMMENT 'VIP等级(0~10)',
    level_name VARCHAR(32) NOT NULL COMMENT '等级名称',
    required_exp BIGINT NOT NULL COMMENT '升级所需累计经验',
    upgrade_bonus DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '晋级礼金',
    weekly_bonus DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '周俸禄',
    monthly_bonus DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '月俸禄',
    wash_rate DECIMAL(10,6) NOT NULL DEFAULT 0.001000 COMMENT '洗码比例(0.10%~1.00%)',
    PRIMARY KEY (level_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='VIP等级成长配置表';

INSERT INTO member_vip_config (level_id, level_name, required_exp, upgrade_bonus, weekly_bonus, monthly_bonus, wash_rate) VALUES
(0, 'VIP0', 0, 0.0000, 0.0000, 0.0000, 0.001000),
(1, 'VIP1', 1000, 18.0000, 8.0000, 18.0000, 0.002000),
(2, 'VIP2', 5000, 38.0000, 18.0000, 38.0000, 0.003000),
(3, 'VIP3', 15000, 88.0000, 38.0000, 88.0000, 0.004000),
(4, 'VIP4', 50000, 188.0000, 68.0000, 168.0000, 0.005000),
(5, 'VIP5', 120000, 388.0000, 128.0000, 388.0000, 0.006000),
(6, 'VIP6', 300000, 888.0000, 288.0000, 688.0000, 0.007000),
(7, 'VIP7', 600000, 1888.0000, 588.0000, 1288.0000, 0.007500),
(8, 'VIP8', 1200000, 3888.0000, 888.0000, 2888.0000, 0.008000),
(9, 'VIP9', 2500000, 8888.0000, 1888.0000, 5888.0000, 0.009000),
(10, 'VIP10', 5000000, 18888.0000, 3888.0000, 12888.0000, 0.010000);

-- 6. VIP 礼金领取记录表
CREATE TABLE IF NOT EXISTS member_vip_reward_record (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '领奖业务单号',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    reward_type VARCHAR(16) NOT NULL COMMENT '礼金类型：UPGRADE/WEEKLY/MONTHLY',
    level_id INT NOT NULL COMMENT '对应VIP等级',
    period_key VARCHAR(32) NOT NULL COMMENT '防重周期键(UPGRADE固定ALL/WEEKLY如2026-W52/MONTHLY如2026-12)',
    amount DECIMAL(19,4) NOT NULL COMMENT '礼金金额',
    create_time DATETIME NOT NULL COMMENT '领取时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_vip_reward (user_id, reward_type, level_id, period_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='VIP礼金领取记录表';

-- 7. VIP 经验与晋级日志表
CREATE TABLE IF NOT EXISTS member_vip_log (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    source_type VARCHAR(32) NOT NULL COMMENT '来源类型：BET/RECHARGE',
    source_order_no VARCHAR(64) NOT NULL COMMENT '来源订单号',
    exp_delta BIGINT NOT NULL COMMENT '本次增加经验',
    exp_after BIGINT NOT NULL COMMENT '变更后总经验',
    level_before INT NOT NULL COMMENT '变更前VIP等级',
    level_after INT NOT NULL COMMENT '变更后VIP等级',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_vip_log_user (user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='VIP经验与升级日志表';

-- 8. 会员洗码池表
CREATE TABLE IF NOT EXISTS member_wash_pool (
    user_id BIGINT NOT NULL COMMENT '会员ID(主键)',
    pending_bet_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '待洗码有效投注额',
    total_washed_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '累计已领取洗码返水',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员洗码池表';

-- 9. 会员洗码领取记录表
CREATE TABLE IF NOT EXISTS member_wash_record (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '洗码单号',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    bet_amount DECIMAL(19,4) NOT NULL COMMENT '本次清算有效投注额',
    wash_rate DECIMAL(10,6) NOT NULL COMMENT '洗码比例',
    wash_amount DECIMAL(19,4) NOT NULL COMMENT '洗码返水金额',
    vip_level INT NOT NULL COMMENT '领取时VIP等级',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_wash_order_no (order_no),
    KEY idx_wash_user (user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员洗码领取记录表';

-- 10. 领域事件消费幂等防重表
CREATE TABLE IF NOT EXISTS member_event_consume_log (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    consumer VARCHAR(64) NOT NULL COMMENT '消费者标识',
    event_key VARCHAR(128) NOT NULL COMMENT '事件唯一键',
    create_time DATETIME NOT NULL COMMENT '消费时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_consumer_event (consumer, event_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员域事件消费幂等日志表';

-- 11. 后台菜单种子：成长与营销
INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(16, 0, '成长与营销', '/growth', 'Layout', 'TrendCharts', '', 1, 6, 1, '2026-12-21 00:00:00'),
(17, 16, '代理返佣记录', '/growth/rebate', 'growth/rebate/index', 'Share', 'growth:rebate:list', 2, 1, 1, '2026-12-21 00:00:00'),
(18, 16, 'VIP成长配置', '/growth/vip', 'growth/vip/index', 'Medal', 'growth:vip:list', 2, 2, 1, '2026-12-21 00:00:00'),
(19, 16, '洗码记录', '/growth/wash', 'growth/wash/index', 'Coin', 'growth:wash:list', 2, 3, 1, '2026-12-21 00:00:00');

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 16), (1, 17), (1, 18), (1, 19);
