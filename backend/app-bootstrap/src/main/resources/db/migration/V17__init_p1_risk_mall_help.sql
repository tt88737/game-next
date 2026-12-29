-- P1 补齐：会员风控、提现账户管理、商城/超级大奖、代理礼包码与帮助反馈
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，时间 DATETIME

-- 1. 会员登录日志表
CREATE TABLE IF NOT EXISTS member_login_log (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    username VARCHAR(64) NOT NULL COMMENT '会员账号',
    login_ip VARCHAR(64) NOT NULL DEFAULT '' COMMENT '登录IP',
    user_agent VARCHAR(512) NOT NULL DEFAULT '' COMMENT 'User-Agent',
    login_status VARCHAR(20) NOT NULL DEFAULT 'SUCCESS' COMMENT '登录状态：SUCCESS/FAIL',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_login_log_user (user_id, created_at),
    KEY idx_login_log_ip (login_ip),
    KEY idx_login_log_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员登录日志表';

-- 2. 会员风控黑名单表
CREATE TABLE IF NOT EXISTS member_blacklist (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    username VARCHAR(64) NOT NULL COMMENT '会员账号',
    block_type VARCHAR(20) NOT NULL COMMENT '限制类型：BETTING/ACTIVITY',
    reason VARCHAR(255) NOT NULL DEFAULT '' COMMENT '拉黑原因',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1生效 0已解除',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_blacklist_user_type (user_id, block_type, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员风控黑名单表';

-- 3. 后台 IP 白名单表
CREATE TABLE IF NOT EXISTS sys_ip_whitelist (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    ip_address VARCHAR(64) NOT NULL COMMENT 'IP地址',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ip_whitelist_addr (ip_address)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='后台IP白名单表';

-- 4. 会员常用收货地址簿
CREATE TABLE IF NOT EXISTS member_address (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    receiver_name VARCHAR(64) NOT NULL COMMENT '收货人姓名',
    receiver_phone VARCHAR(32) NOT NULL COMMENT '收货人电话',
    detail_address VARCHAR(255) NOT NULL COMMENT '详细地址',
    is_default TINYINT NOT NULL DEFAULT 0 COMMENT '是否默认：1是 0否',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_member_address_user (user_id, is_default)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员常用收货地址表';

-- 5. 超级大奖（SuperJackpot）领奖记录表
CREATE TABLE IF NOT EXISTS act_super_jackpot (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    game_code VARCHAR(64) NOT NULL COMMENT '游戏编码',
    bet_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '投注金额',
    win_multiplier DECIMAL(10,2) NOT NULL DEFAULT 0.00 COMMENT '中奖倍数',
    bonus_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '大奖金额',
    status VARCHAR(20) NOT NULL DEFAULT 'CLAIMABLE' COMMENT '状态：CLAIMABLE/CLAIMED',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    claimed_at DATETIME NULL COMMENT '领取时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_super_jackpot_user (user_id, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='超级大奖领奖表';

-- 6. 帮助中心文章表
CREATE TABLE IF NOT EXISTS ops_help_article (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    category VARCHAR(20) NOT NULL COMMENT '分类：GUIDE/ABOUT/PRIVACY',
    title VARCHAR(128) NOT NULL COMMENT '文章标题',
    content TEXT NOT NULL COMMENT '文章内容',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序号',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_help_category_status (category, status, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='帮助中心文章表';

INSERT IGNORE INTO ops_help_article (id, category, title, content, sort_order, status, created_at, updated_at) VALUES
(1, 'GUIDE', '新手指南：如何快速开始游戏与充提', '欢迎来到 GameNext！注册并绑定提现账户后，可通过充值通道快速入账，参与彩票或三方游戏，满足打码要求后即可申请极速提现。', 1, 1, '2026-12-23 00:00:00', '2026-12-23 00:00:00'),
(2, 'ABOUT', '关于我们：平台合规与公平承诺', 'GameNext 致力于打造安全、透明、公平的娱乐平台，所有开奖与资金流水均受严格审计保护。', 2, 1, '2026-12-23 00:00:00', '2026-12-23 00:00:00'),
(3, 'PRIVACY', '隐私协议：用户数据与安全保护政策', '我们采用业界标准加密与 Google 2FA 双重验证机制保护您的账户信息与资产安全，绝不向第三方泄露您的个人隐私。', 3, 1, '2026-12-23 00:00:00', '2026-12-23 00:00:00');

-- 7. 意见反馈表
CREATE TABLE IF NOT EXISTS ops_feedback (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    username VARCHAR(64) NOT NULL COMMENT '会员账号',
    title VARCHAR(128) NOT NULL COMMENT '反馈标题',
    content TEXT NOT NULL COMMENT '反馈内容',
    reply_content TEXT NULL COMMENT '客服回复内容',
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING/REPLIED',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    replied_at DATETIME NULL COMMENT '回复时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_feedback_user (user_id, id),
    KEY idx_feedback_status (status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员意见反馈表';

-- 8. 礼包码表扩展创建人字段（0=平台后台，>0=代理会员ID）
ALTER TABLE act_gift_code
    ADD COLUMN creator_user_id BIGINT NOT NULL DEFAULT 0 COMMENT '创建人会员ID(0为平台后台)';

-- 9. 后台菜单与按钮权限（并授权超级管理员 role_id = 1）
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(48, 2, '会员风控', '/member/risk-control', 'member/RiskControlView', 'Warning', 'member:risk:list', 2, 2, 1, '2026-12-23 00:00:00'),
(135, 48, '操作风控', '', '', '', 'member:risk:save', 3, 1, 1, '2026-12-23 00:00:00'),
(49, 1, 'IP白名单', '/system/ip-whitelist', 'system/IpWhitelistView', 'Lock', 'system:ipwhitelist:list', 2, 7, 1, '2026-12-23 00:00:00'),
(136, 49, '保存白名单', '', '', '', 'system:ipwhitelist:save', 3, 1, 1, '2026-12-23 00:00:00'),
(50, 29, '帮助与反馈', '/ops/help-feedback', 'ops/HelpFeedbackView', 'QuestionFilled', 'ops:help:list', 2, 6, 1, '2026-12-23 00:00:00'),
(137, 50, '编辑与回复', '', '', '', 'ops:help:save', 3, 1, 1, '2026-12-23 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 48),
(1, 135),
(1, 49),
(1, 136),
(1, 50),
(1, 137);
