---
spec_id: 2026-12-25-27-game-gateway
status: Implemented
risk_triggers: [money, security, concurrency]
tech_stack: [spring-cloud, mysql, redis, vue3-web, vue3-h5]
depends_on: [2026-12-22-13-game-config-align]
replaces:
replaced_by:
related_bugs: []
---

# 三方游戏真实网关（Seamless/Transfer）、幂等流水与故障告警 Spec

## 状态

- [x] spec 已确认
- [x] 执行完成
- [x] 收口审查通过
- [x] 已归档

## §1 需求与业务规则

| # | 类别 | 规则 | 来源 |
|---|---|---|---|
| R1 | 厂商网关 SPI | 定义 `ThirdGameProviderAdapter` 与 `ThirdGameProviderRegistry`，支持 `GameSimProviderAdapter` 与 `StandardSeamlessProviderAdapter`（`SEAMLESS`/`TRANSFER` 钱包模式、HMAC 回调验签与厂商 IP 白名单） | 三方游戏真实接入 |
| R2 | 幂等流水与目录扩展 | `V25__init_game_gateway.sql` 扩展 `game_provider`（钱包模式/密钥/IP白名单）、`game_third_catalog`（`external_game_id`/`support_demo`/`device_type`）、`game_third_round`，新增 `game_third_tx`（唯一键 `uk_provider_tx(provider_code, external_tx_id)` 保证扣款/派奖/撤单幂等） | 账务幂等基线 |
| R3 | 故障告警日志 | 新增 `third_api_error_log` 表与后台菜单 `/game/third-error-logs`（`menu_id=68`, `game:errorlog:list`），记录出站/入站三方 API 异常报文、耗时与 TraceId | 运维告警 |

## §7 任务拆解

| 任务 | 产物 | 可写范围 | 并发组 |
|---|---|---|---|
| T1 后端 | `V25__init_game_gateway.sql`、`ThirdGameProviderAdapter`/`Registry`、`GameSeamlessCallbackService` 与 `Spec27GameGatewayIntegrationTest` | `backend/**` | A |
| T2 B端 | 厂商网关密钥配置与 `/game/third-error-logs` 故障日志视图 | `admin-web/**` | A |
| T3 H5端 | `GamePlayPage.vue` 适配真实启动链接与试玩模式 | `h5-web/**` | A |
| T4 收口 | 归档 Spec 27 并更新 `INDEX.md` | `docs/dev-spec/**` | B |
