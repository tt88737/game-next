# game-next 文档总地图

> 最后校准：2026-12-31（对应 `main` 基线：`Spec 01–53` / Flyway `V1–V47`）。

## 一、快速导航（核心入口）

| 用途 | 推荐阅读 |
| :--- | :--- |
| 项目简介、技术栈与本地启动 | [../README.md](../README.md) |
| AI 研发规范、模块边界与安全红线（唯一主文件） | [../AGENTS.md](../AGENTS.md) |
| 全景系统架构、8 模块与 102 表领域图 | [dev-spec/ARCHITECTURE.md](dev-spec/ARCHITECTURE.md) |
| 53 期规格全量索引（Spec 01–53） | [dev-spec/spec/INDEX.md](dev-spec/spec/INDEX.md) |
| 生产部署与 Android APK 出包 | [deploy-and-apk-guide.md](deploy-and-apk-guide.md) |
| 白标多客户 5 分钟一键开站 | [ops/white-label-onboarding-guide.md](ops/white-label-onboarding-guide.md) |
| 生产发布、迁移清洗与回滚手册 | [ops/release-runbook.md](ops/release-runbook.md) |
| 旧系统重构前只读基线（历史参考） | [dev-explore/2026-12-21-legacy-baseline.md](dev-explore/2026-12-21-legacy-baseline.md) |

## 二、产品需求（`docs/prd/`）

- [product-discovery-batch1.md](prd/product-discovery-batch1.md) — 第一批体验与商业闭环提案（P0/P1，Spec 34–35）
- [product-discovery-batch2.md](prd/product-discovery-batch2.md) — 第二批商业化与留存提案（Wave A/B/C，Spec 37–39）
- [product-discovery-batch3.md](prd/product-discovery-batch3.md) — 第三批全站走查与出海硬门槛提案（Spec 51–53）
- [2026-12-29-launch-polish-prd.md](prd/2026-12-29-launch-polish-prd.md) — 上线打磨 PRD
- [2026-12-30-white-label-phase1-prd.md](prd/2026-12-30-white-label-phase1-prd.md) — 白标 Phase 1 PRD（Spec 48）
- [2026-12-30-white-label-phase2-3-prd.md](prd/2026-12-30-white-label-phase2-3-prd.md) — 白标 Phase 2 & 3 PRD（Spec 49–50）

## 三、架构与契约设计（`docs/arch/`）

- [2026-12-30-white-label-phase1-arch.md](arch/2026-12-30-white-label-phase1-arch.md) — Spec 48
- [2026-12-30-white-label-phase2-3-arch.md](arch/2026-12-30-white-label-phase2-3-arch.md) — Spec 49–50
- [2026-12-31-batch3-wave1-arch.md](arch/2026-12-31-batch3-wave1-arch.md) — Spec 51（V45）
- [2026-12-31-batch3-wave2-arch.md](arch/2026-12-31-batch3-wave2-arch.md) — Spec 52（V46）
- [2026-12-31-batch3-wave3-arch.md](arch/2026-12-31-batch3-wave3-arch.md) — Spec 53（V47）

## 四、QA 与上线验收报告（`docs/qa/`）

- [batch3-wave3-report.md](qa/batch3-wave3-report.md) — Spec 53（APPROVED，后端 108/108，E2E 14/14）
- [batch3-wave2-report.md](qa/batch3-wave2-report.md) — Spec 52（APPROVED，后端 103/103，E2E 12/12）
- [batch3-wave1-report.md](qa/batch3-wave1-report.md) — Spec 51（APPROVED，后端 92/92，E2E 13/13）
- [white-label-phase2-3-report.md](qa/white-label-phase2-3-report.md) — Spec 49–50（APPROVED）
- [white-label-phase1-report.md](qa/white-label-phase1-report.md) — Spec 48（APPROVED）
- [pre-launch-final-report.md](qa/pre-launch-final-report.md) · [pre-launch-drill-report.md](qa/pre-launch-drill-report.md) · [release-readiness-report.md](qa/release-readiness-report.md) · [sandbox-gateway-verification.md](qa/sandbox-gateway-verification.md) · [stress-and-deep-qa-report.md](qa/stress-and-deep-qa-report.md)

## 五、运维与验收脚本速查（`scripts/`）

| 脚本 | 用途 |
| :--- | :--- |
| [create-client-site.ps1](../scripts/create-client-site.ps1) / [create-client-site.sh](../scripts/create-client-site.sh) | 白标新客户 5 分钟一键生成部署包（`.env` / `init-brand.sql` / `nginx-site.conf`） |
| [build-client-apk.mjs](../scripts/build-client-apk.mjs) | 参数化白标 Capacitor Android APK 构建脚本（支持 `--dry-run`） |
| [verify-white-label-phase1.ps1](../scripts/verify-white-label-phase1.ps1) | Spec 48 白标 Phase 1 端到端接口验收 |
| [verify-white-label-phase2-3.ps1](../scripts/verify-white-label-phase2-3.ps1) | Spec 49–50 白标 Phase 2–3 端到端接口验收 |
| [verify-batch3-wave1.ps1](../scripts/verify-batch3-wave1.ps1) | Spec 51 安装礼防薅、动态汇率与本地支付验收 |
| [verify-batch3-wave2.ps1](../scripts/verify-batch3-wave2.ps1) | Spec 52 待办计数、CSV BOM 导出、批量红线与负盈利/熔断/导师验收 |
| [verify-batch3-wave3.ps1](../scripts/verify-batch3-wave3.ps1) | Spec 53 快照 Diff 回滚、18+ 勾选、KYC 鉴权保护与 RG 验收 |
| [e2e-full-closure.ps1](../scripts/e2e-full-closure.ps1) | 全链路业务闭环 E2E 回归 |
| [sandbox-gateway-mock.mjs](../scripts/sandbox-gateway-mock.mjs) / [verify-sandbox-gateways.ps1](../scripts/verify-sandbox-gateways.ps1) | 本地仿真三方网关与验收 |
| [stress-and-boundary-test.mjs](../scripts/stress-and-boundary-test.mjs) | 压力与边界测试 |

## 六、存量待修技术债台账（登记备查）

| # | 级别 | 位置 | 说明 | 建议后续入口 |
| :---: | :---: | :--- | :--- | :--- |
| T1 | 🟡 | [../.env.prod.example](../.env.prod.example) | 与 `.env.example` 双模板并存，缺少 `KYC_HASH_PEPPER` | 配置模板统一 |
| T2 | 🟡 | [../.github/workflows/ci.yml](../.github/workflows/ci.yml) | `h5-web-build` 任务尚未加入 `pnpm check:i18n` 门禁步 | CI 微调 |
| T3 | 🟢 | `ConfigWiringIntegrationTest.java:158` | 每分钟 `:55–:59` 命中 101 房间封盘窗口偶发时序抖动 | `z-debug` |
| T4 | 🟢 | `H5ActivityController.java` | `INSTALL_IP_LOCKS` 为单 JVM 分段锁，多节点扩容需切 Redis 分布式锁 | 多节点扩容时改造 |
| T5 | 🟢 | `BankCardCreateReq.java:18` | `cardNo` `@Size(max=64)` 与 `walletAccount` `128` 长度差异 | 后续字段对齐 |
| T6 | 🟢 | `CsvExportHelper.java` | 最多缓存 10,000 行至 `StringBuilder` 以便预写截断响应头 | 大数据导出优化 |
