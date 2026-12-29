-- Phase C+D：代理团队深度运营与站点国际化收口
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，时间 DATETIME

-- 1. 推广分享海报配置表
CREATE TABLE IF NOT EXISTS ops_share_poster (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    title VARCHAR(100) NOT NULL COMMENT '海报标题',
    image_url VARCHAR(500) NOT NULL COMMENT '图片地址',
    subtitle VARCHAR(200) NOT NULL DEFAULT '' COMMENT '副标题',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序(越小越靠前)',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_poster_status_sort (status, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='推广分享海报配置表';

INSERT INTO ops_share_poster (id, title, image_url, subtitle, sort_order, status, created_at, updated_at)
SELECT 1, '高返佣邀请海报', '/assets/posters/agent-rebate.png', '邀请好友畅玩，最高享 6 级代理返佣', 1, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'
WHERE NOT EXISTS (SELECT 1 FROM ops_share_poster WHERE id = 1);

INSERT INTO ops_share_poster (id, title, image_url, subtitle, sort_order, status, created_at, updated_at)
SELECT 2, 'VIP专属晋级海报', '/assets/posters/vip-upgrade.png', '尊享 VIP 晋级礼金与周月福利', 2, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'
WHERE NOT EXISTS (SELECT 1 FROM ops_share_poster WHERE id = 2);

-- 2. 国际区号与语言配置表
CREATE TABLE IF NOT EXISTS sys_area_code (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    country_name VARCHAR(64) NOT NULL COMMENT '国家/地区名称',
    dial_code VARCHAR(16) NOT NULL COMMENT '国际区号(如+86)',
    lang_code VARCHAR(16) NOT NULL DEFAULT 'en-US' COMMENT '默认语言编码',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序(越小越靠前)',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_area_dial_code (dial_code),
    KEY idx_area_status_sort (status, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='国际区号与语言配置表';

INSERT IGNORE INTO sys_area_code (country_name, dial_code, lang_code, sort_order, status, created_at, updated_at) VALUES
('中国', '+86', 'zh-CN', 1, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'),
('印度', '+91', 'en-US', 2, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'),
('美国', '+1', 'en-US', 3, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'),
('菲律宾', '+63', 'en-US', 4, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00'),
('巴西', '+55', 'en-US', 5, 1, '2026-12-22 00:00:00', '2026-12-22 00:00:00');

-- 3. 系统参数补充（绑卡送礼与老会员回归）
INSERT IGNORE INTO sys_config (config_key, config_name, config_value, config_group, remark) VALUES
('bind_card_bonus', '绑卡送礼金额', '8.00', 'activity', '会员首次绑定提现账户可领取的礼金金额'),
('old_member_return_days', '老会员回归未登录天数', '7', 'activity', '老会员回归活动要求距上次活跃/注册的最小天数'),
('old_member_return_bonus', '老会员回归礼金', '18.00', 'activity', '老会员回归活动单次领取礼金金额');

-- 4. 后台菜单与按钮权限
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(46, 29, '推广海报', '/ops/posters', 'ops/PostersView', 'Picture', 'ops:poster:list', 2, 5, 1, '2026-12-22 00:00:00'),
(132, 46, '保存海报', '', '', '', 'ops:poster:save', 3, 1, 1, '2026-12-22 00:00:00'),
(47, 1, '区号配置', '/system/area-codes', 'system/AreaCodesView', 'Location', 'system:areacode:list', 2, 6, 1, '2026-12-22 00:00:00'),
(133, 47, '保存区号', '', '', '', 'system:areacode:save', 3, 1, 1, '2026-12-22 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES
(1, 46),
(1, 132),
(1, 47),
(1, 133);
