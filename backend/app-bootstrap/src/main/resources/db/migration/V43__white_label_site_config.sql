-- Spec 48: 白标多客户全后台可配置化 Phase 1
-- 新增 brand / currency / theme / feature 四组 sys_config 参数及「站点配置中心」菜单权限

INSERT IGNORE INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time) VALUES
-- 1. 品牌视觉与动态 PWA
('site_brand_tagline', '品牌标语', '尊享娱乐平台', 'brand', 'C端首页与落地页副标题标语', CURRENT_TIMESTAMP),
('site_logo_url', '站点 Logo URL', '', 'brand', '留空则展示默认皇冠徽标', CURRENT_TIMESTAMP),
('site_favicon_url', '站点 Favicon URL', '/icons/icon-192.png', 'brand', '浏览器标签页图标，支持 png/ico', CURRENT_TIMESTAMP),
('site_copyright', '版权声明', '© 2026 Game Next. All Rights Reserved.', 'brand', '页脚版权信息', CURRENT_TIMESTAMP),
('pwa_app_name', 'PWA 应用全称', 'Game Next', 'brand', '安装到桌面时的完整应用名称', CURRENT_TIMESTAMP),
('pwa_short_name', 'PWA 应用短名', 'GameNext', 'brand', '桌面图标下方展示的短名称', CURRENT_TIMESTAMP),
('pwa_theme_color', 'PWA 主题色', '#08090c', 'brand', '状态栏与浏览器顶栏主题色（Hex）', CURRENT_TIMESTAMP),
('pwa_bg_color', 'PWA 启动背景色', '#08090c', 'brand', '启动画面背景色（Hex）', CURRENT_TIMESTAMP),
('pwa_icon_192_url', 'PWA 192px 图标', '/icons/icon-192.png', 'brand', '192x192 PNG 图标地址', CURRENT_TIMESTAMP),
('pwa_icon_512_url', 'PWA 512px 图标', '/icons/icon-512.png', 'brand', '512x512 PNG 图标地址', CURRENT_TIMESTAMP),

-- 2. 全球币种与快捷筹码
('site_currency_code', '站点币种代码', 'CNY', 'currency', 'ISO 币种代码，如 CNY/INR/BRL/VND/USD/USDT', CURRENT_TIMESTAMP),
('site_currency_symbol', '站点币种符号', '¥', 'currency', '如 ¥/₹/R$/₫/฿/₱/$', CURRENT_TIMESTAMP),
('site_currency_decimals', '币种小数位数', '2', 'currency', '允许 0~2 位小数', CURRENT_TIMESTAMP),
('site_currency_position', '币种符号位置', 'PREFIX', 'currency', 'PREFIX 前缀或 SUFFIX 后缀', CURRENT_TIMESTAMP),
('site_quick_recharge_amounts', '充值快捷筹码', '100,500,1000,5000,10000', 'currency', '英文逗号分隔的数字列表', CURRENT_TIMESTAMP),
('site_quick_bet_amounts', '投注快捷筹码', '1,10,100,1000', 'currency', '英文逗号分隔的数字列表', CURRENT_TIMESTAMP),

-- 3. C端皮肤与主题
('site_theme_preset', 'C端预设皮肤', 'black-gold', 'theme', '可选: black-gold / emerald-light / royal-blue / crimson-vip', CURRENT_TIMESTAMP),
('site_theme_tokens_json', '自定义主题覆写JSON', '{}', 'theme', '支持 primaryColor / accentColor / cardRadius', CURRENT_TIMESTAMP),

-- 4. 核心功能开关矩阵
('site_feature_flags_json', '站点功能开关矩阵JSON', '{"enableLottery":true,"enableThirdGames":true,"enableSafe":true,"enableMall":true,"enableChampionship":true,"enableAgentApply":true,"enablePwaBanner":true,"enableLiveChat":true,"registerMode":"ALL","requireInviteCode":false,"enabledWithdrawTypes":["BANK_CARD","UPI","PIX","USDT_TRC20"]}', 'feature', '前后端双端拦截生效的功能开关与注册/提现策略', CURRENT_TIMESTAMP);

-- 5. 新增「站点配置中心」菜单与保存按钮权限（系统管理 parent_id=2）
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(83, 2, '站点配置中心', '/system/site-config', 'system/SiteConfigCenterView', 'Setting', 'system:site-config:view', 2, 0, 1, '2026-12-30 00:00:00'),
(165, 83, '保存站点白标配置', '', '', '', 'system:site-config:edit', 3, 1, 1, '2026-12-30 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES (1, 83), (1, 165);
