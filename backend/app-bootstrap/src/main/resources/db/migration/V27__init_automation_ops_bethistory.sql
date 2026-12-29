-- Spec 30: 定时调度、后台运营操作、文件上传与 H5 全局投注/收藏

-- 1. 会员游戏收藏表
CREATE TABLE IF NOT EXISTS member_game_favorite (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    game_code VARCHAR(64) NOT NULL COMMENT '游戏编码',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_member_game_favorite (user_id, game_code),
    KEY idx_favorite_user_time (user_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员游戏收藏表';

-- 2. 会员最近游玩表
CREATE TABLE IF NOT EXISTS member_game_recent (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    game_code VARCHAR(64) NOT NULL COMMENT '游戏编码',
    played_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '最近游玩时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_member_game_recent (user_id, game_code),
    KEY idx_recent_user_time (user_id, played_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员最近游玩表';

-- 3. 后台菜单与按钮权限（并授权超级管理员 role_id = 1）
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(70, 26, '游戏盈亏报表', '/report/game', 'report/GameReportView', 'PieChart', 'report:game:list', 2, 4, 1, '2026-12-25 00:00:00'),
(145, 6, '会员状态与改密', '', '', '', 'member:user:edit', 3, 4, 1, '2026-12-25 00:00:00'),
(146, 18, '编辑VIP配置', '', '', '', 'growth:vip:save', 3, 1, 1, '2026-12-25 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 70),
(1, 145),
(1, 146);
