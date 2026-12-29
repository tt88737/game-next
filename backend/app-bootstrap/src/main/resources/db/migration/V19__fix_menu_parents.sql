-- V19: 修正 P0/P1/P2 新增菜单父级归属（系统管理=2，会员管理=5）
UPDATE sys_menu SET parent_id = 2 WHERE id IN (47, 49, 52);
UPDATE sys_menu SET parent_id = 5 WHERE id = 48;
