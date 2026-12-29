-- Spec 47: 落地页模板引擎与首页合作伙伴徽标表

-- 1. 落地页配置表
CREATE TABLE IF NOT EXISTS ops_landing_page (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    page_code VARCHAR(64) NOT NULL COMMENT '落地页唯一编码(用于 /lp/{pageCode})',
    page_name VARCHAR(64) NOT NULL COMMENT '落地页名称',
    template_type VARCHAR(32) NOT NULL DEFAULT 'APP_STORE_IMITATION' COMMENT '模板类型：APP_STORE_IMITATION/BONUS_CLAIM/VIP_PROMO',
    channel_code VARCHAR(64) NOT NULL DEFAULT 'default' COMMENT '绑定推广渠道码',
    title VARCHAR(128) NOT NULL COMMENT '主标题/应用名',
    subtitle VARCHAR(255) NOT NULL DEFAULT '' COMMENT '副标题/标语',
    app_icon_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT '应用图标URL',
    rating_score DECIMAL(3,1) NOT NULL DEFAULT 4.9 COMMENT '评分',
    download_text VARCHAR(64) NOT NULL DEFAULT '500K+ 下载' COMMENT '下载量文案',
    developer_name VARCHAR(64) NOT NULL DEFAULT 'Game Next Studio' COMMENT '开发者名称',
    screenshots_json VARCHAR(2048) NOT NULL DEFAULT '' COMMENT '截图URL列表JSON',
    reviews_json VARCHAR(2048) NOT NULL DEFAULT '' COMMENT '玩家好评列表JSON',
    cta_text VARCHAR(64) NOT NULL DEFAULT '免费安装 · 立即开玩' COMMENT '主按钮文案',
    target_url VARCHAR(255) NOT NULL DEFAULT '/login?tab=register' COMMENT '点击跳转目标地址',
    pv_count BIGINT NOT NULL DEFAULT 0 COMMENT '累计访问PV',
    click_count BIGINT NOT NULL DEFAULT 0 COMMENT '累计按钮点击数',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_landing_page_code (page_code),
    KEY idx_landing_status (status, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='投放落地页模板配置表';

INSERT INTO ops_landing_page (id, page_code, page_name, template_type, channel_code, title, subtitle, app_icon_url, rating_score, download_text, developer_name, screenshots_json, reviews_json, cta_text, target_url, pv_count, click_count, status) VALUES
(1, 'store-main', '仿应用商店主投放页', 'APP_STORE_IMITATION', 'default', 'Game Next · 黑金娱乐城', '安全合规 · 极速出款 · 20+热门场馆', '/assets/banners/welcome.svg', 4.9, '500K+ 下载', 'Game Next Entertainment', '["/assets/games/aviator.svg","/assets/games/fortune-tiger.svg","/assets/games/mines.svg"]', '[{"user":"陈*明","score":5,"content":"开奖透明流畅，提现几分钟就到账，界面非常高级。","time":"2026-12-26"},{"user":"L**n","score":5,"content":"五大彩种和电子游戏齐全，新人首充福利很给力。","time":"2026-12-27"},{"user":"王*强","score":5,"content":"客服响应快，掉单自助补单也很方便，推荐！","time":"2026-12-28"}]', '免费安装 · 立即注册领礼金', '/login?tab=register&channel=default', 0, 0, 1),
(2, 'bonus-100', '首充100%彩金落地页', 'BONUS_CLAIM', 'default', '新人专享 · 首充即送 100%', '注册即享首充包赔兜底 + 每日签到豪礼', '/assets/banners/welcome.svg', 4.9, '限时福利活动', 'Game Next Official', '["/assets/banners/welcome.svg","/assets/banners/vip-bonus.svg"]', '[{"user":"阿*","score":5,"content":"充100送100真的秒到账，还能领首充包赔！","time":"2026-12-28"}]', '立即注册 · 领取首充礼金', '/login?tab=register&channel=default', 0, 0, 1),
(3, 'vip-blackgold', '黑金尊享VIP品牌页', 'VIP_PROMO', 'default', 'Game Next 尊享黑金俱乐部', 'VIP 0~10 高达 1.00% 实时洗码 · 专属周月俸禄', '/assets/banners/vip-bonus.svg', 5.0, 'VIP 尊享特权', 'Game Next VIP Club', '["/assets/banners/vip-bonus.svg","/assets/games/fortune-ox.svg"]', '[{"user":"VIP8老玩家","score":5,"content":"每周月俸禄和洗码自动到账，专属通道大额出款很稳。","time":"2026-12-27"}]', '加入黑金俱乐部', '/login?tab=register&channel=default', 0, 0, 1)
ON DUPLICATE KEY UPDATE
    page_name = VALUES(page_name),
    template_type = VALUES(template_type),
    title = VALUES(title),
    subtitle = VALUES(subtitle),
    status = VALUES(status);

-- 2. 首页合作伙伴/品牌合规徽标表
CREATE TABLE IF NOT EXISTS ops_site_partner (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    name VARCHAR(64) NOT NULL COMMENT '合作方名称',
    logo_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT 'Logo URL',
    link_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT '跳转链接',
    sort_order INT NOT NULL DEFAULT 0 COMMENT '排序',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_partner_status_sort (status, sort_order)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='首页合作伙伴徽标表';

INSERT INTO ops_site_partner (id, name, logo_url, link_url, sort_order, status) VALUES
(1, 'JILI Games', '/assets/games/mega-fishing.svg', '', 1, 1),
(2, 'Evolution Live', '/assets/games/crash.svg', '', 2, 1),
(3, 'PG Soft', '/assets/games/fortune-tiger.svg', '', 3, 1),
(4, 'USDT TRC20', '/assets/mall/cash-treasure.svg', '', 4, 1)
ON DUPLICATE KEY UPDATE
    name = VALUES(name),
    sort_order = VALUES(sort_order),
    status = VALUES(status);

-- 3. 菜单与按钮权限
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(82, 29, '落地页与站点模板', '/ops/landing-pages', 'ops/LandingPagesView', 'Tickets', 'ops:landing:list', 2, 11, 1, '2026-12-29 00:00:00'),
(164, 82, '管理落地页模板', '', '', '', 'ops:landing:save', 3, 1, 1, '2026-12-29 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES (1, 82), (1, 164);
