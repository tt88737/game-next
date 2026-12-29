-- Spec 33: 权限码对齐、菜单组件路径修正、工单SLA扩展与超级大奖幂等字段

-- 1. 修正 sys_menu 中 member:user:list 权限码与组件路径偏差
UPDATE sys_menu SET permission = 'member:user:list', component = 'member/list/index' WHERE id = 6;
UPDATE sys_menu SET component = 'game/third-error-logs/index' WHERE id = 68;

-- 2. 补充 AdminSafeController / AdminMallController / AdminOpsController 细粒度按钮权限
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(154, 20, '手动结算保险箱利息', '', '', '', 'finance:safe:settle', 3, 1, 1, '2026-12-27 00:00:00'),
(155, 25, '商城商品与发货管理', '', '', '', 'mall:manage:save', 3, 1, 1, '2026-12-27 00:00:00'),
(156, 30, '公告新增与编辑', '', '', '', 'ops:notice:save', 3, 1, 1, '2026-12-27 00:00:00'),
(157, 31, '发送站内信', '', '', '', 'ops:message:save', 3, 1, 1, '2026-12-27 00:00:00'),
(158, 32, '回复会员工单', '', '', '', 'ops:workorder:save', 3, 1, 1, '2026-12-27 00:00:00'),
(159, 23, '审核新会员礼包', '', '', '', 'activity:newuser:save', 3, 1, 1, '2026-12-27 00:00:00'),
(160, 24, '创建锦标赛', '', '', '', 'activity:championship:save', 3, 1, 1, '2026-12-27 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 154), (1, 155), (1, 156), (1, 157), (1, 158), (1, 159), (1, 160);

-- 3. 扩展 sys_work_order 支持工单分类与 SLA 时限闭环
ALTER TABLE sys_work_order ADD COLUMN category_code VARCHAR(32) NOT NULL DEFAULT 'GENERAL' COMMENT '工单分类编码';
ALTER TABLE sys_work_order ADD COLUMN sla_deadline DATETIME NULL COMMENT 'SLA响应截止时间(UTC)';

-- 4. 扩展 act_super_jackpot 支持按注单号幂等防重
ALTER TABLE act_super_jackpot ADD COLUMN source_order_no VARCHAR(64) NULL COMMENT '来源注单号(幂等防重)';
CREATE UNIQUE INDEX uk_super_jackpot_order ON act_super_jackpot (source_order_no);
