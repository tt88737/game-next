-- Spec 37 (Wave A): 支付通道熔断与阶梯加赠、商城封面与进行中夺宝

-- 1. 扩展 finance_pay_channel 支持权重、熔断阈值与阶梯加赠
ALTER TABLE finance_pay_channel
    ADD COLUMN weight INT NOT NULL DEFAULT 100 COMMENT '调度权重(1-100)';

ALTER TABLE finance_pay_channel
    ADD COLUMN fail_threshold INT NOT NULL DEFAULT 5 COMMENT '连续失败自动熔断阈值(0不熔断)';

ALTER TABLE finance_pay_channel
    ADD COLUMN consecutive_fails INT NOT NULL DEFAULT 0 COMMENT '当前连续失败次数';

ALTER TABLE finance_pay_channel
    ADD COLUMN circuit_open_until DATETIME NULL COMMENT '熔断恢复时间(UTC)';

ALTER TABLE finance_pay_channel
    ADD COLUMN bonus_tiers_json VARCHAR(1024) NOT NULL DEFAULT '' COMMENT '金额阶梯加赠JSON';

UPDATE finance_pay_channel
SET bonus_tiers_json = '[{"minAmount":500,"bonusRate":0.02},{"minAmount":2000,"bonusRate":0.03}]'
WHERE channel_code = 'USDT_TRC20' AND bonus_tiers_json = '';

-- 2. 修复积分商城封面破图，补充虚拟彩金券与进行中夺宝
UPDATE mall_product SET cover_url = '/assets/mall/keyboard.svg' WHERE id = 1 AND (cover_url = '' OR cover_url LIKE 'http%example%');
UPDATE mall_product SET cover_url = '/assets/mall/cash-treasure.svg' WHERE id = 2 AND (cover_url = '' OR cover_url LIKE 'http%example%');

INSERT IGNORE INTO mall_product (id, kind, title, cover_url, score_cost, stock, prize_cash, task_num, sold_num, status, create_time, update_time) VALUES
(3, 1, '18元通用彩金券', '/assets/mall/bonus-voucher.svg', 180, 999, 18.0000, 0, 0, 0, '2026-12-29 00:00:00', '2026-12-29 00:00:00'),
(4, 2, '100元幸运夺宝（第2期）', '/assets/mall/cash-treasure.svg', 10, 1, 100.0000, 10, 2, 0, '2026-12-29 00:00:00', '2026-12-29 00:00:00');
