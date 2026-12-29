-- V23: 消息网关与一次性 OTP 验证码扩展
-- 规范：utf8mb4 / utf8mb4_0900_ai_ci，时间 DATETIME

ALTER TABLE sys_notify_log ADD COLUMN channel_id BIGINT NULL COMMENT '关联通道ID';
ALTER TABLE sys_notify_log ADD COLUMN biz_type VARCHAR(32) NOT NULL DEFAULT 'TEST' COMMENT '业务类型(TEST/OTP_REGISTER/OTP_FORGET_PWD/OTP_BIND_CONTACT/OTP_BIND_CARD/GENERAL)';
ALTER TABLE sys_notify_log ADD COLUMN provider_msg_id VARCHAR(128) NULL COMMENT '三方通道消息ID';
ALTER TABLE sys_notify_log ADD COLUMN error_msg VARCHAR(500) NULL COMMENT '失败原因';

ALTER TABLE sys_notify_log ADD INDEX idx_notify_log_biz (biz_type, id);
