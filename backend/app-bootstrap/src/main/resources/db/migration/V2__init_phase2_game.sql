-- Phase 2 统一自研彩票引擎与三方模拟游戏大厅初始化脚本
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，金额 DECIMAL(19,4)，时间 DATETIME

CREATE TABLE IF NOT EXISTS game_lottery_issue (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    game_kind VARCHAR(32) NOT NULL COMMENT '彩种类型：WINGO/TRX_WINGO/FIVE_D/K3',
    room_code VARCHAR(32) NOT NULL COMMENT '房间编码：100-104/401-404/301-304/201-204',
    issue_no VARCHAR(64) NOT NULL COMMENT '期号',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0开盘 1封盘 2已开奖',
    preset_result VARCHAR(64) NULL COMMENT '后台预设开奖号',
    draw_result VARCHAR(64) NULL COMMENT '实际开奖结果',
    draw_detail_json VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '开奖扩展详情JSON',
    open_time DATETIME NOT NULL COMMENT '开盘时间(UTC)',
    close_time DATETIME NOT NULL COMMENT '封盘时间(UTC)',
    draw_time DATETIME NOT NULL COMMENT '开奖时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_room_issue (room_code, issue_no),
    KEY idx_issue_status_time (status, draw_time),
    KEY idx_issue_kind_room_id (game_kind, room_code, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='统一彩票期号表';

CREATE TABLE IF NOT EXISTS game_lottery_bet (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '注单号',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    game_kind VARCHAR(32) NOT NULL COMMENT '彩种类型',
    room_code VARCHAR(32) NOT NULL COMMENT '房间编码',
    issue_no VARCHAR(64) NOT NULL COMMENT '期号',
    play_code VARCHAR(32) NOT NULL COMMENT '玩法编码',
    bet_content VARCHAR(64) NOT NULL COMMENT '投注内容',
    bet_amount DECIMAL(19,4) NOT NULL COMMENT '下注金额',
    fee_amount DECIMAL(19,4) NOT NULL COMMENT '2%抽水金额',
    real_bet_amount DECIMAL(19,4) NOT NULL COMMENT '有效下注金额(扣除抽水)',
    odds DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '命中生效赔率',
    win_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '派奖金额',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0待开奖 1已中奖 2未中奖',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    settle_time DATETIME NULL COMMENT '结算时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_lottery_bet_order_no (order_no),
    KEY idx_bet_issue_status (room_code, issue_no, status),
    KEY idx_bet_user_id (user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='统一彩票注单表';

CREATE TABLE IF NOT EXISTS game_third_catalog (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    game_code VARCHAR(64) NOT NULL COMMENT '游戏唯一编码',
    provider_code VARCHAR(32) NOT NULL COMMENT '游戏商编码',
    category_code VARCHAR(32) NOT NULL COMMENT '分类：CRASH/SLOT/MINES/FISHING',
    game_name VARCHAR(64) NOT NULL COMMENT '游戏名称',
    cover_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT '封面图URL',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1正常 0维护',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序',
    PRIMARY KEY (id),
    UNIQUE KEY uk_game_code (game_code),
    KEY idx_catalog_cat_sort (category_code, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='三方模拟游戏目录表';

CREATE TABLE IF NOT EXISTS game_third_round (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    round_order_no VARCHAR(64) NOT NULL COMMENT '局内幂等单号',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    game_code VARCHAR(64) NOT NULL COMMENT '游戏编码',
    provider_code VARCHAR(32) NOT NULL COMMENT '游戏商编码',
    bet_amount DECIMAL(19,4) NOT NULL COMMENT '下注金额',
    win_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '派奖金额',
    outcome VARCHAR(16) NOT NULL COMMENT '结果：WIN/LOSE',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1已结算',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_round_order_no (round_order_no),
    KEY idx_round_user_id (user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='三方模拟试玩局内记录表';

-- 种子数据：三方模拟游戏目录（6 款）
INSERT INTO game_third_catalog (id, game_code, provider_code, category_code, game_name, cover_url, status, sort_order) VALUES
(1, 'AVIATOR', 'SPRIBE', 'CRASH', 'Aviator', '/assets/games/aviator.png', 1, 1),
(2, 'FORTUNE_TIGER', 'PG_SOFT', 'SLOT', 'Fortune Tiger', '/assets/games/fortune-tiger.png', 1, 2),
(3, 'MINES', 'SPRIBE', 'MINES', 'Mines', '/assets/games/mines.png', 1, 3),
(4, 'CRASH', 'GAME_SIM', 'CRASH', 'Crash', '/assets/games/crash.png', 1, 4),
(5, 'FORTUNE_OX', 'PG_SOFT', 'SLOT', 'Fortune Ox', '/assets/games/fortune-ox.png', 1, 5),
(6, 'MEGA_FISHING', 'JILI', 'FISHING', 'Mega Fishing', '/assets/games/mega-fishing.png', 1, 6);

-- 后台菜单种子：游戏管理及子菜单
INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(12, 0, '游戏管理', '/game', 'Layout', 'Trophy', '', 1, 5, 1, '2026-12-21 00:00:00'),
(13, 12, '彩票期号', '/game/issues', 'game/issues/index', 'Timer', 'game:issue:list', 2, 1, 1, '2026-12-21 00:00:00'),
(14, 12, '游戏注单', '/game/bets', 'game/bets/index', 'Tickets', 'game:bet:list', 2, 2, 1, '2026-12-21 00:00:00'),
(15, 12, '三方游戏', '/game/catalog', 'game/catalog/index', 'Grid', 'game:catalog:list', 2, 3, 1, '2026-12-21 00:00:00');

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 12), (1, 13), (1, 14), (1, 15);
