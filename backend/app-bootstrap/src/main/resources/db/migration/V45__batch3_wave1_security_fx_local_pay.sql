-- V45: Batch 3 Wave 1 - 安装礼风控、动态USDT汇率、本地支付账户字段
-- 兼容 MySQL 8.0 与 H2 2.x（时间统一使用 CURRENT_TIMESTAMP）

-- 1. sys_config 幂等预置配置项
INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'site_usdt_exchange_rate', 'USDT兑换本位币参考汇率', '7.25', 'currency', '1 USDT 等于多少站点本位币，范围 0.0001~1000000', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'site_usdt_exchange_rate');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'site_usdt_rate_updated_at', 'USDT汇率最后更新时间', '', 'currency', 'UTC ISO-8601 时间戳，后台修改汇率时自动更新', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'site_usdt_rate_updated_at');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'app_install_bonus_require_client_mode', '安装礼是否强制校验独立客户端环境', '1', 'activity', '1-仅限PWA/Capacitor独立客户端领取，0-放行普通浏览器(仅限联调)', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'app_install_bonus_require_client_mode');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'app_install_bonus_require_first_recharge', '安装礼是否要求完成首充', '0', 'activity', '1-须累计首充审核通过后方可领取，0-不限制', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'app_install_bonus_require_first_recharge');

-- 2. member_bank_card 扩展本地支付专属字段（逐列 ADD，兼容 MySQL 8 与 H2）
ALTER TABLE member_bank_card ADD COLUMN pix_key_type VARCHAR(24) NULL;
ALTER TABLE member_bank_card ADD COLUMN tax_id VARCHAR(32) NULL;
ALTER TABLE member_bank_card ADD COLUMN wallet_account VARCHAR(128) NULL;

-- 3. act_reward_claim 扩展防刷风控留痕字段与索引
ALTER TABLE act_reward_claim ADD COLUMN device_fp VARCHAR(128) NULL;
ALTER TABLE act_reward_claim ADD COLUMN claim_ip VARCHAR(64) NULL;
ALTER TABLE act_reward_claim ADD COLUMN device_unique_key VARCHAR(160) NULL;

CREATE INDEX idx_act_claim_device_type ON act_reward_claim (act_type, device_fp);
CREATE INDEX idx_act_claim_ip_type ON act_reward_claim (act_type, claim_ip);
CREATE UNIQUE INDEX uk_act_claim_device_unique ON act_reward_claim (device_unique_key);
