-- Spec 32: 旧版后台高价值运营刚需补齐（三方注单明细/余额回收、波场区块溯源、批量发优惠、UTR补单、超级大奖后台）

-- 1. 三方场馆滞留余额表（Transfer 模式归集）
CREATE TABLE IF NOT EXISTS game_third_wallet_balance (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    provider_code VARCHAR(32) NOT NULL COMMENT '厂商编码',
    balance DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '滞留三方场馆余额',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_third_wallet_user_provider (user_id, provider_code),
    KEY idx_third_wallet_balance (balance)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='三方场馆滞留余额表';

-- 2. 三方余额回收日志表
CREATE TABLE IF NOT EXISTS game_third_recovery_log (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    recovery_no VARCHAR(64) NOT NULL COMMENT '回收单号',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    provider_code VARCHAR(32) NOT NULL COMMENT '厂商编码',
    amount DECIMAL(19,4) NOT NULL COMMENT '回收金额',
    status VARCHAR(20) NOT NULL DEFAULT 'SUCCESS' COMMENT '状态：SUCCESS/FAILED',
    operator_name VARCHAR(64) NOT NULL DEFAULT 'system' COMMENT '操作人',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_recovery_no (recovery_no),
    KEY idx_recovery_user (user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='三方余额回收日志表';

-- 3. 批量优惠发放与赠送独立台账表
CREATE TABLE IF NOT EXISTS finance_discount_gift_record (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    batch_no VARCHAR(64) NOT NULL COMMENT '发放批次号',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    username VARCHAR(64) NOT NULL COMMENT '会员账号',
    discount_type VARCHAR(32) NOT NULL DEFAULT 'MANUAL_BONUS' COMMENT '优惠类型：MANUAL_BONUS/VIP_GIFT/COMPENSATION/ACTIVITY',
    amount DECIMAL(19,4) NOT NULL COMMENT '发放金额',
    turnover_multiplier DECIMAL(10,2) NOT NULL DEFAULT 1.00 COMMENT '打码倍数',
    required_turnover DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '新增打码量要求',
    operator_name VARCHAR(64) NOT NULL DEFAULT 'admin' COMMENT '操作人',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注说明',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_discount_batch (batch_no),
    KEY idx_discount_user (user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='批量优惠发放与赠送台账表';

-- 4. 客服 UTR 掉单补单记录表
CREATE TABLE IF NOT EXISTS ops_replenishment_record (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    replenish_no VARCHAR(64) NOT NULL COMMENT '补单单号',
    recharge_order_no VARCHAR(64) NOT NULL DEFAULT '' COMMENT '关联充值单号(可选)',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    username VARCHAR(64) NOT NULL DEFAULT '' COMMENT '会员账号',
    utr_no VARCHAR(128) NOT NULL COMMENT 'UTR/三方支付流水号',
    channel_code VARCHAR(64) NOT NULL DEFAULT '' COMMENT '支付通道编码',
    amount DECIMAL(19,4) NOT NULL COMMENT '补单金额',
    proof_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT '凭证截图URL',
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING/APPROVED/REJECTED',
    submit_by VARCHAR(64) NOT NULL DEFAULT 'admin' COMMENT '提交客服',
    audit_by VARCHAR(64) NULL COMMENT '审核人',
    audit_remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '审核备注',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    audit_time DATETIME NULL COMMENT '审核时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_replenish_no (replenish_no),
    KEY idx_replenish_utr (utr_no),
    KEY idx_replenish_status (status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='客服UTR掉单补单记录表';

-- 5. 工单分类与 SLA 配置表
CREATE TABLE IF NOT EXISTS ops_work_order_config (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    category_code VARCHAR(32) NOT NULL COMMENT '分类编码',
    category_name VARCHAR(64) NOT NULL COMMENT '分类名称',
    sla_minutes INT NOT NULL DEFAULT 30 COMMENT 'SLA响应时限(分钟)',
    auto_reply VARCHAR(512) NOT NULL DEFAULT '' COMMENT '自动回复话术',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_wo_cfg_code (category_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='工单分类与SLA配置表';

INSERT INTO ops_work_order_config (id, category_code, category_name, sla_minutes, auto_reply, sort_order, status) VALUES
(1, 'RECHARGE_UTR', '充值掉单/UTR核实', 15, '您好，客服已收到您的充值UTR核实工单，将在15分钟内为您核对入账。', 1, 1),
(2, 'WITHDRAW_AUDIT', '提现到账咨询', 30, '您好，您的提现工单已受理，财务正在核对银行/链上打款回执。', 2, 1),
(3, 'GAME_SETTLE', '游戏派奖与异常', 30, '您好，我们已将您的局号提交至游戏技术核查，请耐心等待。', 3, 1)
ON DUPLICATE KEY UPDATE
    category_name = VALUES(category_name),
    sla_minutes = VALUES(sla_minutes),
    auto_reply = VALUES(auto_reply),
    sort_order = VALUES(sort_order),
    status = VALUES(status);

-- 6. 超级大奖（SuperJackpot）触发规则配置表
CREATE TABLE IF NOT EXISTS act_super_jackpot_rule (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    rule_name VARCHAR(64) NOT NULL COMMENT '规则名称',
    game_code VARCHAR(64) NOT NULL DEFAULT 'ALL' COMMENT '适用游戏编码(ALL表示全部)',
    min_bet_amount DECIMAL(19,4) NOT NULL DEFAULT 10.0000 COMMENT '最低有效投注额',
    min_multiplier DECIMAL(10,2) NOT NULL DEFAULT 20.00 COMMENT '最低中奖倍数',
    bonus_amount DECIMAL(19,4) NOT NULL DEFAULT 50.0000 COMMENT '奖励大奖金额',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_jackpot_rule_status (status, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='超级大奖触发规则配置表';

INSERT INTO act_super_jackpot_rule (id, rule_name, game_code, min_bet_amount, min_multiplier, bonus_amount, sort_order, status) VALUES
(1, '高倍入门大奖 (20x+)', 'ALL', 10.0000, 20.00, 50.0000, 1, 1),
(2, '超级暴击大奖 (50x+)', 'ALL', 20.0000, 50.00, 188.0000, 2, 1),
(3, '百倍传奇大奖 (100x+)', 'ALL', 50.0000, 100.00, 888.0000, 3, 1)
ON DUPLICATE KEY UPDATE
    rule_name = VALUES(rule_name),
    min_bet_amount = VALUES(min_bet_amount),
    min_multiplier = VALUES(min_multiplier),
    bonus_amount = VALUES(bonus_amount),
    sort_order = VALUES(sort_order),
    status = VALUES(status);

-- 7. 预置一条可验证的三方滞留余额演示数据（若会员1存在）
INSERT IGNORE INTO game_third_wallet_balance (user_id, provider_code, balance) VALUES
(1, 'PG_SOFT', 120.0000),
(1, 'JILI', 65.5000);

-- 8. 新增后台菜单与按钮权限（授权超级管理员 role_id = 1）
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(72, 12, '三方注单明细', '/game/third-bets', 'game/ThirdBetsView', 'Tickets', 'game:thirdbet:list', 2, 9, 1, '2026-12-27 00:00:00'),
(73, 12, '三方余额回收', '/game/balance-recovery', 'game/BalanceRecoveryView', 'RefreshRight', 'game:recovery:list', 2, 10, 1, '2026-12-27 00:00:00'),
(74, 12, '波场区块溯源', '/game/trx-blocks', 'game/TrxBlocksView', 'Connection', 'game:trxblock:list', 2, 11, 1, '2026-12-27 00:00:00'),
(75, 7, '批量优惠赠送', '/finance/manual-discounts', 'finance/ManualDiscountsView', 'Present', 'finance:discount:list', 2, 7, 1, '2026-12-27 00:00:00'),
(76, 29, 'UTR补单与工单配置', '/ops/replenishment', 'ops/ReplenishmentView', 'DocumentChecked', 'ops:replenish:list', 2, 9, 1, '2026-12-27 00:00:00'),
(77, 21, '超级大奖管理', '/activity/super-jackpot', 'activity/SuperJackpotView', 'Trophy', 'activity:jackpot:list', 2, 8, 1, '2026-12-27 00:00:00'),
(148, 73, '执行三方余额回收', '', '', '', 'game:recovery:exec', 3, 1, 1, '2026-12-27 00:00:00'),
(149, 75, '批量发放优惠', '', '', '', 'finance:discount:grant', 3, 1, 1, '2026-12-27 00:00:00'),
(150, 76, '提交UTR补单', '', '', '', 'ops:replenish:create', 3, 1, 1, '2026-12-27 00:00:00'),
(151, 76, '审核UTR补单', '', '', '', 'ops:replenish:audit', 3, 2, 1, '2026-12-27 00:00:00'),
(152, 76, '配置工单SLA', '', '', '', 'ops:workordercfg:save', 3, 3, 1, '2026-12-27 00:00:00'),
(153, 77, '配置超级大奖规则', '', '', '', 'activity:jackpot:save', 3, 1, 1, '2026-12-27 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 72), (1, 73), (1, 74), (1, 75), (1, 76), (1, 77),
(1, 148), (1, 149), (1, 150), (1, 151), (1, 152), (1, 153);
