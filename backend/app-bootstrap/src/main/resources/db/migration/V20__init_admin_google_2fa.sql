-- V20: 管理员谷歌二步登录（Google 2FA）开关与绑定

ALTER TABLE sys_user ADD COLUMN totp_secret VARCHAR(64) NULL COMMENT 'Google 2FA TOTP密钥';
ALTER TABLE sys_user ADD COLUMN totp_enabled TINYINT NOT NULL DEFAULT 0 COMMENT '是否启用Google 2FA：1启用 0未启用';

INSERT IGNORE INTO sys_config (config_key, config_name, config_value, config_group, remark) VALUES
('admin_google_auth_enabled', '后台登录谷歌二步验证开关', 'false', 'system', '开启后后台管理员登录强制校验Google 2FA（未绑定强制引导绑定）');

INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(140, 3, '谷歌2FA管理', '', '', '', 'system:user:totp', 3, 5, 1, '2026-12-24 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 140);
