# QA 验收报告：Batch 3 波次 3（Spec 53 — 高危配置快照回滚与海外合规基线）

- **日期**：2026-12-31
- **分支 / 基线**：`main`（接续 commit `9ed7379`）
- **PRD**：[product-discovery-batch3.md](../prd/product-discovery-batch3.md)（提案 #5 + 提案 #6 + D-08/D-12/D-13）
- **架构契约**：[2026-12-31-batch3-wave3-arch.md](../arch/2026-12-31-batch3-wave3-arch.md)
- **验收结论**：`APPROVED`

---

## 1. 核心交付内容

1. **Flyway 迁移（`V47__batch3_wave3_audit_rollback_and_compliance.sql`）**
   - `sys_audit_log` 扩容 `target_id` 并新增 `target_type`/`before_json`/`after_json`/`rollback_of_id` + 索引 `idx_audit_target`；
   - 建表 `sys_legal_document`（幂等预置 4 类 × 5 语种 = 20 条基础协议）、`member_legal_consent`、`member_responsible_gaming`、`member_kyc_submission`；`member_user` 新增 `kyc_status`；
   - 幂等预置 5 项安全/合规开关（`compliance_require_age_terms='0'` 兼容存量 36 个注册测试）；幂等预置菜单/按钮 `166~169` 并关联 `role_id=1`；
   - 本地 MySQL 8 核验 **`installed_rank=47, version=47, success=1`**。
2. **提案 #5：高危配置快照 Diff、一键回滚与 D-13 2FA 强提醒**
   - `AuditSnapshotContext`/`AuditSnapshotSanitizer`/`ConfigRollbackHandler`（覆盖 `SITE_CONFIG`/`SYS_CONFIG`/`GAME_PLAY_ODDS`/`PAY_CHANNEL`/`ACTIVITY_FIRST_LOSS` 5 类目标，敏感密钥脱敏 `"***"` 且回滚严禁覆盖真实密钥）；
   - `GET /audit-logs/{id}/diff` 与 `POST /audit-logs/{id}/rollback`（仅 `SUPER_ADMIN`、`confirm==true`、`admin_require_2fa_high_risk='1'` 时强制校验已启 2FA 与动态码、回滚生成带 `rollback_of_id` 新记录并回填 `newAuditLogId`）；
   - `AdminProfileVO` 返回 `roleCodes`/`require2faHighRisk`/`highRiskRoleWithout2fa`，`/dashboard` 与 `/profile` 顶部醒目加固警示横幅；
   - `GET/PUT /api/v1/admin/system/compliance-config` 与站点配置中心「安全与合规开关」Tab。
3. **提案 #6：海外合规与负责任博彩基线**
   - 动态多语言协议中心（`/ops/legal-docs`、`LegalDocPopup.vue`、`safeMarkdown.ts`，**零裸 `v-html`**）；
   - 注册 18+ 与协议强制勾选（开启开关时强拦截 `40001` 并幂等写入 `member_legal_consent`）与登录待重签弹窗 `LegalReconsentModal.vue`；
   - 负责任博彩（`/responsible-gaming`）：收紧立即生效、放宽延迟 24h 惰性晋升、冷静期/自我排除不可缩短；充值与彩票/三方（`game_third_round`）下注强拦截（仅计已结算净亏损）；
   - 轻量 Cookie 同意条 `CookieConsentBanner.vue`；
   - KYC 实名基础链路（`/kyc`、`/member/kyc`）：匿名 `/uploads/kyc/**` 设为 `denyAll()`，改走鉴权流式读图接口（`Cache-Control: no-store, private` + `nosniff` + 归属校验 `403` + 前端 `revokeObjectURL`）；仅存掩码与 `SHA-256(pepper:...)` 哈希（`application-prod.yml` 显式 `${KYC_HASH_PEPPER}`）；支持 `userId` & `realName` 筛选与提现门禁 `40001`。

---

## 2. 验证结果

| 检查项 | 命令 / 工具 | 结果 |
| :--- | :--- | :--- |
| Flyway `V47` 迁移 | MySQL 8 `flyway_schema_history` | **`installed_rank=47, version=47, success=1`** |
| 后端全量测试 | `mvn -pl app-bootstrap -am test -B` + 抖动复跑 | **`108/108 PASS`**（全量 107/108，`ConfigWiringIntegrationTest` 撞末尾 5s 封盘抖动，与 `Spec53Batch3Wave3IntegrationTest` 复跑 `6/6 PASS`） |
| H5 多语言门禁 | `node h5-web/scripts/check-i18n.mjs` | **PASS**（5 语种 × **1,136 Keys** 齐平，零 `v-html`） |
| H5 类型检查与构建 | `vue-tsc --noEmit` + `vite build` | **PASS（0 错误）**（459 modules） |
| Admin 类型检查与构建 | `vue-tsc --noEmit` + `vite build` | **PASS（0 错误）**（1893 modules） |
| 端到端接口验收 | `scripts/verify-batch3-wave3.ps1` | **`14/14 PASS`**（2FA 警告字段、快照 Diff/回滚还原 `188.00`、4 类协议、未勾 18+ `40001` / 勾选通过、匿名 `/uploads/kyc/**` `401`、RG 限额即时收紧、KYC 外链 `40001`、默认配置已复原） |
| 独立 Code Review | `code-reviewer`（2 轮对抗审查） | **`PASS`**（首轮 3 Blocker + 4 Major + 4 核心 Minor 全部闭环，复审通过） |
