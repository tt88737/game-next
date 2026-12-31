# game-next

面向出海多客户场景的白标综合娱乐与运营平台（基于 `z-skills` 与 OPC 研发流水线从 0 重构，零旧表/旧协议包袱）。采用 **方案 A（统一代码基线 + 一客一库独立容器栈 + 全后台白标配置化）**。

## 一、核心规模与技术栈

| 端 | 目录 | 核心技术栈 | 规模快照（截至 2026-12-31） | 默认端口 |
| :--- | :--- | :--- | :--- | :---: |
| **后端 API** | `backend/` | Java 21 + Spring Boot `3.4.2` + MyBatis-Plus `3.5.9` + Flyway `10.20.1` + MySQL 8.0 + Redis | 8 个 Maven 模块 · **47** 个 Flyway 迁移（`V1`–`V47`）· 约 **102** 张表 · **108** 个单测/集成测试 | `8810` |
| **管理后台** | `admin-web/` | Vue `3.5.13` + TypeScript `5.7.3` + Vite `6.0.7` + Element Plus `2.9.3` + Tailwind CSS | **68** 个视图（7 Tab 站点白标与合规配置中心、9 个流式 CSV 导出、6 大页批量操作、实时待办角标与提示音、高危配置快照回滚、动态协议与 KYC 审核） | `3335` |
| **C 端 H5 / PWA / APK** | `h5-web/` | Vue `3.5.13` + TypeScript `5.7.2` + Vite `6.0.11` + Vant `4.9.15` + Capacitor `9.2.0` | **25** 个页面 · **4 套**语义化皮肤（含 `emerald-light` 浅色）· **5 语种 × 1,136 Key** 齐平 · 动态 PWA `manifest` · 负责任博彩与 KYC | `5175` |

## 二、核心能力亮点

- **全后台白标配置化（Spec 48–50）**：品牌 Logo/Favicon/PWA 图标、4 套主题皮肤、8 楼层首页动态编排、双端功能开关、开放式多语言导入导出、统一对象存储 SPI（Local / S3 兼容，含 `PublicUrlGuard` SSRF 强防护）。
- **资金与本地化收付闭环（Spec 51）**：安装见面礼防薅羊毛（独立客户端态 + DB 唯一设备键 + IP 限频）、动态 USDT/法币汇率（6 位精度）、`BANK_CARD`/`PIX`（CPF mod-11）/`UPI`/`GCASH`/`PAYMAYA`/`USDT_TRC20` 前后端同构校验、双端 `site_timezone` 时区统一。
- **规模化运营提效（Spec 52）**：全局 30s 待办角标轮询 + Web Audio 提示音（默认静音）、8 类高频表（9 端点）UTF-8 BOM 防公式注入流式 CSV 导出、6 大高频页批量操作（严禁提现批量打款）、首充负盈利自动派发、支付通道 1h 成功率熔断与 TG 告警降级、补签卡优先原子扣减。
- **企业级防错与海外合规（Spec 53）**：5 类高危配置变更脱敏前后快照 Diff 与超管一键回滚（严禁脱敏占位符覆盖真实密钥）、超管/财务未启 2FA 强提醒、4×5 语种动态法律协议中心（零裸 `v-html`）、注册 18+ 勾选与重签弹窗、负责任博彩（24h 延迟放宽 + 冷静期/亏损限额强拦截）、Cookie 同意条、KYC 实名审核与鉴权流式读图（`/uploads/kyc/**` 禁止匿名直访）。

## 三、本地开发与质量门禁

```bash
# 1. 后端编译与全量测试（在 backend/ 目录，需要 JDK 21）
mvn -pl app-bootstrap -am test -B

# 2. 管理后台类型检查与生产构建（在 admin-web/ 目录）
pnpm typecheck && pnpm build

# 3. C 端多语言门禁、类型检查与生产构建（在 h5-web/ 目录）
pnpm check:i18n && pnpm typecheck && pnpm build
```

> CI 门禁见 [.github/workflows/ci.yml](.github/workflows/ci.yml)（`main` 分支 push/PR 自动运行），云端出包见 [.github/workflows/android-apk.yml](.github/workflows/android-apk.yml)。

## 四、一键开站与生产部署

```bash
# 复制并填写真实密钥（严禁提交真实 .env）
cp .env.example .env

# 启动独立 Docker Compose 容器栈（默认仅绑定 127.0.0.1）
docker compose up -d --build
```

- 首次上线清洗：`backend/scripts/prod-cleanup.sql`
- 多客户一键开站：`scripts/create-client-site.ps1`（Windows）/ `scripts/create-client-site.sh`（Linux/macOS）
- 白标 APK 参数化构建：`scripts/build-client-apk.mjs`

## 五、权威文档导航

- **文档总地图（推荐从这里开始）**：[docs/README.md](docs/README.md)
- **AI 工程契约主文件**：[AGENTS.md](AGENTS.md)
- **全景系统架构**：[docs/dev-spec/ARCHITECTURE.md](docs/dev-spec/ARCHITECTURE.md)
- **53 期规格总索引**：[docs/dev-spec/spec/INDEX.md](docs/dev-spec/spec/INDEX.md)
- **生产部署与 APK 指南**：[docs/deploy-and-apk-guide.md](docs/deploy-and-apk-guide.md)
- **白标 5 分钟一键开站指南**：[docs/ops/white-label-onboarding-guide.md](docs/ops/white-label-onboarding-guide.md)
- **生产发布与回滚手册**：[docs/ops/release-runbook.md](docs/ops/release-runbook.md)
