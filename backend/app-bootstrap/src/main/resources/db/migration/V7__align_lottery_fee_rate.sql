-- 对齐彩票抽水比例预置值为 0.02（幂等）
UPDATE sys_config SET config_value = '0.02' WHERE config_key = 'lottery_fee_rate' AND config_value = '0.05';
