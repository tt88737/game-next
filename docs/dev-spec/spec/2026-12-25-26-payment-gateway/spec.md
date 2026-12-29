---
spec_id: 2026-12-25-26-payment-gateway
status: Implemented
risk_triggers: [money, security, concurrency]
tech_stack: [spring-cloud, mysql, redis, vue3-web, vue3-h5]
depends_on: [2026-12-25-23-finance-risk-monitoring]
replaces:
replaced_by:
related_bugs: []
---

# 真实支付与代付网关 SPI、签名验签与回调审计 Spec

## 状态

- [x] spec 已确认
- [x] 执行完成
- [x] 收口审查通过
- [x] 已归档

## §1 需求与业务规则

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 支付网关 SPI | 定义 `PaymentGatewayAdapter` 与 `PaymentGatewayRouter`，内置 `MockPaymentGatewayAdapter` 与 `StandardHmacPaymentGatewayAdapter`（支持 HMAC 签名、时间戳防重放与 IP 白名单校验），通过 `gateway_code`（`OFFLINE`/`MOCK`/`HMAC_STANDARD`）动态路由 | 三方支付对接 |
| R2 | 充提表与回调日志 | `V24__init_payment_gateway.sql` 扩展 `finance_pay_channel`（网关配置/费率/限额/IP白名单）、`finance_recharge_order`（拉起方式/收银台URL/回调状态）、`finance_withdraw_order`（代付流水/状态），并新增 `finance_gateway_notify_log` 回调审计表 | 资金对账与审计 |
| R3 | 幂等与金额校验 | `FinanceGatewayNotifyService` 处理充值/代付异步回调，严格校验签名、来源 IP 与订单金额一致性，重复回调幂等返回成功不重复入账，失败写入 `verify_status` 与 `error_msg` | 资金安全基线 |
| R4 | 后台对账视图 | 新增 `/finance/notify-logs`（`finance/notify-logs/index.vue`）展示支付/代付三方异步回调原始报文、验签状态与处理结果 | 财务排障 |

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 并发组 |
|---|---|---|---|
| T1 后端 | `V24__init_payment_gateway.sql`、`PaymentGatewayAdapter`/`Router`、`FinanceGatewayNotifyService` 与 `Spec26PaymentGatewayIntegrationTest` | `backend/**` | A |
| T2 B端 | 支付通道网关配置字段与 `/finance/notify-logs` 回调日志页面 | `admin-web/**` | A |
| T3 H5端 | `RechargePage.vue` 支持 `REDIRECT`/`QRCODE` 三方收银台拉起 | `h5-web/**` | A |
| T4 收口 | 归档 Spec 26 并更新 `INDEX.md` | `docs/dev-spec/**` | B |
