> [历史基线 / 已完成重构] 截至 2026-12-31，game-next 已完成全部 53 期（Spec 01–53 / Flyway V1–V47）重构交付，现行实现请以 [README.md](../../README.md) 与 [ARCHITECTURE.md](../dev-spec/ARCHITECTURE.md) 为准。

# 旧系统只读摸底报告（供 game-next 从 0 重构参考）

- **摸底对象**：`D:\antigravity\opc\game`（只读业务参考源，严禁在 `game-next` 继承其表结构与非标协议）
- **调研时间**：2026-12-21

## 1. 数据库病灶（共 337 张表）
- `V1__init_core_schema.sql` 含 259 张表，`sql/migrations/` 新增 78 张表。
- **核心问题**：新老表双轨并存（如两套 RBAC、两套保险箱、两套打码表、三套返佣表、两套积分账户）；按彩种/渠道/日拆表导致严重表膨胀（报表近 60 张表、`user_agent` 80+ 字段宽表）。

## 2. 管理后台与 H5 端病灶
- **管理后台**：`routes.js` 单文件 4,754 行硬编码数字角色；43 个业务目录高度重复；分页依赖非标 `singleConditionals` 动态拼接及硬编码 AES + Gzip。
- **H5 端**：215 个页面文件混杂 6 套历史模板；接口同时混用 `/api/*-server/`、`/app-api/`、`/lottery/` 三套前缀；PC 视口布局崩溃。

## 3. 下一步建议
- 进入 `z-spec` 冻结 **Phase 1：核心底座 + 统一认证与 RBAC + 会员钱包账变与充提审核** 的规格书与机制清单。
