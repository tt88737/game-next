-- Spec 45: 代理申请审核、团队合伙人阶梯与净负盈利返佣结算

-- 1. 代理申请表
CREATE TABLE IF NOT EXISTS member_agent_application (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    user_id BIGINT NOT NULL COMMENT '会员ID',
    account VARCHAR(64) NOT NULL COMMENT '会员账号',
    contact_info VARCHAR(128) NOT NULL DEFAULT '' COMMENT '联系方式(TG/WhatsApp/手机)',
    promo_plan VARCHAR(512) NOT NULL DEFAULT '' COMMENT '推广渠道与计划说明',
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING' COMMENT '状态：PENDING/APPROVED/REJECTED',
    audit_by VARCHAR(64) NULL COMMENT '审核人',
    audit_remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '审核备注',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    audit_time DATETIME NULL COMMENT '审核时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_agent_app_user_status (user_id, status),
    KEY idx_agent_app_status (status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='高级代理申请审核表';

-- 2. 团队合伙人阶梯表
CREATE TABLE IF NOT EXISTS member_partner_tier (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    tier_name VARCHAR(64) NOT NULL COMMENT '阶梯名称',
    min_active_members INT NOT NULL DEFAULT 1 COMMENT '有效活跃直属成员门槛',
    min_team_bet DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '团队累计有效投注门槛',
    bonus_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '达标奖励金额',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_partner_tier_status (status, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='团队合伙人阶梯奖励表';

INSERT INTO member_partner_tier (id, tier_name, min_active_members, min_team_bet, bonus_amount, sort_order, status) VALUES
(1, '青铜合伙人', 3, 5000.0000, 88.0000, 1, 1),
(2, '白银合伙人', 10, 30000.0000, 388.0000, 2, 1),
(3, '黄金合伙人', 30, 100000.0000, 1288.0000, 3, 1)
ON DUPLICATE KEY UPDATE
    tier_name = VALUES(tier_name),
    min_active_members = VALUES(min_active_members),
    min_team_bet = VALUES(min_team_bet),
    bonus_amount = VALUES(bonus_amount),
    sort_order = VALUES(sort_order),
    status = VALUES(status);

-- 3. 代理净负盈利返佣结算台账表
CREATE TABLE IF NOT EXISTS member_profit_rebate_record (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    period_key VARCHAR(32) NOT NULL COMMENT '结算周期(如 2026-12)',
    agent_user_id BIGINT NOT NULL COMMENT '代理会员ID',
    team_bet DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '团队有效投注',
    team_win DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '团队总派彩',
    net_profit_loss DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '平台净盈亏(投注-派彩)',
    carry_over_prev DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '上期结转负盈利',
    rebate_rate DECIMAL(8,4) NOT NULL DEFAULT 0.0000 COMMENT '生效分成比例',
    rebate_amount DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '实发佣金金额',
    status VARCHAR(20) NOT NULL DEFAULT 'SETTLED' COMMENT '状态：SETTLED/CARRY_OVER',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '结算时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_profit_rebate_period_agent (period_key, agent_user_id),
    KEY idx_profit_rebate_agent (agent_user_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='代理净负盈利返佣结算台账表';

-- 4. 菜单与按钮权限
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(80, 16, '代理与合伙人中心', '/growth/agent-center', 'growth/AgentCenterView', 'Connection', 'growth:agent:list', 2, 5, 1, '2026-12-29 00:00:00'),
(162, 80, '代理审核与返佣结算', '', '', '', 'growth:agent:save', 3, 1, 1, '2026-12-29 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES (1, 80), (1, 162);
