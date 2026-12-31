# Game Next 波次 3（Spec 53）架构与接口契约设计

- **文档路径**：`docs/arch/2026-12-31-batch3-wave3-arch.md`
- **关联 PRD**：`docs/prd/product-discovery-batch3.md`（提案 #5 高危配置快照 Diff 与一键回滚 / 2FA 加固提醒 + 提案 #6 海外合规与负责任博彩基线，覆盖缺陷 **D-08 / D-12 / D-13**）
- **基线**：`main` commit `9ed7379`（Flyway 最新版本 `V46`，本波次为 `V47`）
- **文档状态**：`Ready for Parallel Implementation`（门禁 2 通过）

---

## 一、关键源码核验与兼容性约束

1. **零循环依赖**：业务模块仅依赖 `platform-common`；跨模块通过 `AuditSnapshotContext`、`AuditSnapshotSanitizer`、`ConfigRollbackHandler`、`LegalConsentApi`、`MemberQueryApi` 解耦。
2. **`sys_audit_log.target_id` 已存在**：`V8__init_audit_log.sql` 已包含 `target_id VARCHAR(64)`，故 `V47` 仅使用 `ALTER TABLE sys_audit_log MODIFY COLUMN target_id VARCHAR(128) NULL DEFAULT ''`，**严禁重复 `ADD COLUMN target_id`**。
3. **36 个存量集成测试向后兼容**：仓库现有 36 个测试文件直接调用 `/h5/auth/register` 且不传 `acceptTerms`，故 `compliance_require_age_terms` 在 `V47` 中默认设为 `'0'`（与 `compliance_require_kyc_for_withdraw='0'`、`admin_require_2fa_high_risk='0'` 一致，管理端可一键开启）；在 `Spec53Batch3Wave3IntegrationTest` 与 `scripts/verify-batch3-wave3.ps1` 中显式切为 `'1'` 验证强拦截后还原。
4. **`AdminProfileVO` 角色判定**：新增真实 `roleCodes`、`require2faHighRisk`、`highRiskRoleWithout2fa`（不依赖中文角色名）。
5. **侧边栏菜单种子**（已实测 MySQL 8 `MAX(sys_menu.id) = 165`）：
   - `parent_id = 29`（客服与消息）：`id=166` `/ops/legal-docs`（「动态法律协议」，权限 `ops:legal:list`）+ `id=168` 按钮 `ops:legal:save`；
   - `parent_id = 5`（会员管理）：`id=167` `/member/kyc`（「KYC 实名审核」，权限 `member:kyc:list`）+ `id=169` 按钮 `member:kyc:audit`；
   - 以上 4 条幂等插入 `sys_menu` 并幂等关联 `sys_role_menu`（`role_id = 1` 超级管理员）。

---

## 二、数据库迁移：`V47__batch3_wave3_audit_rollback_and_compliance.sql`

兼容 **MySQL 8.0** 与 **H2 2.x**（无 `ADD COLUMN IF NOT EXISTS`，时间用 `CURRENT_TIMESTAMP`，预置数据全部 `INSERT ... SELECT ... WHERE NOT EXISTS` 幂等）：

1. **`sys_audit_log` 扩展**：`MODIFY COLUMN target_id VARCHAR(128) NULL DEFAULT ''`；新增 `target_type VARCHAR(64) NULL`、`before_json TEXT NULL`、`after_json TEXT NULL`、`rollback_of_id BIGINT NULL`；索引 `idx_audit_target (target_type, target_id)`。
2. **新建 `sys_legal_document`**：`id`, `doc_type`, `locale`, `version`, `title`, `content_md`, `content_html`, `require_reconsent`, `published`, `update_time`；唯一键 `uk_legal_doc_type_locale (doc_type, locale)`；幂等预置 4 类（`TERMS`/`PRIVACY`/`RESPONSIBLE_GAMING`/`COOKIE`）× 5 语种（`zh-CN`/`en-US`/`pt-BR`/`vi-VN`/`hi-IN`）共 20 条基础协议（`version='1.0.0'`、`require_reconsent=0`、`published=1`）。
3. **新建 `member_legal_consent`**：`id`, `user_id`, `doc_type`, `version`, `consent_ip`, `create_time`；唯一键 `uk_member_legal_consent (user_id, doc_type, version)`。
4. **新建 `member_responsible_gaming`**：`user_id` PK、`daily_deposit_limit`、`weekly_deposit_limit`、`monthly_deposit_limit`、`daily_loss_limit`、`cooling_off_until`、`self_excluded_until`、`pending_limits_json`、`update_time`。
5. **`member_user` 扩展**：新增 `kyc_status VARCHAR(16) NOT NULL DEFAULT 'UNSUBMITTED'`。
6. **新建 `member_kyc_submission`**：`id`, `user_id`, `real_name`, `id_type`, `id_number_masked`, `id_number_hash`, `front_image_url`, `back_image_url`, `selfie_url`, `status`, `reject_reason`, `reviewer_id`, `review_time`, `create_time`；索引 `idx_kyc_user_status`、`idx_kyc_status_time`、`idx_kyc_id_hash`。
7. **`sys_config` 幂等预置 5 项安全/合规开关**（`security`/`compliance` 组）：
   - `admin_require_2fa_high_risk` (`'0'`)
   - `compliance_require_age_terms` (`'0'`)
   - `compliance_enable_cookie_banner` (`'1'`)
   - `compliance_enable_responsible_gaming` (`'1'`)
   - `compliance_require_kyc_for_withdraw` (`'0'`)
8. **`sys_menu` 与 `sys_role_menu` 幂等种子**：`166`~`169` 关联 `role_id = 1`。

---

## 三、提案 #5：高危配置快照 Diff、一键回滚与 2FA 加固提醒

- **SPI（`platform-common`）**：`AuditSnapshotContext`（`ThreadLocal`，`AuditLogAspect` 在 `finally` 读取并写入同一条审计记录后清理）、`AuditSnapshotSanitizer`（递归将敏感键脱敏为 `"***"`，识别 `"***"` 与包含 `"****"` 占位符）、`ConfigRollbackHandler`（`targetType()` / `captureSnapshot()` / `rollback()` 返回 `preservedSecretFields`）。
- **5 类高危目标**：`SITE_CONFIG` (`GLOBAL`)、`SYS_CONFIG` (`id`)、`GAME_PLAY_ODDS` (`playId`)、`PAY_CHANNEL` (`channelId` / `CIRCUIT_CONFIG`)、`ACTIVITY_FIRST_LOSS` (`FIRST_LOSS_BACK`)。
  - **关键安全红线**：回滚时遇到 `"***"` 或 `"****"` 脱敏占位符，**严禁写回覆盖数据库真实密钥**，保留现值并记录在 `preservedSecretFields`。
- **API**：
  - `GET /api/v1/admin/system/audit-logs`：新增可选 Query `targetType`, `targetId`, `hasSnapshot`；VO 追加 `targetType`, `hasSnapshot`, `rollbackOfId`。
  - `GET /api/v1/admin/system/audit-logs/{id}/diff`（`hasRole('SUPER_ADMIN')`）：返回脱敏字段级 Diff、`canRollback`、`preservedSecretKeys`。
  - `POST /api/v1/admin/system/audit-logs/{id}/rollback`（`hasRole('SUPER_ADMIN')`）：入参 `{ confirm, totpCode, reason }`；`admin_require_2fa_high_risk='1'` 时强制校验已启 2FA 且 `totpCode` 正确；回滚生成新审计记录带 `rollback_of_id`。
- **D-13**：`AdminProfileVO` 新增 `roleCodes`、`require2faHighRisk`、`highRiskRoleWithout2fa`；`/dashboard` 与 `/profile` 顶部醒目警示横幅。
- **开关读写端点**：`GET/PUT /api/v1/admin/system/compliance-config`（权限 `system:config:edit` 或 `SUPER_ADMIN`，带 `@AuditLog`），统一读写上述 5 项安全/合规开关，供 `SiteConfigCenterView.vue` 新增 Tab/区块可视化维护。

---

## 四、提案 #6：海外合规与负责任博彩契约

1. **`GET /api/v1/h5/public/config`**：追加 `compliance: { requireAgeTerms, enableCookieBanner, enableResponsibleGaming, requireKycForWithdraw }`。
2. **注册 18+ 与协议**：`H5RegisterReq` 新增 `acceptTerms`, `termsVersion`, `privacyVersion`, `locale`；`compliance_require_age_terms='1'` 时强制校验 `acceptTerms==true`（否则 `40001`），注册成功幂等写 `member_legal_consent`（`TERMS` + `PRIVACY`）。
3. **动态多语言协议中心**：
   - `GET /api/v1/h5/public/legal-docs`（免登录，`locale -> en-US -> zh-CN` 回退）
   - `GET /api/v1/h5/legal/pending-reconsent`（`ROLE_H5`）
   - `POST /api/v1/h5/legal/consent`（`ROLE_H5`，幂等写入）
   - `GET/PUT /api/v1/admin/ops/legal-docs`（`ops:legal:list/save` 或 `SUPER_ADMIN`，版本号正则 `^[0-9]+(\.[0-9]+){1,2}$`，`contentMd` 权威源，前端安全渲染禁裸 `v-html`）。
4. **负责任博彩自助工具与强拦截**：
   - `GET/PUT /api/v1/h5/member/responsible-gaming`（`ROLE_H5`）：收紧立即生效、放宽延迟 24h（`pending_limits_json` 惰性晋升）、`daily <= weekly <= monthly`、冷静期 `24/72/168/720h` / 自我排除 `30/90/180/365d` 不可提前缩短。
   - **强拦截点**（`compliance_enable_responsible_gaming='1'`）：`FinanceRechargeService.createOrder`（冷静期/自我排除 `40300` + 计入待审+已过充值限额 `40001`）、`LotteryEngineService.placeBet` & `ThirdGameService.launchThirdGame(REAL)/playSimRound`（冷静期/自我排除 `40300` + 当日净亏损限额 `40001`）。
5. **轻量 Cookie 同意条**：`CookieConsentBanner.vue`（仅 `enableCookieBanner=true` 且无本地偏好时展示）。
6. **KYC 实名链路与提现拦截**：
   - `POST /api/v1/h5/member/kyc/upload`（仅 `jpg/jpeg/png/webp` ≤5MB，UUID 文件名落 `uploads/kyc/`）
   - `GET /api/v1/h5/member/kyc`（仅返 `idNumberMasked`，绝不返明文）
   - `POST /api/v1/h5/member/kyc/submit`（仅允许站内 `/uploads/` 或同源 CDN URL；`SHA-256(pepper:idType:idNumber)` 查重 `40900`；`PENDING/APPROVED` 禁重提 `40001`）
   - `GET /api/v1/admin/member/kyc/page` & `POST /api/v1/admin/member/kyc/{id}/audit`（CAS `WHERE status='PENDING'` 防并发双审，同步更新 `member_user.kyc_status`）
   - `FinanceWithdrawService.createOrder`：当 `compliance_require_kyc_for_withdraw='1'` 且非 `APPROVED` 时强制拦截 `40001`。
   - 环境变量 `KYC_HASH_PEPPER`（写入 `.env.example` 与 `application.yml`，禁止硬编码真实密钥，测试/本地默认安全占位符）。

---

## 五、三路零重叠并行开发文件边界

- **Backend**：`backend/**` + `.env.example`
- **Admin**：`admin-web/**`
- **H5**：`h5-web/**`（新增文案同步补齐 5 语种，`node scripts/check-i18n.mjs` 必过）
