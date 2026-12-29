-- Spec 46: 多域名防封池与渠道 APK 下载分包表

-- 1. 多域名防封池表
CREATE TABLE IF NOT EXISTS ops_domain_pool (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    domain_url VARCHAR(255) NOT NULL COMMENT '域名地址',
    domain_type VARCHAR(32) NOT NULL DEFAULT 'H5_MAIN' COMMENT '类型：H5_MAIN/LANDING/DOWNLOAD/API',
    channel_code VARCHAR(64) NOT NULL DEFAULT '' COMMENT '关联推广渠道(空为通用)',
    status VARCHAR(20) NOT NULL DEFAULT 'STANDBY' COMMENT '状态：ACTIVE/STANDBY/BLOCKED',
    is_primary TINYINT NOT NULL DEFAULT 0 COMMENT '是否主域名：1是 0否',
    last_check_time DATETIME NULL COMMENT '最近健康检测时间(UTC)',
    last_check_ok TINYINT NULL COMMENT '最近检测结果：1正常 0异常',
    remark VARCHAR(255) NOT NULL DEFAULT '' COMMENT '备注',
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间(UTC)',
    PRIMARY KEY (id),
    UNIQUE KEY uk_domain_url (domain_url),
    KEY idx_domain_type_status (domain_type, status, is_primary)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='多域名防封池表';

INSERT INTO ops_domain_pool (id, domain_url, domain_type, channel_code, status, is_primary, last_check_ok, remark) VALUES
(1, 'https://h5.gamenext.example', 'H5_MAIN', '', 'ACTIVE', 1, 1, '默认主入口域名(演示)'),
(2, 'https://backup.gamenext.example', 'H5_MAIN', '', 'STANDBY', 0, 1, '防封备用入口域名(演示)')
ON DUPLICATE KEY UPDATE
    domain_type = VALUES(domain_type),
    status = VALUES(status),
    is_primary = VALUES(is_primary),
    remark = VALUES(remark);

-- 2. 渠道 APK 下载与分包表
CREATE TABLE IF NOT EXISTS ops_app_download (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    channel_code VARCHAR(64) NOT NULL DEFAULT 'default' COMMENT '渠道编码',
    platform VARCHAR(16) NOT NULL DEFAULT 'ANDROID' COMMENT '平台：ANDROID/IOS/PWA',
    version_name VARCHAR(32) NOT NULL DEFAULT '1.0.0' COMMENT '版本号',
    download_url VARCHAR(512) NOT NULL DEFAULT '' COMMENT '安装包下载地址',
    force_update TINYINT NOT NULL DEFAULT 0 COMMENT '是否强更：1是 0否',
    release_notes VARCHAR(512) NOT NULL DEFAULT '' COMMENT '更新说明',
    download_count BIGINT NOT NULL DEFAULT 0 COMMENT '累计下载次数',
    status TINYINT NOT NULL DEFAULT 1 COMMENT '状态：1启用 0停用',
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_app_dl_channel_platform (channel_code, platform, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='渠道APK下载与分包表';

INSERT INTO ops_app_download (id, channel_code, platform, version_name, download_url, force_update, release_notes, download_count, status) VALUES
(1, 'default', 'ANDROID', '1.0.0', 'https://cdn.gamenext.example/apk/gamenext-default-v1.0.0.apk', 0, '正式首发版本，极速畅玩五大彩种与20+三方场馆。', 0, 1)
ON DUPLICATE KEY UPDATE
    version_name = VALUES(version_name),
    release_notes = VALUES(release_notes),
    status = VALUES(status);

-- 3. 菜单与按钮权限
INSERT IGNORE INTO sys_menu (id, parent_id, menu_name, path, component, icon, permission, menu_type, sort_order, visible, create_time) VALUES
(81, 29, '域名池与APK分包', '/ops/promotion-hub', 'ops/PromotionHubView', 'Link', 'ops:promo:list', 2, 10, 1, '2026-12-29 00:00:00'),
(163, 81, '管理域名池与分包', '', '', '', 'ops:promo:save', 3, 1, 1, '2026-12-29 00:00:00');

INSERT IGNORE INTO sys_role_menu (role_id, menu_id) VALUES (1, 81), (1, 163);
