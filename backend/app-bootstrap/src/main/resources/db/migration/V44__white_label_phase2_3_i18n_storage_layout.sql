-- Spec 49 & 50: 白标多客户全后台可配置化 Phase 2 & 3
-- 扩展 sys_i18n_message 多语种 JSON 列，新增 locale / storage / layout 三组默认参数

ALTER TABLE sys_config
    MODIFY COLUMN config_value VARCHAR(2048) NOT NULL DEFAULT '';

ALTER TABLE sys_i18n_message
    ADD COLUMN translations_json TEXT NULL COMMENT '扩展语种翻译JSON，如 {"pt-BR":"...","vi-VN":"..."}';

INSERT IGNORE INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time) VALUES
-- 1. 地区、语言与预览基准地址
('site_default_lang', '站点默认语言', 'zh-CN', 'locale', '必须在 site_enabled_langs 列表中', CURRENT_TIMESTAMP),
('site_enabled_langs', '站点启用语言列表', 'zh-CN,en-US', 'locale', '英文逗号分隔，如 zh-CN,en-US,pt-BR,vi-VN,hi-IN', CURRENT_TIMESTAMP),
('site_timezone', '站点展示时区', 'Asia/Shanghai', 'locale', '标准 IANA 时区 ID，如 Asia/Kolkata', CURRENT_TIMESTAMP),
('site_h5_base_url', 'H5 预览基准域名', '', 'locale', '如 https://h5.example.com，留空时后台回退本地地址', CURRENT_TIMESTAMP),

-- 2. 对象存储配置（Local / S3 兼容：R2 / AWS S3 / MinIO / 阿里云 OSS）
('storage_provider', '文件存储模式', 'LOCAL', 'storage', '可选 LOCAL 或 S3', CURRENT_TIMESTAMP),
('storage_s3_endpoint', 'S3 兼容端点', '', 'storage', '如 https://<account>.r2.cloudflarestorage.com', CURRENT_TIMESTAMP),
('storage_s3_bucket', 'S3 存储桶名称', '', 'storage', 'Bucket 名称', CURRENT_TIMESTAMP),
('storage_s3_region', 'S3 区域', 'auto', 'storage', '如 auto / us-east-1 / ap-southeast-1', CURRENT_TIMESTAMP),
('storage_s3_access_key', 'S3 Access Key', '', 'storage', '访问密钥 ID', CURRENT_TIMESTAMP),
('storage_s3_secret_key', 'S3 Secret Key', '', 'storage', '访问密钥 Secret（后台脱敏回显）', CURRENT_TIMESTAMP),
('storage_cdn_base_url', 'CDN 对外访问域名', '', 'storage', '如 https://cdn.example.com', CURRENT_TIMESTAMP),

-- 3. C 端首页积木式楼层布局
('site_home_layout_json', 'C端首页楼层布局JSON', '[{"key":"banner","title":"轮播图","visible":true,"sortOrder":1},{"key":"notice","title":"跑马灯公告","visible":true,"sortOrder":2},{"key":"jackpot","title":"实时累计奖池","visible":true,"sortOrder":3},{"key":"wallet","title":"资产余额卡","visible":true,"sortOrder":4},{"key":"quickGrid","title":"首充特惠与快捷入口","visible":true,"sortOrder":5},{"key":"lottery","title":"自研极速彩票","visible":true,"sortOrder":6},{"key":"thirdGames","title":"三方热门游戏","visible":true,"sortOrder":7},{"key":"partners","title":"合作品牌徽标","visible":true,"sortOrder":8}]', 'layout', '控制首页 8 个楼层的显隐与排序', CURRENT_TIMESTAMP);
