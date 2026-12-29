-- Spec 41: 三方游戏 Transfer 统一调度底座与旧版 20 家真实厂商元数据预置

-- 1. 三方游戏拉单游标表
CREATE TABLE IF NOT EXISTS game_third_pull_cursor (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    provider_code VARCHAR(32) NOT NULL COMMENT '厂商编码',
    last_pull_time DATETIME NULL COMMENT '上次成功拉单截止时间(UTC)',
    last_cursor VARCHAR(128) NOT NULL DEFAULT '' COMMENT '厂商游标/页签',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1正常 0异常',
    last_error VARCHAR(512) NOT NULL DEFAULT '' COMMENT '最近错误信息',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_pull_cursor_provider (provider_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='三方游戏拉单游标表';

-- 2. 三方游戏 Transfer 上下分订单表
CREATE TABLE IF NOT EXISTS game_third_transfer_order (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '平台转账单号',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    provider_code VARCHAR(32) NOT NULL COMMENT '厂商编码',
    direction VARCHAR(8) NOT NULL COMMENT '方向：IN上分/OUT下分',
    amount DECIMAL(19,4) NOT NULL COMMENT '转账金额',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0处理中 1成功 2失败',
    external_tx_id VARCHAR(128) NOT NULL DEFAULT '' COMMENT '厂商流水号',
    error_msg VARCHAR(512) NOT NULL DEFAULT '' COMMENT '失败原因',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_transfer_order_no (order_no),
    KEY idx_transfer_user_provider (user_id, provider_code, id),
    KEY idx_transfer_status_time (status, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='三方游戏Transfer上下分订单表';

-- 3. 补齐旧版全部 20 家真实三方厂商元数据（无硬编码密钥，默认停用待配置）
INSERT IGNORE INTO game_provider (provider_code, provider_name, api_gateway, merchant_code, fee_rate, sort_order, status, remark, wallet_mode, create_time, update_time) VALUES
('CQ9', 'CQ9 Gaming', '', '', 0.1200, 10, 0, '旧版对齐：CQ9电子/捕鱼', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('JDB', 'JDB Gaming', '', '', 0.1200, 11, 0, '旧版对齐：JDB电子/捕鱼(AES-CBC)', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('EVO', 'Evolution Live', '', '', 0.1000, 12, 0, '旧版对齐：EVO真人视讯', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('AG', 'Asia Gaming', '', '', 0.1000, 20, 0, '旧版对齐：AG电子与真人视讯(合并)', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('MG', 'Microgaming', '', '', 0.1200, 21, 0, '旧版对齐：MG电子与真人视讯(合并)', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('EZUGI', 'Ezugi Live', '', '', 0.1000, 22, 0, '旧版对齐：Ezugi真人视讯', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('SEXY_VIDEO', 'AE Sexy Live', '', '', 0.1000, 23, 0, '旧版对齐：Sexy真人视讯', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('KING_MIDAS', 'KingMidas', '', '', 0.1200, 24, 0, '旧版对齐：KingMidas棋牌/休闲', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('OG', 'Oriental Game', '', '', 0.1000, 25, 0, '旧版对齐：OG真人视讯', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('BTI', 'BTi Sports', '', '', 0.1000, 30, 0, '旧版对齐：BTi体育', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('BETBY', 'BETBY Sports', '', '', 0.1000, 31, 0, '旧版对齐：BETBY体育', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('SB', 'SABA Sports', '', '', 0.1000, 32, 0, '旧版对齐：沙巴体育', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('SV388', 'SV388 Cockfight', '', '', 0.1000, 33, 0, '旧版对齐：SV388斗鸡', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('PLAYSTAR', 'PlayStar', '', '', 0.1200, 34, 0, '旧版对齐：PlayStar电子', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('TB', 'TB Gaming & Chess', '', '', 0.1200, 35, 0, '旧版对齐：TB电子与棋牌(合并)', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('MP_CHESS', 'MP Chess', '', '', 0.1200, 36, 0, '旧版对齐：MP棋牌', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
('WICKEST9', '9Wickets', '', '', 0.1000, 37, 0, '旧版对齐：9Wickets板球/体育', 'TRANSFER', '2026-12-29 00:00:00', '2026-12-29 00:00:00');
