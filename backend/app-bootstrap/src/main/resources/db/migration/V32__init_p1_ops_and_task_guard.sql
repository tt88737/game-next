-- Spec 35: P1 体验与运营批量工具（任务风控字段与菜单命名统一）

-- 1. act_task_config 增加流水倍数与单日预算上限
ALTER TABLE act_task_config
    ADD COLUMN turnover_multiplier DECIMAL(10,2) NOT NULL DEFAULT 1.00 COMMENT '奖励打码倍数';

ALTER TABLE act_task_config
    ADD COLUMN daily_budget_limit DECIMAL(19,4) NOT NULL DEFAULT 0.0000 COMMENT '单日总发放预算上限(0表示不限)';

-- 2. 统一 sys_menu 菜单名称与前端页签标题一致
UPDATE sys_menu SET menu_name = '用户管理' WHERE id = 3;
UPDATE sys_menu SET menu_name = 'VIP 成长与日志' WHERE id = 18;
UPDATE sys_menu SET menu_name = '洗码领取记录' WHERE id = 19;
UPDATE sys_menu SET menu_name = '任务与救济金配置' WHERE id = 45;
UPDATE sys_menu SET menu_name = '三方回调日志' WHERE path = '/finance/notify-logs';
