# Game Next Batch 3 波次 1 架构与前后端契约设计（Spec 51）

- **文档路径**：`docs/arch/2026-12-31-batch3-wave1-arch.md`
- **文档状态**：`Ready for Implementation`（门禁 2 通过）
- **上游需求**：`docs/prd/product-discovery-batch3.md`（提案 #1 + 提案 #2）
- **覆盖缺陷**：`D-01`（P0 安装礼防薅）、`D-02`（P0 本地支付表单与校验）、`D-03`（P0 动态 USDT/法币汇率）、`D-04`/`D-05`（5 语种真多语言与 `check-i18n.mjs`）、`D-06`（4 套皮肤语义变量）、`D-07`（双端站点时区生效）、`D-11`/`D-14`（移动端 Header 紧凑化与首屏留白）
- **源码核对基准**：
  - 后端模块（见 `backend/pom.xml`）：`platform-common`、`module-system`、`module-member`、`module-finance`、`module-activity`、`app-bootstrap`
  - 统一错误码：`com.gamenext.common.exception.ErrorCode`（`PARAM_ERROR=40001`、`FORBIDDEN=40300`、`DUPLICATE_DATA=40900`、`BIZ_ERROR=50000`、`ORDER_ALREADY_HANDLED=50001`）
  - 现有 Flyway 迁移目录：`backend/app-bootstrap/src/main/resources/db/migration/`（接续 `V44`）

---

## 一、核心技术选型与兼容性说明

1. **数据库迁移兼容**：`V45` 严格兼容 **MySQL 8.0** 与 **H2 2.x**（不使用 `ADD COLUMN IF NOT EXISTS` 与 `ON DUPLICATE KEY UPDATE`；时间统一用 `CURRENT_TIMESTAMP`；预置 `sys_config` 采用 `INSERT ... SELECT ... FROM (SELECT 1 AS dummy) t WHERE NOT EXISTS (...)` 保证幂等）。
2. **契约向后兼容**：
   - `member_bank_card`、`BankCardVO`、`BankCardSnapshotDTO` 仅**新增可空字段**，旧数据读取零破坏。
   - `accountType` 兼容历史取值（`BANK`、`USDT`、`EWALLET`）并支持显式通道值（`BANK_CARD`、`PIX`、`UPI`、`GCASH`、`PAYMAYA`、`USDT_TRC20`）。
   - `SiteConfigBundleVO` / `H5PublicConfigController.PublicConfigVO` 仅在 `CurrencyConfig` 记录末尾追加 `usdtExchangeRate` 与 `usdtRateUpdatedAt`。
3. **无新增重型依赖**：
   - 时区格式化双端统一使用浏览器原生 `Intl.DateTimeFormat`（配合 IANA `site_timezone`）。
   - C 端多语言静态检查脚本使用原生 Node.js ESM（`h5-web/scripts/check-i18n.mjs`）。
4. **安全基线**：
   - 所有新增风控校验（运行模式白名单、设备指纹、IP 限频、首充门槛、通道启用开关、账户格式校验）均在**服务端强制执行**，前端校验仅用于即时提示。
   - 金额换算统一使用 `BigDecimal`（后端）与 `decimal.js`（前端），禁止浮点运算。

---

## 二、数据库变更与 Flyway 迁移脚本（`V45`）

**文件路径**：`backend/app-bootstrap/src/main/resources/db/migration/V45__batch3_wave1_security_fx_local_pay.sql`

```sql
-- V45: Batch 3 Wave 1 - 安装礼风控、动态USDT汇率、本地支付账户字段
-- 兼容 MySQL 8.0 与 H2 2.x（时间统一使用 CURRENT_TIMESTAMP）

-- 1. sys_config 幂等预置配置项
INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'site_usdt_exchange_rate', 'USDT兑换本位币参考汇率', '7.25', 'currency', '1 USDT 等于多少站点本位币，范围 0.0001~1000000', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'site_usdt_exchange_rate');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'site_usdt_rate_updated_at', 'USDT汇率最后更新时间', '', 'currency', 'UTC ISO-8601 时间戳，后台修改汇率时自动更新', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'site_usdt_rate_updated_at');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'app_install_bonus_require_client_mode', '安装礼是否强制校验独立客户端环境', '1', 'activity', '1-仅限PWA/Capacitor独立客户端领取，0-放行普通浏览器(仅限联调)', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'app_install_bonus_require_client_mode');

INSERT INTO sys_config (config_key, config_name, config_value, config_group, remark, update_time)
SELECT 'app_install_bonus_require_first_recharge', '安装礼是否要求完成首充', '0', 'activity', '1-须累计首充审核通过后方可领取，0-不限制', CURRENT_TIMESTAMP
FROM (SELECT 1 AS dummy) t
WHERE NOT EXISTS (SELECT 1 FROM sys_config WHERE config_key = 'app_install_bonus_require_first_recharge');

-- 2. member_bank_card 扩展本地支付专属字段（逐列 ADD，兼容 MySQL 8 与 H2）
ALTER TABLE member_bank_card ADD COLUMN pix_key_type VARCHAR(24) NULL;
ALTER TABLE member_bank_card ADD COLUMN tax_id VARCHAR(32) NULL;
ALTER TABLE member_bank_card ADD COLUMN wallet_account VARCHAR(128) NULL;

-- 3. act_reward_claim 扩展防刷风控留痕字段与索引
ALTER TABLE act_reward_claim ADD COLUMN device_fp VARCHAR(128) NULL;
ALTER TABLE act_reward_claim ADD COLUMN claim_ip VARCHAR(64) NULL;

CREATE INDEX idx_act_claim_device_type ON act_reward_claim (act_type, device_fp);
CREATE INDEX idx_act_claim_ip_type ON act_reward_claim (act_type, claim_ip);
```

---

## 三、D-01 安装见面礼防薅羊毛 API 契约

- **Method & Path**：`POST /api/v1/h5/activity/app-install-bonus/claim`
- **Controller**：`H5ActivityController.claimAppInstallBonus(HttpServletRequest request)`
- **请求头**：
  - `X-Client-Mode`：白名单 `pwa-standalone`、`capacitor-android`、`capacitor-ios`（当 `app_install_bonus_require_client_mode='1'` 时强制校验）
  - `X-Device-Fp`：匹配 `^[A-Za-z0-9._-]{8,128}$`
  - 客户端 IP：优先 `X-Forwarded-For` 第一段 -> `X-Real-IP` -> `request.getRemoteAddr()`，截断 64 字符
- **校验顺序**：
  1. 黑名单校验（沿用）
  2. 账号级幂等校验（已领取抛 `50001`）
  3. 客户端运行模式校验（非法/缺失抛 `40001`）
  4. 设备指纹格式校验（非法/缺失抛 `40001`）
  5. 同设备唯一性校验（已领取抛 `40001`）
  6. 同 IP 限频校验（计数 `>= 3` 抛 `40001`）
  7. 可选首充门槛校验（当 `app_install_bonus_require_first_recharge='1'` 且首充金额 `<= 0` 抛 `40001`）
  8. 写入 `act_reward_claim`（同步持久化 `device_fp`、`claim_ip`）并调用 `walletMutationApi.creditBonus(...)`
- **H5 端**：新增 `h5-web/src/utils/clientMode.ts` 导出 `detectClientMode()`，在 `h5-web/src/utils/http.ts` 统一注入请求头 `X-Client-Mode`。

---

## 四、D-03 动态 USDT / 法币汇率契约

- `SysConfigService.MANAGED_SITE_KEYS` 新增 `site_usdt_exchange_rate`、`site_usdt_rate_updated_at`。
- `SiteConfigBundleVO.CurrencyConfig` 新增 `BigDecimal usdtExchangeRate`、`String usdtRateUpdatedAt`。
- `SiteConfigSaveReq.CurrencyReq` 新增 `BigDecimal usdtExchangeRate`（选填；区间 `[0.0001, 1000000]`，最多 6 位小数；保存时自动更新 `site_usdt_rate_updated_at` 为 UTC ISO-8601 秒级时间戳）。
- `/api/v1/h5/public/config` 同步返回 `data.currency.usdtExchangeRate` 与 `data.currency.usdtRateUpdatedAt`。
- H5 `RechargePage.vue` 删除硬编码 `7.25` 与仅 `CNY` 条件，对任意非 `USDT` 币种按 `decimal.js` 实时换算并展示参考汇率及站点时区更新时间。
- Admin `SiteConfigCenterView.vue` Tab 2 新增汇率数字输入与最后更新时间只读展示。

---

## 五、D-02 本地支付账户扩展契约

- `SiteConfigService.ALLOWED_WITHDRAW_TYPES` 扩展为：`Set.of("BANK_CARD", "UPI", "PIX", "GCASH", "PAYMAYA", "USDT_TRC20")`。
- `MemberBankCard`、`BankCardCreateReq`、`BankCardVO`、`BankCardSnapshotDTO` 同步新增：`pixKeyType`、`taxId`、`walletAccount`（均为可选字符串）。
- `accountType` 兼容历史取值（`BANK`/`USDT`/`EWALLET`）及显式值（`BANK_CARD`/`PIX`/`UPI`/`GCASH`/`PAYMAYA`/`USDT_TRC20`）。
- 校验规则（前后端双端同构，`LocalPayValidator.java` & `localPayValidator.ts`）：
  - `BANK` / `BANK_CARD`：`cardNo` 10-24 位数字
  - `PIX`：`pixKeyType ∈ {CPF, EMAIL, PHONE, RANDOM}`；`taxId` 必须通过巴西 **CPF 11 位 mod-11 校验**（拒绝全同数字）；`walletAccount` 按 `pixKeyType` 校验（CPF 与 `taxId` 一致 / EMAIL / PHONE `^\+?55\d{10,11}$` 或 `^\d{10,11}$` / RANDOM UUID）
  - `UPI`：`walletAccount` 匹配 `^[a-zA-Z0-9._-]{2,64}@[a-zA-Z0-9.-]{2,64}$`；`ifscCode` 若填须匹配 `^[A-Z]{4}0[A-Z0-9]{6}$`
  - `GCASH` / `PAYMAYA`：`walletAccount` 匹配 `^(09|\+?639)\d{9}$`
  - `USDT` / `USDT_TRC20`：`TRC20` 匹配 `^T[1-9A-HJ-NP-Za-km-z]{33}$`；`ERC20` 匹配 `^0x[0-9a-fA-F]{40}$`
- `WithdrawOrderVO` 新增 `BankCardSnapshotDTO bankSnapshot`（由 `bankSnapshotJson` 安全反序列化）；Admin `finance/withdraw/index.vue` 完整展示并提供单字段复制浮层/弹窗。

---

## 六、D-04 / D-05 5 语种真多语言与 `check-i18n.mjs`

- 首批语种锁定：`zh-CN`、`en-US`、`pt-BR`、`vi-VN`、`hi-IN`。
- 从 H5 与 Admin 移除 `th-TH`、`es-ES` 空声明（后端 `SiteConfigService.saveLocaleConfig` 校验 `enabledLangs` 白名单）。
- 清理 `pt-BR`/`vi-VN`/`hi-IN` 的未对齐 `common.empty`（统一为 `common.noData`），补齐 5 语种 100% 叶子 Key 对齐与占位符 `{param}` 对齐。
- 清零 23 个页面与共享组件中的硬编码中文与 `isZh ?` 三元分支。
- 新增 `h5-web/scripts/check-i18n.mjs`（及 `package.json` `"check:i18n"`）。

---

## 七、D-06 / D-07 / D-11 / D-14 视觉、时区与布局规范

- `h5-web/src/styles/theme.css` 收敛 4 套皮肤语义变量（含 `--text-on-primary`、`--overlay-bg`、`--skeleton-bg`、`--skeleton-shimmer`），清除 `emerald-light` `!important` 补丁，改造 12 个重灾区子页面与 `AppSkeleton.vue`。
- 双端新增 `datetime.ts`（`setSiteTimezone` / `getSiteTimezone` / `getTimezoneBadge` / `formatDateTimeInSiteTz` / `formatDateInSiteTz`），后端 UTC 时间按补 `'Z'` 解析后以 `Intl.DateTimeFormat` 转换至站点时区。
- `HomePage.vue` 在 `360px–430px` 视口下严格 `scrollWidth <= innerWidth`，Header 紧凑防裁切，底部保留安全留白。

---

## 八、三路并行开发文件边界（零重叠）

| 泳道 | 负责人 | 独家目录/文件 |
| :--- | :--- | :--- |
| **Backend** | `backend-engineer` | `backend/**` |
| **H5** | `frontend-engineer`（H5） | `h5-web/**` |
| **Admin** | `frontend-engineer`（Admin） | `admin-web/**` |
