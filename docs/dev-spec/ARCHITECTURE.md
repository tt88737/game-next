# 全景系统架构设计（game-next）

> 截至 2026-12-31（`Spec 01–53` / Flyway `V1–V48` 已全部落地）。本平台采用 **方案 A：统一代码基线 + 一客一库独立容器栈 + 100% 后台白标配置化**，不同客户之间的数据库、Redis、上传文件、回调密钥与域名**物理隔离**。

## 1. 总体拓扑与部署形态

```text
                       ┌──────────────── 宿主机前置网关 (Nginx / Caddy + HTTPS) ────────────────┐
                       │                                                                        │
  C 端浏览器 / PWA ────┤──► h5-web (127.0.0.1:5175) ──┐                                        │
  Android APK (Cap.) ──┤                              ├──► /api/v1/** ──► backend (127.0.0.1:8810)
  管理后台浏览器 ──────┤──► admin-web (127.0.0.1:3335)┘                     ├── MySQL 8.0 (UTC)
                       │                                                    ├── Redis
                       │                                                    └── Local / S3 存储
                       └────────────────────────────────────────────────────────────────────────┘
```

- 宿主机默认仅绑定 `127.0.0.1:` 端口（见 `docker-compose.yml`），防止绕过前置网关直连。
- 每个白标客户通过 `scripts/create-client-site.ps1` / `.sh` 生成独立 `sites/<siteCode>/` 部署包（`.env`、`init-brand.sql`、`nginx-site.conf`），已被 `.gitignore` 忽略。

## 2. 后端 8 模块分层与依赖方向

```text
app-bootstrap (启动装配 / SecurityConfig / 对象存储 SPI / Flyway V1~V48 / 全部测试)
   ├── module-system    (RBAC、白标站点配置、系统参数、多语言、审计回滚、法律协议、补单/工单/落地页)
   ├── module-member    (认证/18+签署、VIP、代理闭包/合伙人、洗码返佣、风控、本地收款账户、RG、KYC)
   ├── module-finance   (钱包账本、充提审核、打码风控、保险箱、28家支付引擎、1h熔断与TG告警)
   ├── module-game      (自研彩票引擎、20家三方游戏 Transfer/Seamless 适配器、风控告警)
   ├── module-activity  (签到/补签卡、安装礼防薅、首充负盈利自动派发、转盘、锦标赛、积分商城)
   └── module-report    (待办角标计数、日报/代理/游戏盈亏/财务专项/Cohort 留存)
            │
            ▼（仅单向依赖）
      platform-common (Result/PageResult、SPI、PublicUrlGuard、CsvExportHelper、AuditSnapshotSanitizer)
```

- **硬约束**：业务模块之间**零直接依赖**，跨领域通信通过 `platform-common` SPI 接口（`MemberQueryApi`、`LegalConsentApi`、`ConfigRollbackHandler`、`MakeupCardApi`、`PermissionQueryApi`）或 Spring 领域事件（如 `RechargeApprovedEvent`）完成。

## 3. 数据库规模与核心领域（`V1`–`V48`，约 102 张表）

| 领域 | 核心表代表 | 关键设计 |
| :--- | :--- | :--- |
| 系统与白标 | `sys_user`/`sys_role`/`sys_menu`/`sys_config`（`VARCHAR(2048)`）/`sys_i18n_message`（`translations_json`）/`sys_audit_log`（前后快照与 `rollback_of_id`）/`sys_legal_document` | 7 组白标配置受 `SiteConfigService` 独占保护；双库（MySQL 8 / H2）兼容迁移 |
| 会员与合规 | `member_user`（含 `makeup_cards`/`kyc_status`）/`member_bank_card`（含 `pix_key_type`/`tax_id`/`wallet_account`）/`member_blacklist`/`member_legal_consent`/`member_responsible_gaming`/`member_kyc_submission` | 证件号仅存掩码与 `SHA-256(KYC_HASH_PEPPER:...)` 哈希，零明文 |
| 财务与支付 | `finance_wallet`/`finance_wallet_ledger`/`finance_recharge_order`/`finance_withdraw_order`（含 `risk_status`）/`finance_pay_channel`（含 1h 成功率与降权留痕） | 余额变动与不可变流水同事务提交；支持 28 家旧版支付商统一协议引擎 |
| 游戏与控盘 | `game_category`/`game_provider`/`game_catalog`/`game_lottery_issue`/`game_lottery_bet`/`game_third_round` | 自研彩票（WinGo/TrxWinGo/5D/K3）+ 20 家三方 Transfer/Seamless 适配器 |
| 活动与增长 | `act_reward_claim`（含 `device_unique_key` 唯一键）/`act_makeup_card_log`/锦标赛/转盘/积分商城/口令红包 | 唯一索引 + `FOR UPDATE` 行锁防并发超发与双花 |
| 运营与报表 | `ops_replenishment_order`/`ops_work_order`/落地页模板/域名池/APK 分包/聚合日报 | 30s 轻量待办轮询计数 + 9 个流式 CSV 导出端点 |

## 4. 核心工程能力与安全不变量

1. **账实一致**：任何余额变更必须伴随 `finance_wallet_ledger` 不可变流水，与业务状态变更同事务原子提交。
2. **统一对象存储 SPI 与 SSRF 防护**：支持 `LOCAL` 与纯 JDK 21 `AWS4-HMAC-SHA256` `S3` 兼容存储；`PublicUrlGuard` 强制 HTTPS、全 DNS 记录校验、拦截私网/CGNAT/IPv6 ULA/变形 IP 且 Fail-Closed；C 端公开接口零暴露 `storage`。
3. **高危配置防误操作与 2FA 加固**：`SITE_CONFIG`/`SYS_CONFIG`/`GAME_PLAY_ODDS`/`PAY_CHANNEL`/`ACTIVITY_FIRST_LOSS` 自动写入脱敏前后快照，超管支持字段级 Diff 与一键回滚（遇到 `"***"`/`"****"` 严禁覆盖真实密钥）；超管/财务未启 2FA 时工作台与个人中心醒目警示。
4. **隐私与安全防线**：`/uploads/kyc/**` 在 `SecurityConfig` 中设为 `denyAll()`，仅允许鉴权流式读图（`Cache-Control: no-store, private` + `nosniff`）；协议统一走 `safeMarkdown.ts` AST 声明式渲染，零裸 `v-html`；CSV 导出全量做公式注入防护与 UTF-8 BOM。
5. **出海本地化底座**：首批 5 语种（`zh-CN`/`en-US`/`pt-BR`/`vi-VN`/`hi-IN`）× 1,136 Key 100% 齐平（`check:i18n` 静态门禁）；4 套皮肤（`black-gold`/`emerald-light`/`royal-blue`/`crimson-vip`）语义化 CSS 变量收敛；双端 `datetime.ts` 统一按 `site_timezone` 渲染 UTC 时间。
6. **提现与资金安全红线**：`finance/withdraw/batch-action` 严禁批量通过/批量打款；安装礼依赖 `device_unique_key` 唯一键 + 事务外 64 槽 IP 分段锁 + `ClientIpResolver` 从右向左解析可信代理。

## 5. 演进脉络总览

- **Phase 1–5（Spec 01–05）**：核心账务底座、自研彩票、代理 VIP 洗码、活动商城保险箱、报表工单闭环。
- **精细化与安全对齐（Spec 06–33）**：RBAC 按钮权限、Google 2FA、真实支付/通知/游戏网关、H5/Capacitor APK 工程化与旧版高价值模块 1:1 对齐。
- **体验重塑与三方全量引擎（Spec 34–47）**：Batch 1/2 产品体验优化、28 家支付商引擎、20 家三方游戏适配器、财务专项报表、代理合伙人中心、域名池/APK 分包与落地页模板。
- **白标多客户化 Phase 1–3（Spec 48–50）**：6 Tab 站点配置中心、动态 PWA、4 套皮肤、开放式多语言、S3 对象存储 SPI、8 楼层首页编排、一键开站与 CI 工作流。
- **Batch 3 出海硬门槛、运营提效与合规基线（Spec 51–53）**：安装礼防薅、动态汇率、本地支付表单与校验、5 语种真多语言、浅色皮肤收敛、站点时区、实时待办/CSV 导出/批量操作、Batch 2 商业闭环收口、配置快照回滚与海外合规 MVP。

> 完整 53 期明细见 [spec/INDEX.md](spec/INDEX.md)，全部文档导航见 [../README.md](../README.md)。
