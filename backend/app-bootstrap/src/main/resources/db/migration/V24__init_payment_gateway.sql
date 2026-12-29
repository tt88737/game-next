-- V24: 支付网关 SPI 扩展、三方充值/代付字段与回调日志表

-- 1. 扩展 finance_pay_channel
ALTER TABLE finance_pay_channel ADD COLUMN biz_scene VARCHAR(16) NOT NULL DEFAULT 'RECHARGE' COMMENT '业务场景：RECHARGE/WITHDRAW/BOTH';
ALTER TABLE finance_pay_channel ADD COLUMN gateway_code VARCHAR(32) NOT NULL DEFAULT 'OFFLINE' COMMENT '网关适配器编码：OFFLINE/MOCK/HMAC_STANDARD';
ALTER TABLE finance_pay_channel ADD COLUMN currency VARCHAR(16) NOT NULL DEFAULT 'CNY' COMMENT '币种：CNY/USDT';
ALTER TABLE finance_pay_channel ADD COLUMN merchant_id VARCHAR(64) NOT NULL DEFAULT '' COMMENT '商户号';
ALTER TABLE finance_pay_channel ADD COLUMN api_base_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT '网关API地址';
ALTER TABLE finance_pay_channel ADD COLUMN gateway_config_json TEXT NULL COMMENT '网关配置JSON（含密钥）';
ALTER TABLE finance_pay_channel ADD COLUMN notify_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT '异步回调地址';
ALTER TABLE finance_pay_channel ADD COLUMN return_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT '同步回跳地址';
ALTER TABLE finance_pay_channel ADD COLUMN ip_whitelist VARCHAR(512) NOT NULL DEFAULT '' COMMENT '回调IP白名单(逗号分隔)';
ALTER TABLE finance_pay_channel ADD COLUMN fee_rate DECIMAL(8,4) NOT NULL DEFAULT 0.0000 COMMENT '通道费率';
ALTER TABLE finance_pay_channel ADD COLUMN fixed_fee DECIMAL(18,4) NOT NULL DEFAULT 0.0000 COMMENT '单笔固定手续费';
ALTER TABLE finance_pay_channel ADD COLUMN daily_limit DECIMAL(18,2) NOT NULL DEFAULT 0.00 COMMENT '日累计限额(0不限制)';

-- 2. 扩展 finance_recharge_order
ALTER TABLE finance_recharge_order ADD COLUMN channel_id BIGINT NULL COMMENT '支付通道ID';
ALTER TABLE finance_recharge_order ADD COLUMN channel_code VARCHAR(32) NOT NULL DEFAULT '' COMMENT '支付通道编码';
ALTER TABLE finance_recharge_order ADD COLUMN pay_amount DECIMAL(18,4) NULL COMMENT '实际支付金额';
ALTER TABLE finance_recharge_order ADD COLUMN bonus_amount DECIMAL(18,4) NOT NULL DEFAULT 0.0000 COMMENT '通道赠送金额';
ALTER TABLE finance_recharge_order ADD COLUMN fee_amount DECIMAL(18,4) NOT NULL DEFAULT 0.0000 COMMENT '通道手续费';
ALTER TABLE finance_recharge_order ADD COLUMN third_party_order_no VARCHAR(64) NULL COMMENT '三方网关流水号';
ALTER TABLE finance_recharge_order ADD COLUMN pay_action_type VARCHAR(16) NOT NULL DEFAULT 'OFFLINE' COMMENT '拉起方式：OFFLINE/REDIRECT/QRCODE';
ALTER TABLE finance_recharge_order ADD COLUMN pay_url VARCHAR(512) NOT NULL DEFAULT '' COMMENT '收银台跳转URL或二维码内容';
ALTER TABLE finance_recharge_order ADD COLUMN pay_payload_json TEXT NULL COMMENT '三方收银台附加参数JSON';
ALTER TABLE finance_recharge_order ADD COLUMN expire_time DATETIME NULL COMMENT '订单过期时间(UTC)';
ALTER TABLE finance_recharge_order ADD COLUMN paid_time DATETIME NULL COMMENT '三方支付完成时间(UTC)';
ALTER TABLE finance_recharge_order ADD COLUMN notify_status VARCHAR(16) NOT NULL DEFAULT 'NONE' COMMENT '回调状态：NONE/SUCCESS/FAILED';
ALTER TABLE finance_recharge_order ADD COLUMN client_ip VARCHAR(64) NOT NULL DEFAULT '' COMMENT '下单客户端IP';
CREATE INDEX idx_recharge_third_no ON finance_recharge_order (channel_code, third_party_order_no);

-- 3. 扩展 finance_withdraw_order
ALTER TABLE finance_withdraw_order ADD COLUMN channel_id BIGINT NULL COMMENT '代付通道ID';
ALTER TABLE finance_withdraw_order ADD COLUMN channel_code VARCHAR(32) NOT NULL DEFAULT '' COMMENT '代付通道编码';
ALTER TABLE finance_withdraw_order ADD COLUMN third_party_order_no VARCHAR(64) NULL COMMENT '三方代付流水号';
ALTER TABLE finance_withdraw_order ADD COLUMN payout_status VARCHAR(16) NOT NULL DEFAULT 'NONE' COMMENT '代付状态：NONE/PROCESSING/SUCCESS/FAILED';
ALTER TABLE finance_withdraw_order ADD COLUMN payout_error_msg VARCHAR(255) NOT NULL DEFAULT '' COMMENT '代付失败原因';
ALTER TABLE finance_withdraw_order ADD COLUMN paid_time DATETIME NULL COMMENT '代付完成时间(UTC)';
CREATE INDEX idx_withdraw_third_no ON finance_withdraw_order (channel_code, third_party_order_no);

-- 4. 新增三方回调审计日志表
CREATE TABLE IF NOT EXISTS finance_gateway_notify_log (
    id BIGINT NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    notify_id VARCHAR(64) NOT NULL DEFAULT '' COMMENT '三方通知ID/请求TraceId',
    biz_type VARCHAR(16) NOT NULL COMMENT '业务类型：RECHARGE/WITHDRAW',
    channel_code VARCHAR(32) NOT NULL COMMENT '通道编码',
    order_no VARCHAR(64) NOT NULL DEFAULT '' COMMENT '平台订单号',
    third_party_order_no VARCHAR(64) NOT NULL DEFAULT '' COMMENT '三方流水号',
    client_ip VARCHAR(64) NOT NULL DEFAULT '' COMMENT '来源IP',
    request_headers TEXT NULL COMMENT '脱敏请求头',
    request_body TEXT NULL COMMENT '原始回调报文',
    verify_status TINYINT NOT NULL DEFAULT 0 COMMENT '验签状态：0待验 1通过 2失败 3重复通知 4金额不符',
    process_status TINYINT NOT NULL DEFAULT 0 COMMENT '处理状态：0未处理 1成功 2失败',
    error_msg VARCHAR(500) NOT NULL DEFAULT '' COMMENT '错误信息',
    response_body VARCHAR(255) NOT NULL DEFAULT '' COMMENT '响应报文',
    create_time DATETIME NOT NULL COMMENT '创建时间(UTC)',
    update_time DATETIME NOT NULL COMMENT '更新时间(UTC)',
    PRIMARY KEY (id),
    KEY idx_notify_order_no (order_no),
    KEY idx_notify_third_no (third_party_order_no),
    KEY idx_notify_channel_time (channel_code, create_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='支付网关异步回调审计日志表';
