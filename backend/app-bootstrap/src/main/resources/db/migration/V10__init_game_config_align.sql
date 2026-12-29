-- 游戏大类、三方厂商、游戏目录与彩票玩法赔率配置对齐
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，时间 DATETIME

CREATE TABLE IF NOT EXISTS game_category (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    category_code VARCHAR(32) NOT NULL COMMENT '大类编码：CRASH/SLOT/MINES/FISHING/LOTTERY',
    category_name VARCHAR(64) NOT NULL COMMENT '大类名称',
    icon_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT '图标URL',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_category_code (category_code),
    KEY idx_category_status_sort (status, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='游戏大类表';

CREATE TABLE IF NOT EXISTS game_provider (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    provider_code VARCHAR(32) NOT NULL COMMENT '厂商编码：SPRIBE/PG_SOFT/JILI/GAME_SIM',
    provider_name VARCHAR(64) NOT NULL COMMENT '厂商名称',
    api_gateway VARCHAR(255) NOT NULL DEFAULT '' COMMENT '三方API网关',
    merchant_code VARCHAR(64) NOT NULL DEFAULT '' COMMENT '商户号',
    fee_rate DECIMAL(8,4) NOT NULL DEFAULT 0.0000 COMMENT '抽成费率',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_provider_code (provider_code),
    KEY idx_provider_status_sort (status, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='三方游戏厂商表';

CREATE TABLE IF NOT EXISTS game_lottery_room_config (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    game_kind VARCHAR(32) NOT NULL COMMENT '彩种类型：WINGO/TRX_WINGO/FIVE_D/K3',
    room_code VARCHAR(32) NOT NULL COMMENT '房间编码',
    room_name VARCHAR(64) NOT NULL COMMENT '房间名称',
    interval_seconds INT NOT NULL COMMENT '开奖周期（秒）',
    close_before_seconds INT NOT NULL DEFAULT 5 COMMENT '提前封盘秒数',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_room_code (room_code),
    KEY idx_room_kind_sort (game_kind, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='自研彩票房间配置表';

CREATE TABLE IF NOT EXISTS game_lottery_play_config (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    game_kind VARCHAR(32) NOT NULL COMMENT '彩种类型：WINGO/TRX_WINGO/FIVE_D/K3',
    play_code VARCHAR(32) NOT NULL COMMENT '玩法编码',
    play_name VARCHAR(64) NOT NULL COMMENT '玩法名称',
    bet_option VARCHAR(64) NOT NULL COMMENT '投注选项/分组',
    odds DECIMAL(10,4) NOT NULL COMMENT '赔率',
    min_bet DECIMAL(18,2) NOT NULL DEFAULT 1.00 COMMENT '单注最小金额',
    max_bet DECIMAL(18,2) NOT NULL DEFAULT 100000.00 COMMENT '单注最大金额',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_kind_play_option (game_kind, play_code, bet_option),
    KEY idx_play_kind_sort (game_kind, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='自研彩票玩法赔率配置表';

-- 预置游戏大类（5 个）
INSERT INTO game_category (id, category_code, category_name, icon_url, sort_order, status, create_time, update_time) VALUES
(1, 'CRASH', '快开爆破', '/assets/categories/crash.png', 1, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'),
(2, 'SLOT', '电子老虎机', '/assets/categories/slot.png', 2, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'),
(3, 'MINES', '扫雷益智', '/assets/categories/mines.png', 3, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'),
(4, 'FISHING', '捕鱼达人', '/assets/categories/fishing.png', 4, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'),
(5, 'LOTTERY', '自研彩票', '/assets/categories/lottery.png', 5, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00');

-- 预置三方厂商（4 个）
INSERT INTO game_provider (id, provider_code, provider_name, api_gateway, merchant_code, fee_rate, sort_order, status, remark, create_time, update_time) VALUES
(1, 'SPRIBE', 'Spribe', 'https://api.spribe.sim', 'MCH_SPRIBE_01', 0.1200, 1, 1, 'Aviator/Mines 厂商', '2026-12-22 00:00:00', '2026-12-22 00:00:00'),
(2, 'PG_SOFT', 'PG Soft', 'https://api.pgsoft.sim', 'MCH_PG_01', 0.1500, 2, 1, 'PG 电子老虎机厂商', '2026-12-22 00:00:00', '2026-12-22 00:00:00'),
(3, 'JILI', 'JILI Games', 'https://api.jili.sim', 'MCH_JILI_01', 0.1400, 3, 1, '捕鱼与棋牌厂商', '2026-12-22 00:00:00', '2026-12-22 00:00:00'),
(4, 'GAME_SIM', 'GameSim', 'https://api.gamesim.local', 'MCH_SIM_01', 0.0000, 4, 1, '平台内置模拟厂商', '2026-12-22 00:00:00', '2026-12-22 00:00:00');

-- 预置自研彩票房间配置（全部 17 个房间）
INSERT INTO game_lottery_room_config (id, game_kind, room_code, room_name, interval_seconds, close_before_seconds, status, sort_order, update_time) VALUES
(1, 'WINGO', '100', 'WinGo 30s', 30, 5, 1, 1, '2026-12-22 00:00:00'),
(2, 'WINGO', '101', 'WinGo 1m', 60, 5, 1, 2, '2026-12-22 00:00:00'),
(3, 'WINGO', '102', 'WinGo 3m', 180, 5, 1, 3, '2026-12-22 00:00:00'),
(4, 'WINGO', '103', 'WinGo 5m', 300, 5, 1, 4, '2026-12-22 00:00:00'),
(5, 'WINGO', '104', 'WinGo 10m', 600, 5, 1, 5, '2026-12-22 00:00:00'),
(6, 'TRX_WINGO', '401', 'TrxWinGo 1m', 60, 5, 1, 6, '2026-12-22 00:00:00'),
(7, 'TRX_WINGO', '402', 'TrxWinGo 3m', 180, 5, 1, 7, '2026-12-22 00:00:00'),
(8, 'TRX_WINGO', '403', 'TrxWinGo 5m', 300, 5, 1, 8, '2026-12-22 00:00:00'),
(9, 'TRX_WINGO', '404', 'TrxWinGo 10m', 600, 5, 1, 9, '2026-12-22 00:00:00'),
(10, 'FIVE_D', '301', '5D 1m', 60, 5, 1, 10, '2026-12-22 00:00:00'),
(11, 'FIVE_D', '302', '5D 3m', 180, 5, 1, 11, '2026-12-22 00:00:00'),
(12, 'FIVE_D', '303', '5D 5m', 300, 5, 1, 12, '2026-12-22 00:00:00'),
(13, 'FIVE_D', '304', '5D 10m', 600, 5, 1, 13, '2026-12-22 00:00:00'),
(14, 'K3', '201', 'K3 1m', 60, 5, 1, 14, '2026-12-22 00:00:00'),
(15, 'K3', '202', 'K3 3m', 180, 5, 1, 15, '2026-12-22 00:00:00'),
(16, 'K3', '203', 'K3 5m', 300, 5, 1, 16, '2026-12-22 00:00:00'),
(17, 'K3', '204', 'K3 10m', 600, 5, 1, 17, '2026-12-22 00:00:00');

-- 预置各彩种核心玩法赔率配置
INSERT INTO game_lottery_play_config (game_kind, play_code, play_name, bet_option, odds, min_bet, max_bet, status, sort_order, update_time) VALUES
-- WINGO
('WINGO', 'COLOR', '颜色-绿/红', 'GREEN_RED', 2.0000, 1.00, 100000.00, 1, 1, '2026-12-22 00:00:00'),
('WINGO', 'COLOR', '颜色-紫', 'VIOLET', 4.5000, 1.00, 100000.00, 1, 2, '2026-12-22 00:00:00'),
('WINGO', 'BIG_SMALL', '大小', 'BIG_SMALL', 2.0000, 1.00, 100000.00, 1, 3, '2026-12-22 00:00:00'),
('WINGO', 'NUMBER', '单号(0-9)', '0-9', 9.0000, 1.00, 100000.00, 1, 4, '2026-12-22 00:00:00'),
-- TRX_WINGO
('TRX_WINGO', 'COLOR', '颜色-绿/红', 'GREEN_RED', 2.0000, 1.00, 100000.00, 1, 11, '2026-12-22 00:00:00'),
('TRX_WINGO', 'COLOR', '颜色-紫', 'VIOLET', 4.5000, 1.00, 100000.00, 1, 12, '2026-12-22 00:00:00'),
('TRX_WINGO', 'BIG_SMALL', '大小', 'BIG_SMALL', 2.0000, 1.00, 100000.00, 1, 13, '2026-12-22 00:00:00'),
('TRX_WINGO', 'NUMBER', '单号(0-9)', '0-9', 9.0000, 1.00, 100000.00, 1, 14, '2026-12-22 00:00:00'),
-- FIVE_D
('FIVE_D', 'SUM', '总和大小单双', 'BIG_SMALL_ODD_EVEN', 2.0000, 1.00, 100000.00, 1, 21, '2026-12-22 00:00:00'),
('FIVE_D', 'POS_A', 'A位大小单双', 'BIG_SMALL_ODD_EVEN', 2.0000, 1.00, 100000.00, 1, 22, '2026-12-22 00:00:00'),
('FIVE_D', 'POS_A', 'A位单号(0-9)', '0-9', 9.0000, 1.00, 100000.00, 1, 23, '2026-12-22 00:00:00'),
('FIVE_D', 'POS_B', 'B位大小单双', 'BIG_SMALL_ODD_EVEN', 2.0000, 1.00, 100000.00, 1, 24, '2026-12-22 00:00:00'),
('FIVE_D', 'POS_B', 'B位单号(0-9)', '0-9', 9.0000, 1.00, 100000.00, 1, 25, '2026-12-22 00:00:00'),
('FIVE_D', 'POS_C', 'C位大小单双', 'BIG_SMALL_ODD_EVEN', 2.0000, 1.00, 100000.00, 1, 26, '2026-12-22 00:00:00'),
('FIVE_D', 'POS_C', 'C位单号(0-9)', '0-9', 9.0000, 1.00, 100000.00, 1, 27, '2026-12-22 00:00:00'),
('FIVE_D', 'POS_D', 'D位大小单双', 'BIG_SMALL_ODD_EVEN', 2.0000, 1.00, 100000.00, 1, 28, '2026-12-22 00:00:00'),
('FIVE_D', 'POS_D', 'D位单号(0-9)', '0-9', 9.0000, 1.00, 100000.00, 1, 29, '2026-12-22 00:00:00'),
('FIVE_D', 'POS_E', 'E位大小单双', 'BIG_SMALL_ODD_EVEN', 2.0000, 1.00, 100000.00, 1, 30, '2026-12-22 00:00:00'),
('FIVE_D', 'POS_E', 'E位单号(0-9)', '0-9', 9.0000, 1.00, 100000.00, 1, 31, '2026-12-22 00:00:00'),
-- K3
('K3', 'SUM', '和值大小单双', 'BIG_SMALL_ODD_EVEN', 2.0000, 1.00, 100000.00, 1, 41, '2026-12-22 00:00:00'),
('K3', 'SUM', '和值3/18', '3_18', 207.3600, 1.00, 100000.00, 1, 42, '2026-12-22 00:00:00'),
('K3', 'TWO_DIFF', '二不同号', 'TWO_DIFF', 6.9100, 1.00, 100000.00, 1, 43, '2026-12-22 00:00:00'),
('K3', 'TWO_SAME', '二同号复选', 'TWO_SAME_MULTI', 13.8300, 1.00, 100000.00, 1, 44, '2026-12-22 00:00:00'),
('K3', 'TWO_SAME', '二同号单选', 'TWO_SAME_SINGLE', 69.1200, 1.00, 100000.00, 1, 45, '2026-12-22 00:00:00'),
('K3', 'THREE_SAME', '三同号通选', 'ANY', 34.5600, 1.00, 100000.00, 1, 46, '2026-12-22 00:00:00'),
('K3', 'THREE_SAME', '三同号单选', 'THREE_SAME_SINGLE', 207.3600, 1.00, 100000.00, 1, 47, '2026-12-22 00:00:00'),
('K3', 'THREE_DIFF', '三不同号', 'THREE_DIFF', 34.5600, 1.00, 100000.00, 1, 48, '2026-12-22 00:00:00'),
('K3', 'THREE_CONSEC', '三连号通选', 'ANY', 8.6400, 1.00, 100000.00, 1, 49, '2026-12-22 00:00:00');

-- 菜单与按钮权限（挂在 parent_id=12 游戏管理下，及对应页面按钮）
INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(36, 12, '游戏大类', '/game/categories', 'game/categories/index', 'Folder', 'game:category:list', 2, 4, 1, '2026-12-22 00:00:00'),
(37, 12, '三方厂商', '/game/providers', 'game/providers/index', 'OfficeBuilding', 'game:provider:list', 2, 5, 1, '2026-12-22 00:00:00'),
(38, 12, '玩法与赔率', '/game/plays', 'game/plays/index', 'Setting', 'game:play:list', 2, 6, 1, '2026-12-22 00:00:00'),
(119, 36, '保存大类', '', '', '', 'game:category:save', 3, 1, 1, '2026-12-22 00:00:00'),
(120, 37, '保存厂商', '', '', '', 'game:provider:save', 3, 1, 1, '2026-12-22 00:00:00'),
(121, 15, '保存游戏', '', '', '', 'game:catalog:save', 3, 2, 1, '2026-12-22 00:00:00'),
(122, 38, '保存玩法赔率', '', '', '', 'game:play:save', 3, 1, 1, '2026-12-22 00:00:00'),
(123, 13, '立即开奖', '', '', '', 'game:issue:draw', 3, 2, 1, '2026-12-22 00:00:00');

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 36), (1, 37), (1, 38),
(1, 119), (1, 120), (1, 121), (1, 122), (1, 123);
