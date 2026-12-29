-- Phase 5：运营报表与公告/站内信/工单客服初始化脚本
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，时间 DATETIME

-- 1. 站点公告表
CREATE TABLE IF NOT EXISTS sys_notice (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    title VARCHAR(128) NOT NULL COMMENT '公告标题',
    content TEXT NOT NULL COMMENT '公告内容',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序(越小越靠前)',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_notice_status_sort (status, sort_order, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='站点公告表';

-- 2. 站内信表
CREATE TABLE IF NOT EXISTS sys_site_message (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL DEFAULT 0 COMMENT '接收会员ID(0表示全员群发)',
    title VARCHAR(128) NOT NULL COMMENT '消息标题',
    content TEXT NOT NULL COMMENT '消息内容',
    is_read TINYINT NOT NULL DEFAULT 0 COMMENT '是否已读：0未读 1已读',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_site_msg_user (user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='站内信表';

-- 3. 客服工单表
CREATE TABLE IF NOT EXISTS sys_work_order (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '工单编号',
    user_id BIGINT NOT NULL COMMENT '提交会员ID',
    category VARCHAR(32) NOT NULL COMMENT '工单分类：RECHARGE/WITHDRAW/GAME/OTHER',
    content TEXT NOT NULL COMMENT '问题描述',
    reply_content TEXT NULL COMMENT '客服回复内容',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0待处理 1已回复',
    reply_by VARCHAR(64) NULL COMMENT '回复客服账号',
    reply_time DATETIME NULL COMMENT '回复时间(UTC)',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_work_order_no (order_no),
    KEY idx_work_order_user (user_id, id),
    KEY idx_work_order_status (status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='自助客服工单表';

-- 4. 预置 1 条启用公告
INSERT INTO sys_notice (title, content, status, sort_order, create_time) VALUES
('平台全新升级公告', '欢迎来到全新升级的娱乐平台，极速充提与海量活动已全面上线，祝您游戏愉快！', 1, 1, '2026-12-21 00:00:00');

-- 5. 新增后台菜单：运营报表 & 客服与消息
INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(26, 0, '运营报表', '/report', 'Layout', 'DataAnalysis', '', 1, 8, 1, '2026-12-21 00:00:00'),
(27, 26, '每日汇总报表', '/report/daily', 'report/daily/index', 'Calendar', 'report:daily:list', 2, 1, 1, '2026-12-21 00:00:00'),
(28, 26, '代理业绩报表', '/report/agent', 'report/agent/index', 'UserFilled', 'report:agent:list', 2, 2, 1, '2026-12-21 00:00:00'),
(29, 0, '客服与消息', '/ops', 'Layout', 'Service', '', 1, 9, 1, '2026-12-21 00:00:00'),
(30, 29, '站点公告', '/ops/notices', 'ops/notices/index', 'Bell', 'ops:notice:list', 2, 1, 1, '2026-12-21 00:00:00'),
(31, 29, '站内信管理', '/ops/messages', 'ops/messages/index', 'Message', 'ops:message:list', 2, 2, 1, '2026-12-21 00:00:00'),
(32, 29, '工单客服', '/ops/work-orders', 'ops/work-orders/index', 'ChatDotRound', 'ops:workorder:list', 2, 3, 1, '2026-12-21 00:00:00');

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 26), (1, 27), (1, 28), (1, 29), (1, 30), (1, 31), (1, 32);
