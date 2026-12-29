-- Spec 44: 财务专项报表菜单与权限

INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(79, 26, '财务专项报表', '/report/finance-analytics', 'report/FinanceAnalyticsView', 'Histogram', 'report:finance:list', 2, 5, 1, '2026-12-29 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES (1, 79);
