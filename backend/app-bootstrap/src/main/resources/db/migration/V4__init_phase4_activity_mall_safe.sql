-- Phase 4：保险箱、统一活动引擎与积分商城/夺宝初始化脚本
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，金额 DECIMAL(19,4)，时间 DATETIME

-- 1. 保险箱账户表（module-finance）
CREATE TABLE IF NOT EXISTS finance_safe_account (
    user_id BIGINT NOT NULL COMMENT '会员ID(主键)',
    balance DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '保险箱余额',
    total_interest DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '累计获得利息',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员保险箱账户表';

-- 2. 保险箱流水表（module-finance）
CREATE TABLE IF NOT EXISTS finance_safe_record (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    biz_no VARCHAR(64) NOT NULL COMMENT '业务单号(结息防重用 SAFE_INTEREST_{userId}_{yyyyMMdd})',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    record_type VARCHAR(32) NOT NULL COMMENT '类型：TRANSFER_IN/TRANSFER_OUT/INTEREST',
    amount DECIMAL(19,4) NOT NULL COMMENT '变动金额(正数)',
    balance_after DECIMAL(19,4) NOT NULL COMMENT '变动后保险箱余额',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_safe_biz_no (biz_no),
    KEY idx_safe_record_user (user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员保险箱流水表';

-- 3. 统一活动领奖记录表（签到/首充/大转盘）
CREATE TABLE IF NOT EXISTS act_reward_claim (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    act_type VARCHAR(32) NOT NULL COMMENT '活动类型：CHECK_IN/FIRST_RECHARGE/TURNTABLE',
    period_key VARCHAR(32) NOT NULL COMMENT '防重周期键：yyyy-MM-dd 或 ALL',
    gear_no INT NOT NULL DEFAULT 0 COMMENT '档位/连续天数/转盘格号',
    reward_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '奖励现金金额',
    reward_desc VARCHAR(128) NOT NULL DEFAULT '' COMMENT '奖励描述',
    order_no VARCHAR(64) NOT NULL COMMENT '业务单号',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_act_period (user_id, act_type, period_key),
    KEY idx_act_claim_type (act_type, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='统一活动领奖记录表';

-- 4. 新会员礼包申请与领取记录表
CREATE TABLE IF NOT EXISTS act_new_user_gift (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    gear_no INT NOT NULL COMMENT '档位：1/2/3',
    required_bet DECIMAL(19,4) NOT NULL COMMENT '门槛有效投注',
    reward_amount DECIMAL(19,4) NOT NULL COMMENT '礼金金额',
    status TINYINT NOT NULL DEFAULT 2 COMMENT '状态：2审核中 3待领取 4已拒绝 5已领取',
    audit_by VARCHAR(64) NULL COMMENT '审核人',
    audit_time DATETIME NULL COMMENT '审核时间(UTC)',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_user_gear (user_id, gear_no),
    KEY idx_new_user_status (status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='新会员礼包记录表';

-- 5. 锦标赛活动表
CREATE TABLE IF NOT EXISTS act_championship (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    title VARCHAR(128) NOT NULL COMMENT '锦标赛名称',
    start_time DATETIME NOT NULL COMMENT '开始时间(UTC)',
    end_time DATETIME NOT NULL COMMENT '结束时间(UTC)',
    prize_pool DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '总奖池',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1进行中 2已结束',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='锦标赛活动表';

-- 6. 锦标赛报名与流水表
CREATE TABLE IF NOT EXISTS act_championship_entry (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    championship_id BIGINT NOT NULL COMMENT '锦标赛ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    bet_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '累计有效投注',
    create_time DATETIME NOT NULL COMMENT '报名时间(UTC)',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_champ_user (championship_id, user_id),
    KEY idx_champ_rank (championship_id, bet_amount)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='锦标赛报名与排名表';

-- 7. 活动域事件消费幂等防重表
CREATE TABLE IF NOT EXISTS act_event_consume_log (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    consumer VARCHAR(64) NOT NULL COMMENT '消费者标识',
    event_key VARCHAR(128) NOT NULL COMMENT '事件唯一键',
    create_time DATETIME NOT NULL COMMENT '消费时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_act_consumer_event (consumer, event_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='活动域事件消费幂等日志表';

-- 8. 积分账户表
CREATE TABLE IF NOT EXISTS mall_score_account (
    user_id BIGINT NOT NULL COMMENT '会员ID(主键)',
    score BIGINT NOT NULL DEFAULT 0 COMMENT '当前可用积分',
    total_earned BIGINT NOT NULL DEFAULT 0 COMMENT '累计获得积分',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员积分账户表';

-- 9. 积分流水表
CREATE TABLE IF NOT EXISTS mall_score_ledger (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    biz_type VARCHAR(32) NOT NULL COMMENT '类型：BET_EARN/EXCHANGE/RAFFLE/ADMIN_ADJUST',
    biz_no VARCHAR(64) NOT NULL COMMENT '业务单号',
    delta BIGINT NOT NULL COMMENT '变动积分(可正可负)',
    score_after BIGINT NOT NULL COMMENT '变动后积分',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_score_ledger_user (user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员积分流水表';

-- 10. 积分商城商品与夺宝活动表
CREATE TABLE IF NOT EXISTS mall_product (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    title VARCHAR(128) NOT NULL COMMENT '商品/夺宝名称',
    kind TINYINT NOT NULL COMMENT '类型：1实物兑换 2夺宝活动',
    cover_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT '封面图',
    score_cost BIGINT NOT NULL COMMENT '单次所需积分',
    stock INT NOT NULL DEFAULT 0 COMMENT '实物库存',
    task_num INT NOT NULL DEFAULT 0 COMMENT '夺宝总份数',
    sold_num INT NOT NULL DEFAULT 0 COMMENT '夺宝已售份数',
    prize_cash DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '夺宝现金奖金',
    preset_code VARCHAR(32) NULL COMMENT '夺宝预设开奖号',
    win_code VARCHAR(32) NULL COMMENT '实际开奖号',
    winner_user_id BIGINT NULL COMMENT '中奖会员ID',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0进行中/上架 1已开奖/下架',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='积分商城商品与夺宝活动表';

-- 11. 积分商城订单与夺宝记录表
CREATE TABLE IF NOT EXISTS mall_order (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '订单号',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    product_id BIGINT NOT NULL COMMENT '商品ID',
    product_title VARCHAR(128) NOT NULL COMMENT '商品标题快照',
    kind TINYINT NOT NULL COMMENT '类型：1实物兑换 2夺宝活动',
    score_spent BIGINT NOT NULL COMMENT '消耗积分',
    quantity INT NOT NULL DEFAULT 1 COMMENT '数量/份数',
    ticket_codes VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '夺宝票号(逗号分隔)',
    receiver_info VARCHAR(512) NOT NULL DEFAULT '' COMMENT '收货信息',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '兑换：0待发货 1已发货；夺宝：0待开奖 1已中奖 2未中奖',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_mall_order_no (order_no),
    KEY idx_mall_order_user (user_id, id),
    KEY idx_mall_order_product (product_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='积分商城订单与夺宝记录表';

-- 种子数据：预置 2 个商城商品（1 实物兑换 + 1 夺宝活动）
INSERT INTO mall_product (title, kind, cover_url, score_cost, stock, task_num, sold_num, prize_cash, preset_code, status, create_time, update_time) VALUES
('定制机械键盘', 1, '/assets/mall/keyboard.png', 10, 50, 0, 0, 0.0000, NULL, 0, '2026-12-21 00:00:00', '2026-12-21 00:00:00'),
('50元现金夺宝', 2, '/assets/mall/cash50.png', 10, 0, 5, 0, 50.0000, NULL, 0, '2026-12-21 00:00:00', '2026-12-21 00:00:00');

-- 种子数据：预置 1 个进行中锦标赛
INSERT INTO act_championship (title, start_time, end_time, prize_pool, status, create_time) VALUES
('新年冲榜锦标赛', '2026-01-01 00:00:00', '2027-12-31 23:59:59', 10000.0000, 1, '2026-12-21 00:00:00');

-- 后台菜单种子：保险箱记录（挂在财务管理 id=7 下）与 活动与商城（顶级菜单 id=21）
INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(20, 7, '保险箱记录', '/finance/safe', 'finance/safe/index', 'Lock', 'finance:safe:list', 2, 5, 1, '2026-12-21 00:00:00'),
(21, 0, '活动与商城', '/activity', 'Layout', 'Present', '', 1, 7, 1, '2026-12-21 00:00:00'),
(22, 21, '签到记录', '/activity/check-in', 'activity/check-in/index', 'Calendar', 'activity:checkin:list', 2, 1, 1, '2026-12-21 00:00:00'),
(23, 21, '新会员礼包', '/activity/new-user', 'activity/new-user/index', 'Gift', 'activity:newuser:list', 2, 2, 1, '2026-12-21 00:00:00'),
(24, 21, '锦标赛管理', '/activity/championship', 'activity/championship/index', 'Trophy', 'activity:championship:list', 2, 3, 1, '2026-12-21 00:00:00'),
(25, 21, '积分商城管理', '/mall/manage', 'mall/manage/index', 'ShoppingBag', 'mall:manage:list', 2, 4, 1, '2026-12-21 00:00:00');

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 20), (1, 21), (1, 22), (1, 23), (1, 24), (1, 25);
