-- Spec 39 (Wave C): 设备指纹、代理返佣模式与反自刷、补签卡与安装见面礼

-- 1. 登录日志增加设备指纹字段
ALTER TABLE member_login_log
    ADD COLUMN device_fp VARCHAR(64) NOT NULL DEFAULT '' COMMENT '轻量设备指纹Hash';

CREATE INDEX idx_login_device_fp ON member_login_log (device_fp);

-- 2. 系统参数预置：返佣模式、反自刷开关、补签积分、安装见面礼
INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark) VALUES
('rebate_calc_mode', '代理返佣结算模式', 'BET', 'growth', 'BET=按有效投注比例, PROFIT=按团队净负盈利分成'),
('rebate_anti_self_brush', '代理反自刷剔除开关', '1', 'growth', '1=上下级同IP/同设备指纹不计佣, 0=关闭'),
('checkin_makeup_score_cost', '连续签到补签所需积分', '50', 'activity', '积分商城账户扣除该积分完成补签'),
('app_install_bonus_amount', '客户端/PWA安装见面礼', '8.00', 'activity', '首次通过客户端/PWA登录可领一次见面礼')
ON DUPLICATE KEY UPDATE
    config_name = VALUES(config_name),
    config_value = VALUES(config_value),
    config_group = VALUES(config_group),
    remark = VALUES(remark);
