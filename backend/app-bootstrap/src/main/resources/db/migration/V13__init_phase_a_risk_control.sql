-- Phase A：控盘与风控闭环（自动杀率 / 打码量与提现费率 / 多类型提现账户）
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，时间 DATETIME

CREATE TABLE IF NOT EXISTS game_lottery_win_rate_config (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    game_kind VARCHAR(32) NOT NULL COMMENT '彩种编码',
    control_mode VARCHAR(24) NOT NULL DEFAULT 'RANDOM' COMMENT '控盘模式：RANDOM/KILL_PROFIT/TARGET_RATE',
    target_kill_rate DECIMAL(6,4) NOT NULL DEFAULT 0.0500 COMMENT '目标杀率(0~0.5)',
    min_pool_bet DECIMAL(18,2) NOT NULL DEFAULT 100.00 COMMENT '触发控盘最小奖池投注额',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_win_rate_game_kind (game_kind)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='彩票自动杀率控盘配置表';

INSERT INTO game_lottery_win_rate_config (game_kind, control_mode, target_kill_rate, min_pool_bet, status, update_time)
SELECT 'WINGO', 'RANDOM', 0.0500, 100.00, 1, '2026-12-22 00:00:00'
WHERE NOT EXISTS (SELECT 1 FROM game_lottery_win_rate_config WHERE game_kind = 'WINGO');

INSERT INTO game_lottery_win_rate_config (game_kind, control_mode, target_kill_rate, min_pool_bet, status, update_time)
SELECT 'TRX_WINGO', 'RANDOM', 0.0500, 100.00, 1, '2026-12-22 00:00:00'
WHERE NOT EXISTS (SELECT 1 FROM game_lottery_win_rate_config WHERE game_kind = 'TRX_WINGO');

INSERT INTO game_lottery_win_rate_config (game_kind, control_mode, target_kill_rate, min_pool_bet, status, update_time)
SELECT 'FIVE_D', 'RANDOM', 0.0500, 100.00, 1, '2026-12-22 00:00:00'
WHERE NOT EXISTS (SELECT 1 FROM game_lottery_win_rate_config WHERE game_kind = 'FIVE_D');

INSERT INTO game_lottery_win_rate_config (game_kind, control_mode, target_kill_rate, min_pool_bet, status, update_time)
SELECT 'K3', 'RANDOM', 0.0500, 100.00, 1, '2026-12-22 00:00:00'
WHERE NOT EXISTS (SELECT 1 FROM game_lottery_win_rate_config WHERE game_kind = 'K3');

-- 会员收款账户扩展多类型与网络
ALTER TABLE member_bank_card
    ADD COLUMN account_type VARCHAR(20) NOT NULL DEFAULT 'BANK' COMMENT '账户类型：BANK/USDT/EWALLET';

ALTER TABLE member_bank_card
    ADD COLUMN network VARCHAR(32) NOT NULL DEFAULT '' COMMENT '链路网络(如TRC20/ERC20)';

-- 提现订单增加手续费与实际到账金额
ALTER TABLE finance_withdraw_order
    ADD COLUMN fee_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '提现手续费';

ALTER TABLE finance_withdraw_order
    ADD COLUMN actual_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '预计实际到账金额';

-- 幂等补充打码倍数与提现手续费率系统参数
INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark)
SELECT 'recharge_turnover_multiplier', '充值打码倍数', '1', 'finance', '充值审核通过时增加的打码量倍数'
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'recharge_turnover_multiplier');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark)
SELECT 'withdraw_fee_rate', '提现手续费率', '0', 'finance', '提现手续费率，范围[0,0.5)'
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'withdraw_fee_rate');

-- 新增菜单 43（游戏管理下的杀率控盘）及按钮权限 129
INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(43, 12, '杀率控盘', '/game/win-rate', 'game/win-rate/index', 'Aim', 'game:winrate:list', 2, 7, 1, '2026-12-22 00:00:00'),
(129, 43, '保存控盘配置', '', '', '', 'game:winrate:save', 3, 1, 1, '2026-12-22 00:00:00');

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 43),
(1, 129);
