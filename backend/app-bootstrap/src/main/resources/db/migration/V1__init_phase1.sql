-- Phase 1 核心底座、单轨 RBAC、会员与钱包充提闭环初始化脚本
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，金额 DECIMAL(19,4)，时间 DATETIME

CREATE TABLE IF NOT EXISTS sys_user (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    username VARCHAR(64) NOT NULL COMMENT '用户名',
    password_hash VARCHAR(128) NOT NULL COMMENT 'BCrypt密码哈希',
    nickname VARCHAR(64) NOT NULL DEFAULT '' COMMENT '昵称',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_user_username (username)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='后台管理员表';

CREATE TABLE IF NOT EXISTS sys_role (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    role_code VARCHAR(64) NOT NULL COMMENT '角色编码',
    role_name VARCHAR(64) NOT NULL COMMENT '角色名称',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0禁用',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_sys_role_code (role_code)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='后台角色表';

CREATE TABLE IF NOT EXISTS sys_menu (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    parent_id BIGINT NOT NULL DEFAULT 0 COMMENT '父菜单ID',
    menu_name VARCHAR(64) NOT NULL COMMENT '菜单名称',
    path VARCHAR(128) NOT NULL DEFAULT '' COMMENT '路由路径',
    component VARCHAR(128) NOT NULL DEFAULT '' COMMENT '前端组件路径',
    icon VARCHAR(64) NOT NULL DEFAULT '' COMMENT '图标',
    permission VARCHAR(128) NOT NULL DEFAULT '' COMMENT '权限标识',
    menu_type TINYINT NOT NULL DEFAULT 2 COMMENT '类型：1目录 2菜单 3按钮',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序',
    visible TINYINT NOT NULL DEFAULT 1 COMMENT '是否可见：1是 0否',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_sys_menu_parent_sort (parent_id, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='后台菜单表';

CREATE TABLE IF NOT EXISTS sys_user_role (
    user_id BIGINT NOT NULL COMMENT '管理员ID',
    role_id BIGINT NOT NULL COMMENT '角色ID',
    PRIMARY KEY (user_id, role_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='管理员角色关联表';

CREATE TABLE IF NOT EXISTS sys_role_menu (
    role_id BIGINT NOT NULL COMMENT '角色ID',
    menu_id BIGINT NOT NULL COMMENT '菜单ID',
    PRIMARY KEY (role_id, menu_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='角色菜单关联表';

CREATE TABLE IF NOT EXISTS member_user (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '会员ID',
    account VARCHAR(64) NOT NULL COMMENT '会员账号',
    password_hash VARCHAR(128) NOT NULL COMMENT 'BCrypt密码哈希',
    nickname VARCHAR(64) NOT NULL DEFAULT '' COMMENT '昵称',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1正常 0冻结',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_account (account)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员表';

CREATE TABLE IF NOT EXISTS member_bank_card (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    bank_name VARCHAR(64) NOT NULL COMMENT '银行名称',
    account_name VARCHAR(64) NOT NULL COMMENT '开户人姓名',
    card_no VARCHAR(64) NOT NULL COMMENT '银行卡号',
    ifsc_code VARCHAR(32) NOT NULL DEFAULT '' COMMENT 'IFSC/支行代码',
    is_default TINYINT NOT NULL DEFAULT 0 COMMENT '是否默认：1是 0否',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_member_bank_card_user (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员银行卡表';

CREATE TABLE IF NOT EXISTS finance_wallet (
    user_id BIGINT NOT NULL COMMENT '会员ID(主键)',
    balance DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '可用余额',
    frozen_balance DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '冻结余额',
    required_turnover DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '剩余打码量',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (user_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='会员钱包表';

CREATE TABLE IF NOT EXISTS finance_wallet_ledger (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    ledger_no VARCHAR(64) NOT NULL COMMENT '账变流水号',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    biz_type VARCHAR(32) NOT NULL COMMENT '业务类型',
    biz_order_no VARCHAR(64) NOT NULL DEFAULT '' COMMENT '关联业务单号',
    delta DECIMAL(19,4) NOT NULL COMMENT '变动金额(可正可负)',
    balance_before DECIMAL(19,4) NOT NULL COMMENT '变动前可用余额',
    balance_after DECIMAL(19,4) NOT NULL COMMENT '变动后可用余额',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_ledger_no (ledger_no),
    KEY idx_ledger_user_id (user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='不可变钱包账变流水表';

CREATE TABLE IF NOT EXISTS finance_recharge_order (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '充值单号',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    amount DECIMAL(19,4) NOT NULL COMMENT '充值金额',
    channel_name VARCHAR(64) NOT NULL DEFAULT '' COMMENT '充值渠道',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0待确认 1已入账 2已驳回',
    audit_by VARCHAR(64) NULL COMMENT '审核人',
    audit_time DATETIME NULL COMMENT '审核时间(UTC)',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_no (order_no),
    KEY idx_recharge_user_status (user_id, status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='充值订单表';

CREATE TABLE IF NOT EXISTS finance_withdraw_order (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    order_no VARCHAR(64) NOT NULL COMMENT '提现单号',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    bank_card_id BIGINT NOT NULL COMMENT '银行卡ID',
    bank_snapshot_json VARCHAR(1024) NOT NULL COMMENT '银行卡快照JSON',
    amount DECIMAL(19,4) NOT NULL COMMENT '提现金额',
    status TINYINT NOT NULL DEFAULT 0 COMMENT '状态：0待审核 1已通过 2已驳回',
    audit_by VARCHAR(64) NULL COMMENT '审核人',
    audit_time DATETIME NULL COMMENT '审核时间(UTC)',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_withdraw_order_no (order_no),
    KEY idx_withdraw_user_status (user_id, status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='提现订单表';

-- 种子数据：默认超级管理员 admin (密码 Admin@123)
INSERT INTO sys_user (id, username, password_hash, nickname, status, create_time, update_time)
VALUES (1, 'admin', '$2a$10$r44MPCHCoyVY4Mo77F0.uOHk9cpCmc1Btmk.7Wsh.Wn0rR/qUy3fO', '超级管理员', 1, '2026-12-21 00:00:00', '2026-12-21 00:00:00');

INSERT INTO sys_role (id, role_code, role_name, status, create_time)
VALUES (1, 'SUPER_ADMIN', '超级管理员', 1, '2026-12-21 00:00:00');

INSERT INTO sys_user_role (user_id, role_id) VALUES (1, 1);

-- 后台菜单种子
INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(1, 0, '工作台', '/dashboard', 'dashboard/index', 'Odometer', 'dashboard:view', 2, 1, 1, '2026-12-21 00:00:00'),
(2, 0, '系统管理', '/system', 'Layout', 'Setting', '', 1, 2, 1, '2026-12-21 00:00:00'),
(3, 2, '管理员管理', '/system/users', 'system/users/index', 'User', 'system:user:list', 2, 1, 1, '2026-12-21 00:00:00'),
(4, 2, '角色列表', '/system/roles', 'system/roles/index', 'Key', 'system:role:list', 2, 2, 1, '2026-12-21 00:00:00'),
(5, 0, '会员管理', '/member', 'Layout', 'Avatar', '', 1, 3, 1, '2026-12-21 00:00:00'),
(6, 5, '会员列表', '/member/list', 'member/index', 'UserFilled', 'member:list', 2, 1, 1, '2026-12-21 00:00:00'),
(7, 0, '财务管理', '/finance', 'Layout', 'Wallet', '', 1, 4, 1, '2026-12-21 00:00:00'),
(8, 7, '充值审核', '/finance/recharge', 'finance/recharge/index', 'Money', 'finance:recharge:list', 2, 1, 1, '2026-12-21 00:00:00'),
(9, 7, '提现审核', '/finance/withdraw', 'finance/withdraw/index', 'CreditCard', 'finance:withdraw:list', 2, 2, 1, '2026-12-21 00:00:00'),
(10, 7, '钱包账变', '/finance/ledger', 'finance/ledger/index', 'List', 'finance:ledger:list', 2, 3, 1, '2026-12-21 00:00:00'),
(11, 7, '人工调账', '/finance/manual-adjust', 'finance/manual-adjust/index', 'Edit', 'finance:manual-adjust', 2, 4, 1, '2026-12-21 00:00:00');

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 1), (1, 2), (1, 3), (1, 4), (1, 5), (1, 6), (1, 7), (1, 8), (1, 9), (1, 10), (1, 11);
