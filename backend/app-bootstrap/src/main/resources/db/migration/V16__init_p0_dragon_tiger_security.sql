-- P0 补齐：龙虎斗（DRAGON_TIGER）与 C 端账号安全（Google 2FA）
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，时间 DATETIME

-- 1. 会员表新增安全与资料字段
ALTER TABLE member_user ADD COLUMN avatar VARCHAR(255) NOT NULL DEFAULT 'avatar-1' COMMENT '头像标识';
ALTER TABLE member_user ADD COLUMN email VARCHAR(120) NULL COMMENT '绑定邮箱';
ALTER TABLE member_user ADD COLUMN phone VARCHAR(32) NULL COMMENT '绑定手机号';
ALTER TABLE member_user ADD COLUMN totp_secret VARCHAR(64) NULL COMMENT 'Google 2FA TOTP密钥';
ALTER TABLE member_user ADD COLUMN totp_enabled TINYINT NOT NULL DEFAULT 0 COMMENT '是否启用2FA：1启用 0未启用';

-- 2. 龙虎斗（DRAGON_TIGER）房间配置（幂等）
INSERT IGNORE INTO game_lottery_room_config (game_kind, room_code, room_name, interval_seconds, close_before_seconds, status, sort_order, update_time) VALUES
('DRAGON_TIGER', '501', '龙虎斗 1m', 60, 5, 1, 18, '2026-12-23 00:00:00'),
('DRAGON_TIGER', '502', '龙虎斗 3m', 180, 5, 1, 19, '2026-12-23 00:00:00'),
('DRAGON_TIGER', '503', '龙虎斗 5m', 300, 5, 1, 20, '2026-12-23 00:00:00'),
('DRAGON_TIGER', '504', '龙虎斗 10m', 600, 5, 1, 21, '2026-12-23 00:00:00');

-- 3. 龙虎斗（DRAGON_TIGER）玩法赔率配置（幂等）
INSERT IGNORE INTO game_lottery_play_config (game_kind, play_code, play_name, bet_option, odds, min_bet, max_bet, status, sort_order, update_time) VALUES
('DRAGON_TIGER', 'SIDE', '龙虎斗-龙', 'DRAGON', 1.9500, 1.00, 100000.00, 1, 51, '2026-12-23 00:00:00'),
('DRAGON_TIGER', 'SIDE', '龙虎斗-虎', 'TIGER', 1.9500, 1.00, 100000.00, 1, 52, '2026-12-23 00:00:00'),
('DRAGON_TIGER', 'SIDE', '龙虎斗-和', 'TIE', 8.0000, 1.00, 100000.00, 1, 53, '2026-12-23 00:00:00');

-- 4. 龙虎斗默认控盘配置（幂等）
INSERT IGNORE INTO game_lottery_win_rate_config (game_kind, control_mode, target_kill_rate, min_pool_bet, status, update_time) VALUES
('DRAGON_TIGER', 'RANDOM', 0.0500, 100.00, 1, '2026-12-23 00:00:00');

-- 5. 管理后台「重置2FA」按钮权限（挂在 parent_id=6 会员列表下）
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(134, 6, '重置2FA', '', '', '', 'member:user:reset-totp', 3, 2, 1, '2026-12-23 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 134);
