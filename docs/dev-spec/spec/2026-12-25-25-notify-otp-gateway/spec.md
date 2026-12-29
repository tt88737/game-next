---
spec_id: 2026-12-25-25-notify-otp-gateway
status: Implemented
risk_triggers: [security, state]
tech_stack: [spring-cloud, mysql, redis, vue3-web, vue3-h5]
depends_on: [2026-12-23-21-p2-channel-notify-reports]
replaces:
replaced_by:
related_bugs: []
---

# 真实消息通知网关与一次性 OTP 验证码闭环 Spec

## 状态

- [x] spec 已确认
- [x] 执行完成
- [x] 收口审查通过
- [x] 已归档

## §1 需求与业务规则

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 多通道真实适配器 | `sys_notify_channel` 接入真实通道适配器 SPI（`NotifyChannelProvider`），支持 `SmsNotifyChannelProvider`（HTTP/SMS 网关）、`EmailNotifyChannelProvider`（SMTP 邮件）与 `TelegramNotifyChannelProvider`（TG Bot API），保留 Mock 降级模式 | 上线真实通道补齐 |
| R2 | 通知流水扩展 | `V23__init_notify_otp_gateway.sql` 扩展 `sys_notify_log`，新增 `channel_id`、`biz_type`（`TEST`/`OTP_REGISTER`/`OTP_FORGET_PWD`/`OTP_BIND_CONTACT`/`OTP_BIND_CARD`/`GENERAL`）、`provider_msg_id`、`error_msg` 及索引 `idx_notify_log_biz` | 通知可观测性 |
| R3 | 一次性 OTP 闭环 | 新增 `OtpService` 与 H5 发送验证码接口，支持注册、找回密码、绑定手机/邮箱、绑定提现卡等场景；验证码基于 Redis 限频防刷并支持 `game-next.otp.enforce` 强制校验开关 | C 端账号安全 |

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 并发组 |
|---|---|---|---|
| T1 后端 | `V23__init_notify_otp_gateway.sql`、`NotifyChannelProvider` 三通道适配器、`OtpService` 与 `Spec25NotifyOtpIntegrationTest` | `backend/**` | A |
| T2 B端 | `/system/notify-channels` 通道真实配置表单与测试发送弹窗 | `admin-web/**` | A |
| T3 H5端 | 注册/找回密码/绑定联系/绑卡页面接入 OTP 发送与倒计时校验 | `h5-web/**` | A |
| T4 收口 | 归档 Spec 25 并更新 `INDEX.md` | `docs/dev-spec/**` | B |
