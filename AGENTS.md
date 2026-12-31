# game-next AI 工程规范

> 本文件是 `game-next`（从 0 重构的出海白标综合娱乐与运营平台）**唯一工程契约主文件**。同仓 `CLAUDE.md` 仅为指向本文件的轻量引用壳。

## 1. 项目定位与技术栈标识

- **业务定位**：采用 **方案 A（统一代码基线 + 一客一库独立容器栈 + 全后台白标配置化）** 的现代化多客户交付平台。原旧仓库仅作历史只读参考，**零旧表/旧协议包袱**。
- **技术栈（供 `z-skills` 知识路由）**：`spring-cloud, mysql, redis, vue3-web`
- **目录与部署形态**：
  - `backend/`：Java 21 + Spring Boot `3.4.2` + MyBatis-Plus `3.5.9` + Flyway `10.20.1`（MySQL 8.0 + Redis），8 模块模块化单体，48 个迁移脚本（`V1`–`V48`，约 102 张表），108 个自动化测试。
  - `admin-web/`：Vue `3.5.13` + TypeScript `5.7.3` + Vite `6.0.7` + Element Plus `2.9.3` + Tailwind CSS（68 个视图，默认端口 `3335`）。
  - `h5-web/`：Vue `3.5.13` + TypeScript `5.7.2` + Vite `6.0.11` + Vant `4.9.15` + Capacitor `9.2.0`（25 个页面，一套代码覆盖 H5 / PWA / Android APK，默认端口 `5175`）。
  - `z-skills/`：仓内保留的技能规范拷贝（供独立克隆仓库时使用）；在 OPC 协同工作区运行时，以工作区 `.agents/skills/` 为准。

## 2. 模块地图与单向依赖硬约束

- **后端领域划分（`backend/`）**：
  - `platform-common`：统一 `Result<T>` / `PageResult<T>`、错误码、SPI 接口（`MemberQueryApi` / `LegalConsentApi` / `ConfigRollbackHandler` / `MakeupCardApi` / `PermissionQueryApi`）、`PublicUrlGuard` SSRF 防护、`CsvExportHelper`、`AuditSnapshotSanitizer`、`ClientIpResolver`。
  - `module-system`：单轨 RBAC（含按钮权限）、白标站点配置中心（`SiteConfigService`）、系统参数（`SysConfigService`）、动态多语言词条、审计快照与一键回滚、动态法律协议、补单/工单/公告/落地页与代理导师入口。
  - `module-member`：会员认证（含 18+ 协议签署）、VIP、代理闭包与合伙人阶梯、洗码/返佣、风控与同设备指纹关联、多类型本地收款账户（`LocalPayValidator`）、负责任博彩与 KYC 实名审核。
  - `module-finance`：资金账户、不可变账变流水（Ledger）、充提订单、打码量风控、保险箱、28 家支付引擎、1h 成功率自动熔断与 TG 告警。
  - `module-game`：统一自研彩票引擎（Issue/Bet/Settle）、20 家三方游戏 Transfer/Seamless 适配器与故障风控。
  - `module-activity`：统一活动引擎（签到/补签卡/安装礼防薅/首充负盈利自动派发/转盘/锦标赛/任务救济金/积分商城）。
  - `module-report`：工作台待办角标计数、每日/代理/游戏盈亏/财务专项/Cohort 留存聚合报表。
  - `app-bootstrap`：启动装配、安全配置（`SecurityConfig`）、对象存储 SPI（Local / S3 兼容）、Flyway 迁移（`V1`–`V48`）与全量集成测试。
- **依赖硬约束**：
  - 业务模块仅允许依赖 `platform-common`，**严禁业务模块互相直接依赖或跨模块写表**；跨领域状态变更必须走显式 Service 接口、SPI 或领域事件。

## 3. 常用命令与提交门禁

```bash
# 后端全量编译与测试（在 backend/ 目录，JDK 21）
mvn -pl app-bootstrap -am test -B

# 管理后台类型检查与构建（在 admin-web/ 目录）
pnpm typecheck && pnpm build

# H5 端多语言门禁、类型检查与构建（在 h5-web/ 目录）
pnpm check:i18n && pnpm typecheck && pnpm build
```

## 4. 编码红线与安全基线

- **全程简体中文交互与注释**：所有文档、接口注释、错误提示面向中文团队清晰表达。
- **金额与并发**：所有金额字段使用 `DECIMAL(18,2)`（限额 `18,4`）/ `BigDecimal` 与 `decimal.js`，严禁浮点运算；账务与流水须同事务提交，状态流转优先条件更新 `WHERE status = ?` 或唯一键防并发双花。
- **安全禁区**：严禁读取输出或提交真实 `.env` / `.env.*` 凭据（仅查看 `.env.example`）；严禁硬编码密钥/生产域名；所有外链与对象存储地址必须走安全校验（`PublicUrlGuard` / 协议白名单）；`/uploads/kyc/**` 严禁匿名静态暴露，仅允许鉴权流式读图。
- **审计回滚保护**：高危配置（`SITE_CONFIG`/`SYS_CONFIG`/`GAME_PLAY_ODDS`/`PAY_CHANNEL`/`ACTIVITY_FIRST_LOSS`）变更记录脱敏前后快照；回滚遇到 `"***"` 或 `"****"` 占位符时**严禁写回覆盖数据库真实密钥**。
- **提现批量红线**：`finance/withdraw/batch-action` 与管理端 UI **严禁提供批量通过或批量打款功能**（仅限 `WATCH`/`UNWATCH`/`REJECT`）。
- **CSV 导出红线**：所有导出必须使用 `CsvExportHelper`（UTF-8 BOM、500 行分批查询、公式注入防护、`site_timezone` 格式化、10000 行上限与 `@AuditLog`）。

## 5. 存量代码「新老兼容特例」（严禁盲目推翻）

1. **Flyway 双库兼容**：`V1`–`V48` 同时运行于 MySQL 8.0 与测试 H2 2.x；新增迁移脚本严禁使用 `ADD COLUMN IF NOT EXISTS` 与 `ON DUPLICATE KEY UPDATE`，时间默认值统一 `CURRENT_TIMESTAMP`，幂等预置使用 `INSERT ... SELECT ... WHERE NOT EXISTS`。
2. **`sys_config` 受保护分组**：`brand` / `currency` / `theme` / `feature` / `locale` / `storage` / `layout` 7 组只能通过 `SiteConfigService` 专用接口读写，通用 `/configs` 写入强制拦截 `40300`。
3. **提现账户多枚举兼容**：前后端同时兼容历史值（`BANK`/`USDT`/`EWALLET`）与显式通道值（`BANK_CARD`/`PIX`/`UPI`/`GCASH`/`PAYMAYA`/`USDT_TRC20`）。
4. **合规注册开关默认关闭**：`compliance_require_age_terms` 在 `V47` 中默认 `'0'` 以兼容存量 36 个不传 `acceptTerms` 的集成测试；海外客户站点上线前在「站点配置中心 → 安全与合规开关」一键开启。
5. **H5 多语言与浅色皮肤硬门禁**：首批 5 语种（`zh-CN`/`en-US`/`pt-BR`/`vi-VN`/`hi-IN`）必须 100% Key 对齐并通过 `pnpm check:i18n`；禁止 `isZh ?` 三元分支；禁止裸 `v-html`（协议统一走 `safeMarkdown.ts` AST 渲染）；样式必须使用语义 CSS 变量以兼容 4 套皮肤（含 `emerald-light` 浅色）。
6. **全局参数联动红线**：新增或修改任何 `sys_config` 运营参数必须同步打通后端业务读取与 C 端公开接口/管理端界面，禁止“两张皮”。

## 6. 必读专项规范与文档索引

| 触发场景 | 必读文档路径 |
| :--- | :--- |
| 项目全量文档地图与技术债台账 | `docs/README.md` |
| 全景系统架构与不变量 | `docs/dev-spec/ARCHITECTURE.md` |
| 53 期规格与 PRD/Arch/QA 索引 | `docs/dev-spec/spec/INDEX.md` |
| 生产部署与 Android APK 出包 | `docs/deploy-and-apk-guide.md` |
| 白标新客户 5 分钟一键开站 | `docs/ops/white-label-onboarding-guide.md` |
| 生产发布、清洗与回滚手册 | `docs/ops/release-runbook.md` |
| 历史旧仓只读基线（仅背景参考） | `docs/dev-explore/2026-12-21-legacy-baseline.md` |
| 研发工作流与多模型路由 | `z-skills/conventions/mechanism-gate.md`、`z-skills/conventions/model-routing.md` |
