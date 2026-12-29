-- P2 补齐：渠道归因 ROI、消息通道与细粒度运营报表
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，时间 DATETIME

-- 1. 推广渠道表
CREATE TABLE IF NOT EXISTS ops_channel (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    channel_code VARCHAR(32) NOT NULL COMMENT '渠道编码',
    channel_name VARCHAR(64) NOT NULL COMMENT '渠道名称',
    domain_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT '推广落地页域名',
    ad_cost DECIMAL(12,2) NOT NULL DEFAULT 0.00 COMMENT '投放成本',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ops_channel_code (channel_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='推广渠道表';

INSERT IGNORE INTO ops_channel (id, channel_code, channel_name, domain_url, ad_cost, status, created_at, updated_at) VALUES
(1, 'organic', '自然流量', 'https://play.gamenext.demo', 0.00, 1, '2026-12-23 00:00:00', '2026-12-23 00:00:00'),
(2, 'fb_ad_01', 'Facebook投放', 'https://fb01.gamenext.demo', 1000.00, 1, '2026-12-23 00:00:00', '2026-12-23 00:00:00');

-- 2. 会员表扩展渠道编码列
ALTER TABLE member_user
    ADD COLUMN channel_code VARCHAR(32) NULL COMMENT '推广渠道编码';

-- 3. 系统消息通道配置表
CREATE TABLE IF NOT EXISTS sys_notify_channel (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    channel_type VARCHAR(20) NOT NULL COMMENT '通道类型：SMS/EMAIL/TG_BOT',
    channel_name VARCHAR(64) NOT NULL COMMENT '通道名称',
    endpoint_config TEXT NOT NULL COMMENT '通道端点配置(JSON)',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_notify_channel_type (channel_type, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统消息通道配置表';

INSERT IGNORE INTO sys_notify_channel (id, channel_type, channel_name, endpoint_config, status, updated_at) VALUES
(1, 'SMS', '短信通道(Mock)', '{"provider":"mock-sms","sender":"GameNext"}', 1, '2026-12-23 00:00:00'),
(2, 'EMAIL', '邮件通道(Mock)', '{"host":"smtp.mock.local","from":"noreply@gamenext.demo"}', 1, '2026-12-23 00:00:00'),
(3, 'TG_BOT', 'Telegram Bot 通道(Mock)', '{"botToken":"mock-token","chatId":"@gamenext_ops"}', 1, '2026-12-23 00:00:00');

-- 4. 系统消息发送日志表
CREATE TABLE IF NOT EXISTS sys_notify_log (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    channel_type VARCHAR(20) NOT NULL COMMENT '通道类型：SMS/EMAIL/TG_BOT',
    target VARCHAR(120) NOT NULL COMMENT '接收目标(手机号/邮箱/ChatID)',
    content TEXT NOT NULL COMMENT '发送内容',
    send_status VARCHAR(20) NOT NULL DEFAULT 'MOCK_SUCCESS' COMMENT '发送状态：MOCK_SUCCESS/FAIL',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发送时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_notify_log_type (channel_type, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='系统消息发送日志表';

-- 5. 后台菜单与按钮权限（并授权超级管理员 role_id = 1）
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(51, 29, '渠道归因', '/ops/channels', 'ops/ChannelsView', 'Promotion', 'ops:channel:list', 2, 7, 1, '2026-12-23 00:00:00'),
(138, 51, '保存渠道', '', '', '', 'ops:channel:save', 3, 1, 1, '2026-12-23 00:00:00'),
(52, 1, '消息通道', '/system/notify-channels', 'system/NotifyChannelsView', 'MessageBox', 'system:notify:list', 2, 8, 1, '2026-12-23 00:00:00'),
(139, 52, '配置与测试', '', '', '', 'system:notify:save', 3, 1, 1, '2026-12-23 00:00:00'),
(53, 26, '多维分析', '/report/advanced', 'report/AdvancedReportView', 'TrendCharts', 'report:advanced:list', 2, 3, 1, '2026-12-23 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 51),
(1, 138),
(1, 52),
(1, 139),
(1, 53);
