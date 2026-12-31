-- V46: Batch 3 Wave 2 (Spec 52) - B端运营提效与 Batch 2 商业闭环收口
-- 兼容 MySQL 8.0 与 H2 2.x（时间统一使用 CURRENT_TIMESTAMP，sys_config 幂等写入）

-- 1. 会员补签卡字段
ALTER TABLE member_user ADD COLUMN makeup_cards INT NOT NULL DEFAULT 0;

-- 2. 补签卡变动流水表（幂等键防止重复赠卡/扣卡）
CREATE TABLE IF NOT EXISTS act_makeup_card_log (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    biz_type VARCHAR(32) NOT NULL,
    biz_key VARCHAR(64) NOT NULL,
    delta INT NOT NULL,
    balance_after INT NOT NULL,
    remark VARCHAR(255) NOT NULL DEFAULT '',
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_makeup_card_biz UNIQUE (user_id, biz_type, biz_key)
);
CREATE INDEX idx_makeup_card_user_time ON act_makeup_card_log (user_id, create_time);

-- 3. 支付通道 1h 成功率巡检、降权恢复与告警防抖字段
ALTER TABLE finance_pay_channel ADD COLUMN success_rate_1h DECIMAL(5,2) NULL;
ALTER TABLE finance_pay_channel ADD COLUMN degraded_from_weight INT NULL;
ALTER TABLE finance_pay_channel ADD COLUMN last_alert_at TIMESTAMP NULL;

-- 4. 提现订单风险标注字段
ALTER TABLE finance_withdraw_order ADD COLUMN risk_status VARCHAR(16) NOT NULL DEFAULT 'NORMAL';
ALTER TABLE finance_withdraw_order ADD COLUMN risk_remark VARCHAR(255) NOT NULL DEFAULT '';

-- 5. sys_config 幂等预置 20 项配置（归属 activity / finance / growth / ops，不冲突白标受保护组）

-- 5.1 首充负盈利兜底（7 项）
INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'first_recharge_loss_back_enabled', '首充负盈利兜底是否启用', '1', 'activity', '1-启用，0-关闭', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'first_recharge_loss_back_enabled');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'first_recharge_loss_back_rate', '首充负盈利兜底返还比例', '0.10', 'activity', '范围 0.01~0.50，按净亏损比例计算', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'first_recharge_loss_back_rate');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'first_recharge_loss_back_max', '首充负盈利兜底单人封顶金额', '188.00', 'activity', '单笔兜底体验金上限', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'first_recharge_loss_back_max');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'first_recharge_loss_back_min_recharge', '首充负盈利兜底最低首充金额', '100.00', 'activity', '低于此首充金额不参与自动兜底', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'first_recharge_loss_back_min_recharge');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'first_recharge_loss_back_min_loss', '首充负盈利兜底最低净亏损门槛', '50.00', 'activity', '首充24h内净亏损达到此值才派发', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'first_recharge_loss_back_min_loss');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'first_recharge_loss_back_turnover_multiplier', '首充负盈利兜底打码倍数', '1.00', 'activity', '派发体验金需完成的流水倍数', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'first_recharge_loss_back_turnover_multiplier');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'first_recharge_loss_back_auto_payout_enabled', '首充负盈利兜底是否自动派发', '1', 'activity', '1-定时任务自动派发，0-仅手动领取/触发', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'first_recharge_loss_back_auto_payout_enabled');

-- 5.2 支付通道 1h 成功率自动熔断（6 项）
INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'pay_channel_circuit_1h_enabled', '支付通道1h熔断巡检是否启用', '1', 'finance', '1-启用，0-关闭', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'pay_channel_circuit_1h_enabled');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'pay_channel_circuit_1h_min_rate', '支付通道1h熔断最低成功率阈值(%)', '60.00', 'finance', '低于此百分比触发降权与熔断', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'pay_channel_circuit_1h_min_rate');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'pay_channel_circuit_1h_min_samples', '支付通道1h熔断最小样本量', '10', 'finance', '1h内订单量低于该值不触发熔断', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'pay_channel_circuit_1h_min_samples');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'pay_channel_circuit_1h_cooldown_minutes', '支付通道1h熔断告警冷却分钟数', '30', 'finance', '冷却期内不重复发送TG告警', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'pay_channel_circuit_1h_cooldown_minutes');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'pay_channel_circuit_tg_alert_enabled', '支付通道熔断TG告警开关', '1', 'finance', '1-启用，0-关闭', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'pay_channel_circuit_tg_alert_enabled');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'pay_channel_circuit_tg_chat_id', '支付通道熔断TG告警群ChatID', '', 'finance', '留空则仅记录日志不外发', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'pay_channel_circuit_tg_chat_id');

-- 5.3 专属导师入口（3 项）
INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'agent_mentor_enabled', '代理专属导师入口是否启用', '0', 'growth', '1-启用，0-关闭', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'agent_mentor_enabled');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'agent_mentor_label', '代理专属导师按钮文案', '专属导师一对一扶持', 'growth', 'H5 推广页导师入口展示文案', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'agent_mentor_label');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'agent_mentor_url', '代理专属导师跳转链接', '', 'growth', '仅允许 https:// / http:// / tg:// 白名单协议', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'agent_mentor_url');

-- 5.4 签到补签卡（3 项）
INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'checkin_makeup_card_min_recharge', '充值赠送补签卡单笔最低金额', '200.00', 'activity', '单笔已审核充值达标赠送1张补签卡', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'checkin_makeup_card_min_recharge');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'checkin_makeup_card_daily_limit', '每日充值赠送补签卡上限', '1', 'activity', '每位会员每天最多获赠张数', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'checkin_makeup_card_daily_limit');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'checkin_makeup_score_cost', '无补签卡时补签扣除积分', '50', 'activity', '优先消耗补签卡，无卡时回退扣除积分', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'checkin_makeup_score_cost');

-- 5.5 管理端实时待办轮询间隔（1 项）
INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'admin_todo_poll_interval_seconds', '管理端待办角标轮询间隔(秒)', '30', 'ops', '前端会钳制在 10~300 秒范围内', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'admin_todo_poll_interval_seconds');
