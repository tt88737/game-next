-- 首页 Banner 轮播与外链 / 单期累计限红 / 测试账号标记对齐
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，时间 DATETIME

CREATE TABLE IF NOT EXISTS ops_banner (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    title VARCHAR(100) NOT NULL COMMENT 'Banner标题',
    image_url VARCHAR(500) NOT NULL COMMENT '图片地址',
    link_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT '跳转链接',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序(越小越靠前)',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_banner_status_sort (status, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='首页轮播Banner表';

-- 预置 2 条默认黑金 Banner
INSERT INTO ops_banner (id, title, image_url, link_url, sort_order, status, update_time) VALUES
(1, '黑金尊享 · 首充最高赠 888', '/assets/banners/blackgold-welcome.png', '/activity', 1, 1, '2026-12-22 00:00:00'),
(2, '极速快开 · 每日连签领豪礼', '/assets/banners/blackgold-lottery.png', '/lottery', 2, 1, '2026-12-22 00:00:00');

-- 幂等补充站点外链系统参数
INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark)
SELECT 'service_url', '在线客服链接', 'https://t.me/gamenext_support', 'general', 'H5在线客服外链地址'
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'service_url');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark)
SELECT 'apk_download_url', 'APK下载链接', '/download/game-next.apk', 'general', 'H5客户端APK下载地址'
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'apk_download_url');

-- 彩票玩法表增加单期累计限红
ALTER TABLE game_lottery_play_config
    ADD COLUMN period_max_bet DECIMAL(18,2) NOT NULL DEFAULT 200000.00 COMMENT '单期累计限红';

-- 会员表增加测试账号标记
ALTER TABLE member_user
    ADD COLUMN is_test TINYINT NOT NULL DEFAULT 0 COMMENT '是否测试账号：0正式 1测试';

-- 新增菜单 42（运营管理下的首页Banner）及按钮权限 127、128
INSERT INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(42, 29, '首页Banner', '/ops/banners', 'ops/banners/index', 'Picture', 'ops:banner:list', 2, 4, 1, '2026-12-22 00:00:00'),
(127, 42, '保存Banner', '', '', '', 'ops:banner:save', 3, 1, 1, '2026-12-22 00:00:00'),
(128, 6, '切换测试标记', '', '', '', 'member:test:flag', 3, 1, 1, '2026-12-22 00:00:00');

INSERT INTO sys_role_menu (role_id, menu_id) VALUES
(1, 42),
(1, 127),
(1, 128);
