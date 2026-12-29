-- ============================================================================
-- game-next 生产环境上线前基线清洗脚本 (prod-cleanup.sql)
-- 适用迁移版本：V1 ~ V41
-- 说明：请在正式对外开放流量前，备份数据库后按需执行本脚本。
-- ============================================================================

START TRANSACTION;

-- 1. 停用预置测试口令红包（GAMENEXT88）
UPDATE act_gift_code
SET status = 0
WHERE code = 'GAMENEXT88';

-- 2. 停用 Mock 消息通知通道（SMS / EMAIL / TG_BOT Mock 通道）
UPDATE sys_notify_channel
SET status = 0,
    updated_at = UTC_TIMESTAMP()
WHERE channel_name LIKE '%Mock%'
   OR endpoint_config LIKE '%mock%';

-- 3. 停用 MOCK 支付网关及预置演示收款通道
UPDATE finance_pay_channel
SET status = 0,
    update_time = UTC_TIMESTAMP()
WHERE gateway_code = 'MOCK'
   OR account_no IN (
       '6222020012345678',
       'T9yD14Nj9j7xAB4dbGeiX9h8unkKHxuWwb',
       'FAST-PAY-MCH-001'
   );

-- 4. 停用内置模拟游戏厂商（GAME_SIM）及其游戏目录
UPDATE game_provider
SET status = 0,
    update_time = UTC_TIMESTAMP()
WHERE provider_code = 'GAME_SIM';

UPDATE game_third_catalog
SET status = 0
WHERE provider_code = 'GAME_SIM';

-- 5. 停用演示/测试推广渠道（domain_url 含 .demo 或测试渠道编码）
UPDATE ops_channel
SET status = 0,
    updated_at = UTC_TIMESTAMP()
WHERE domain_url LIKE '%.demo%'
   OR channel_code IN ('fb_ad_01');

-- 6. 冻结标记为测试账号的会员（避免直接 DELETE 破坏外键/审计一致性）
UPDATE member_user
SET status = 0,
    update_time = UTC_TIMESTAMP()
WHERE is_test = 1;

-- 7. 停用 V40 演示域名池与演示 APK 分包记录（避免生产环境误指向 .example 域名）
UPDATE ops_domain_pool
SET status = 'BLOCKED',
    is_primary = 0
WHERE domain_url LIKE '%.gamenext.example%';

UPDATE ops_app_download
SET status = 0
WHERE download_url LIKE '%.gamenext.example%';

COMMIT;

-- ============================================================================
-- 【人工核对与可选清理提示】以下操作涉及测试流水删除或安全策略，请确认后手动执行：
-- ============================================================================
-- A. 核对并清理测试会员及联调流水（仅在全新上线、无真实玩家数据时执行）：
--    1) 查看测试账号：SELECT id, account, nickname FROM member_user WHERE is_test = 1;
--    2) 清理测试通知日志：DELETE FROM sys_notify_log WHERE biz_type = 'TEST';
--    3) 清理联调期三方回调日志：TRUNCATE TABLE finance_gateway_notify_log;
--    4) 清理联调期三方游戏故障日志：TRUNCATE TABLE third_api_error_log;
--    5) 若需清空联调注单与钱包流水，请先核对 finance_recharge_order /
--       finance_withdraw_order / game_third_tx / wallet_ledger 后再归档删除。
--
-- B. 管理员强密码与安全加固必做清单：
--    1) 立即登录管理后台或通过接口修改默认超级管理员（admin）初始密码为 >=12 位强密码；
--    2) 在【系统管理 -> 系统参数】或【管理员管理】开启全局 Google 2FA 强制校验（admin_google_auth_enabled = true），
--       并确保所有管理员完成 TOTP 绑定；
--    3) 在【系统管理 -> IP 白名单】配置运维/办公固定出口 IP（status = 1），
--       启用后所有 /api/v1/admin/** 请求将强制校验来源 IP。
-- ============================================================================
