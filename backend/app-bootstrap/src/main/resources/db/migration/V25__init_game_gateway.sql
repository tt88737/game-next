-- V25: 三方游戏真实网关扩展（Seamless/Transfer 厂商配置、目录扩展、无缝流水幂等与故障日志）

-- 1. 扩展 game_provider 厂商配置
ALTER TABLE game_provider ADD COLUMN wallet_mode VARCHAR(16) NOT NULL DEFAULT 'SEAMLESS' COMMENT '钱包模式：SEAMLESS/TRANSFER';
ALTER TABLE game_provider ADD COLUMN app_id VARCHAR(128) NOT NULL DEFAULT '' COMMENT '三方应用ID';
ALTER TABLE game_provider ADD COLUMN api_secret_enc VARCHAR(512) NOT NULL DEFAULT '' COMMENT 'API密钥(加密/掩码)';
ALTER TABLE game_provider ADD COLUMN callback_secret_enc VARCHAR(512) NOT NULL DEFAULT '' COMMENT '回调验签密钥(加密/掩码)';
ALTER TABLE game_provider ADD COLUMN ip_whitelist VARCHAR(512) NOT NULL DEFAULT '' COMMENT '回调IP白名单(逗号分隔)';
ALTER TABLE game_provider ADD COLUMN currency VARCHAR(16) NOT NULL DEFAULT 'BRL' COMMENT '默认币种';
ALTER TABLE game_provider ADD COLUMN lang VARCHAR(16) NOT NULL DEFAULT 'en' COMMENT '默认语言';
ALTER TABLE game_provider ADD COLUMN ext_config VARCHAR(2048) NOT NULL DEFAULT '' COMMENT '扩展配置JSON';

-- 2. 扩展 game_third_catalog 游戏目录
ALTER TABLE game_third_catalog ADD COLUMN external_game_id VARCHAR(128) NOT NULL DEFAULT '' COMMENT '厂商侧真实游戏ID';
ALTER TABLE game_third_catalog ADD COLUMN support_demo TINYINT NOT NULL DEFAULT 1 COMMENT '是否支持试玩：1支持 0不支持';
ALTER TABLE game_third_catalog ADD COLUMN device_type VARCHAR(16) NOT NULL DEFAULT 'ALL' COMMENT '适配终端：H5/PC/ALL';

UPDATE game_third_catalog SET external_game_id = game_code WHERE external_game_id = '';

-- 3. 扩展 game_third_round 注单表
ALTER TABLE game_third_round ADD COLUMN external_round_id VARCHAR(128) NULL COMMENT '厂商局号';
ALTER TABLE game_third_round ADD COLUMN external_tx_id VARCHAR(128) NULL COMMENT '厂商交易流水号';
ALTER TABLE game_third_round ADD COLUMN session_id VARCHAR(64) NULL COMMENT '启动会话ID';
ALTER TABLE game_third_round ADD COLUMN valid_bet_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '有效投注金额';
ALTER TABLE game_third_round ADD COLUMN currency VARCHAR(16) NOT NULL DEFAULT 'BRL' COMMENT '币种';
ALTER TABLE game_third_round ADD COLUMN settle_time DATETIME NULL COMMENT '结算时间(UTC)';
ALTER TABLE game_third_round ADD COLUMN raw_payload TEXT NULL COMMENT '原始回调载荷';

-- 4. 新增无缝钱包交易幂等流水表 game_third_tx
CREATE TABLE IF NOT EXISTS game_third_tx (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    provider_code VARCHAR(32) NOT NULL COMMENT '厂商编码',
    external_tx_id VARCHAR(128) NOT NULL COMMENT '厂商交易流水号',
    round_order_no VARCHAR(64) NOT NULL DEFAULT '' COMMENT '平台局号',
    external_round_id VARCHAR(128) NOT NULL DEFAULT '' COMMENT '厂商局号',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    game_code VARCHAR(64) NOT NULL DEFAULT '' COMMENT '游戏编码',
    action VARCHAR(32) NOT NULL COMMENT '动作：balance/bet/settle/bet_and_settle/cancel',
    amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '交易金额',
    balance_after DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '交易后余额',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1成功 2失败',
    request_payload TEXT NULL COMMENT '请求载荷',
    response_payload TEXT NULL COMMENT '响应快照',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_provider_tx (provider_code, external_tx_id),
    KEY idx_third_tx_round (round_order_no),
    KEY idx_third_tx_user (user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='三方游戏无缝钱包交易幂等流水表';

-- 5. 新增三方 API 故障告警日志表 third_api_error_log
CREATE TABLE IF NOT EXISTS third_api_error_log (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    provider_code VARCHAR(32) NOT NULL DEFAULT '' COMMENT '厂商编码',
    api_action VARCHAR(64) NOT NULL DEFAULT '' COMMENT '接口动作',
    direction VARCHAR(16) NOT NULL DEFAULT 'INBOUND' COMMENT '方向：OUTBOUND/INBOUND',
    request_url VARCHAR(512) NOT NULL DEFAULT '' COMMENT '请求URL',
    trace_id VARCHAR(64) NOT NULL DEFAULT '' COMMENT '链路追踪ID',
    user_id BIGINT NULL COMMENT '会员ID',
    round_order_no VARCHAR(64) NOT NULL DEFAULT '' COMMENT '局号',
    http_status INT NULL COMMENT 'HTTP状态码',
    error_code VARCHAR(64) NOT NULL DEFAULT '' COMMENT '错误码',
    error_msg VARCHAR(512) NOT NULL DEFAULT '' COMMENT '错误信息',
    request_body TEXT NULL COMMENT '请求体(脱敏)',
    response_body TEXT NULL COMMENT '响应体',
    latency_ms BIGINT NOT NULL DEFAULT 0 COMMENT '耗时(ms)',
    alert_status TINYINT NOT NULL DEFAULT 0 COMMENT '告警状态：0未告警 1已告警',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_third_err_provider_time (provider_code, create_time),
    KEY idx_third_err_trace (trace_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='三方游戏API故障告警日志表';

-- 6. 后台菜单与按钮权限（游戏管理 parent_id=12）
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(68, 12, '三方API日志', '/game/third-error-logs', 'game/ThirdErrorLogsView', 'Warning', 'game:errorlog:list', 2, 8, 1, '2026-12-25 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 68);
