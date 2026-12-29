-- V26: 补充支付回调日志菜单与角色权限

INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(69, 7, '支付回调日志', '/finance/notify-logs', 'finance/notify-logs/index', 'Document', 'finance:notify:list', 2, 7, 1, '2026-12-25 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 69);
