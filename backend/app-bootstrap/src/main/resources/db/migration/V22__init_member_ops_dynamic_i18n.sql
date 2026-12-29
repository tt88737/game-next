-- V22: 会员分组回访、首页弹窗/跑马灯、多客服分流与动态 i18n 词条库

-- 1. 会员分组表
CREATE TABLE IF NOT EXISTS member_group (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    group_name VARCHAR(64) NOT NULL COMMENT '分组名称',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    sort_order INT NOT NULL DEFAULT 1 COMMENT '排序',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态(1启用 0停用)',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_member_group_name (group_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员分组表';

INSERT IGNORE INTO member_group (id, group_name, remark, sort_order, status) VALUES
(1, '普通会员', '系统默认基础会员分组', 1, 1),
(2, 'VIP高净值', '高活跃高净值重点服务会员', 2, 1),
(3, '重点风控', '需重点关注风控行为的会员', 3, 1);

-- 2. member_user 新增分组列
ALTER TABLE member_user ADD COLUMN group_id BIGINT NOT NULL DEFAULT 1 COMMENT '会员分组ID';

-- 3. 会员回访记录表
CREATE TABLE IF NOT EXISTS member_return_visit (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    username VARCHAR(64) NOT NULL COMMENT '会员账号',
    visit_result VARCHAR(32) NOT NULL COMMENT '回访结果',
    remark VARCHAR(500) NOT NULL DEFAULT '' COMMENT '回访备注',
    operator_name VARCHAR(64) NOT NULL COMMENT '操作人账号',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_return_visit_user_id (user_id),
    KEY idx_return_visit_created_at (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员回访记录表';

-- 4. sys_notice 扩展公告类型与弹窗图片
ALTER TABLE sys_notice ADD COLUMN notice_type VARCHAR(24) NOT NULL DEFAULT 'NORMAL' COMMENT '公告类型(NORMAL/POPUP_IMAGE/MARQUEE)';
ALTER TABLE sys_notice ADD COLUMN image_url VARCHAR(500) NULL COMMENT '弹窗图片地址';

-- 5. 多客服分流配置表
CREATE TABLE IF NOT EXISTS ops_customer_service (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    group_name VARCHAR(64) NOT NULL DEFAULT '官方客服' COMMENT '客服分组名称',
    service_name VARCHAR(64) NOT NULL COMMENT '客服名称',
    channel_type VARCHAR(24) NOT NULL DEFAULT 'TELEGRAM' COMMENT '渠道类型(TELEGRAM/WHATSAPP/LINE/CUSTOM)',
    contact_url VARCHAR(500) NOT NULL COMMENT '客服外链地址',
    sort_order INT NOT NULL DEFAULT 1 COMMENT '排序',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态(1启用 0停用)',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_ops_cs_status_sort (status, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='多客服分流配置表';

INSERT IGNORE INTO ops_customer_service (id, group_name, service_name, channel_type, contact_url, sort_order, status) VALUES
(1, 'VIP专属通道', 'Telegram 专属客服', 'TELEGRAM', 'https://t.me/gamenext_vip', 1, 1),
(2, '官方咨询通道', 'WhatsApp 官方客服', 'WHATSAPP', 'https://wa.me/10000000000', 2, 1);

-- 6. 动态多语言词条库表
CREATE TABLE IF NOT EXISTS sys_i18n_message (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    msg_key VARCHAR(128) NOT NULL COMMENT '词条Key',
    zh_cn VARCHAR(500) NOT NULL DEFAULT '' COMMENT '简体中文文案',
    en_us VARCHAR(500) NOT NULL DEFAULT '' COMMENT '英文文案',
    module_name VARCHAR(64) NOT NULL DEFAULT 'common' COMMENT '所属模块',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_i18n_msg_key (msg_key)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='动态多语言词条库表';

INSERT IGNORE INTO sys_i18n_message (id, msg_key, zh_cn, en_us, module_name) VALUES
(1, 'home.welcomeTitle', '欢迎来到娱乐中心', 'Welcome to Game Center', 'home'),
(2, 'common.customerService', '在线客服', 'Customer Service', 'common'),
(3, 'profile.vipCenter', 'VIP会员中心', 'VIP Center', 'profile');

-- 7. 后台菜单与按钮权限
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(55, 5, '分组与回访', '/member/groups-visits', 'member/GroupsVisitsView', 'UserFilled', 'member:group:list', 2, 7, 1, '2026-12-25 00:00:00'),
(142, 55, '保存分组与回访', '', '', '', 'member:group:save', 3, 1, 1, '2026-12-25 00:00:00'),
(56, 29, '多客服配置', '/ops/customer-services', 'ops/CustomerServicesView', 'Service', 'ops:cs:list', 2, 8, 1, '2026-12-25 00:00:00'),
(143, 56, '保存多客服配置', '', '', '', 'ops:cs:save', 3, 1, 1, '2026-12-25 00:00:00'),
(57, 2, '动态词条库', '/system/i18n', 'system/I18nView', 'Collection', 'system:i18n:list', 2, 8, 1, '2026-12-25 00:00:00'),
(144, 57, '保存动态词条', '', '', '', 'system:i18n:save', 3, 1, 1, '2026-12-25 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 55),
(1, 142),
(1, 56),
(1, 143),
(1, 57),
(1, 144);
