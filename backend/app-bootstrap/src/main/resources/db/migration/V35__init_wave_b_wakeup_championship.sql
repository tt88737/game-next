-- Spec 38 (Wave B): 沉默会员唤醒、首充负盈利兜底配置与锦标赛阶梯热场

-- 1. 首充当日净负盈利兜底参数
INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark) VALUES
('first_recharge_loss_back_enabled', '首充净负盈利兜底开关', '1', 'activity', '1启用 0停用'),
('first_recharge_loss_back_rate', '首充净负盈利赔付比例', '0.10', 'activity', '首充当日净亏损赔付体验金比例'),
('first_recharge_loss_back_max', '首充兜底单人封顶金额', '188.00', 'activity', '单人最高赔付体验金')
ON DUPLICATE KEY UPDATE
    config_name = VALUES(config_name),
    config_value = VALUES(config_value),
    config_group = VALUES(config_group),
    remark = VALUES(remark);

-- 2. 锦标赛扩展多档奖励阶梯与热场陪跑开关
ALTER TABLE act_championship
    ADD COLUMN reward_tiers_json VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '名次奖励比例阶梯JSON';

ALTER TABLE act_championship
    ADD COLUMN fill_virtual_bots TINYINT NOT NULL DEFAULT 1 COMMENT '冷启动热场陪跑：1开启 0关闭';
