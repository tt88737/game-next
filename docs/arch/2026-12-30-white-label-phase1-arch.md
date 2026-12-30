# 架构与契约设计：白标多客户全后台可配置化 Phase 1（Spec 48）

- **日期**：2026-12-30
- **对应 PRD**：[2026-12-30-white-label-phase1-prd.md](../prd/2026-12-30-white-label-phase1-prd.md)

---

## 1. 存储与 `sys_config` 参数契约（Flyway `V43`）

复用现有 `sys_config` 表，零新增业务表，按 4 个新分组存放白标参数：

| 分组 | `config_key` | 默认值 | 说明 |
| :--- | :--- | :--- | :--- |
| `brand` | `site_brand_tagline` | `尊享娱乐平台` | 品牌副标题/标语 |
| `brand` | `site_logo_url` | `""` | 站点主 Logo URL |
| `brand` | `site_favicon_url` | `/icons/icon-192.png` | 站点 Favicon URL |
| `brand` | `site_copyright` | `© 2026 Game Next. All Rights Reserved.` | 页脚版权文本 |
| `brand` | `pwa_app_name` | `Game Next` | PWA 安装完整名称 |
| `brand` | `pwa_short_name` | `GameNext` | PWA 桌面短名称 |
| `brand` | `pwa_theme_color` | `#08090c` | PWA 与浏览器栏主题色 |
| `brand` | `pwa_bg_color` | `#08090c` | PWA 启动屏背景色 |
| `brand` | `pwa_icon_192_url` | `/icons/icon-192.png` | PWA 192px 图标 |
| `brand` | `pwa_icon_512_url` | `/icons/icon-512.png` | PWA 512px 图标 |
| `currency` | `site_currency_code` | `CNY` | 币种 ISO 代码 |
| `currency` | `site_currency_symbol` | `¥` | 币种符号 |
| `currency` | `site_currency_decimals` | `2` | 小数位（`0`~`2`） |
| `currency` | `site_currency_position` | `PREFIX` | 符号位置（`PREFIX` / `SUFFIX`） |
| `currency` | `site_quick_recharge_amounts` | `100,500,1000,5000,10000` | 充值快捷筹码 |
| `currency` | `site_quick_bet_amounts` | `1,10,100,1000` | 投注快捷筹码 |
| `theme` | `site_theme_preset` | `black-gold` | `black-gold` / `emerald-light` / `royal-blue` / `crimson-vip` |
| `theme` | `site_theme_tokens_json` | `{}` | 可选 `{ primaryColor, accentColor, cardRadius }` |
| `feature` | `site_feature_flags_json` | 见下方默认 JSON | 功能开关与策略 JSON |

默认 `site_feature_flags_json`：
```json
{
  "enableLottery": true,
  "enableThirdGames": true,
  "enableSafe": true,
  "enableMall": true,
  "enableChampionship": true,
  "enableAgentApply": true,
  "enablePwaBanner": true,
  "enableLiveChat": true,
  "registerMode": "ALL",
  "requireInviteCode": false,
  "enabledWithdrawTypes": ["BANK_CARD", "UPI", "PIX", "USDT_TRC20"]
}
```

### 菜单与权限（`sys_menu`）
- `id=83`, `parent_id=2`, `站点配置中心`, `path=/system/site-config`, `component=system/SiteConfigCenterView`, `permission=system:site-config:view`
- `id=165`, `parent_id=83`, `保存站点白标配置`, `menu_type=3`, `permission=system:site-config:edit`
- 授权给 `role_id=1`（超级管理员）

---

## 2. API 接口契约

### 2.1 管理端站点配置中心（需 `ROLE_ADMIN`）
- `GET /api/v1/admin/system/site-config`（权限：`system:site-config:view`）
  - 返回 `Result<SiteConfigBundleVO>`，包含 `brand`、`currency`、`theme`、`features` 与基础参数（`serviceUrl`、`apkDownloadUrl`、`minWithdrawAmount`、`withdrawFeeRate`、`safeDailyRate`、`checkinMinRecharge`、`lotteryFeeRate`）。
- `PUT /api/v1/admin/system/site-config`（权限：`system:site-config:edit`，记录 `@AuditLog`）
  - 请求体 `SiteConfigSaveReq`（结构同 VO），校验规则：
    - `theme.preset` 必须在 4 个白名单内；
    - `currency.decimals` ∈ `[0, 2]`；`currency.position` ∈ `{"PREFIX", "SUFFIX"}`；
    - `features.registerMode` ∈ `{"ALL", "PHONE_ONLY", "EMAIL_ONLY", "USERNAME_ONLY"}`；
    - 所有颜色值需为空或匹配 `^#[0-9a-fA-F]{6}$`；
    - 所有图片/图标 URL 需为空或以 `/` 开头（禁止 `//` 协议相对路径及 `javascript:` / `data:` 等）或以 `http://` / `https://` 开头；
    - `cardRadius` 需为 `0`~`32` 整数。
  - 返回更新后的 `Result<SiteConfigBundleVO>`。
- `GET /api/v1/admin/system/site-config/checklist`（权限：`system:site-config:view`）
  - 返回 `Result<SiteSetupChecklistVO>`（`completedCount`、`totalCount`、`progressPercent`、`items[]`）。
  - 检查项：站点名称已自定义、Logo 已配置、至少 1 个启用支付通道、至少 1 个启用三方厂商/游戏、已配置可用主域名、已开启后台管理员 2FA。

### 2.2 C 端公开配置与动态 PWA Manifest（免鉴权）
- `GET /api/v1/h5/public/config`
  - **100% 保留原有顶层字段**（`siteName`, `minWithdrawAmount`, `safeDailyRate`, `checkinMinRecharge`, `lotteryFeeRate`, `serviceUrl`, `apkDownloadUrl`, `withdrawFeeRate`, `areaCodes`, `i18nOverrides`）；
  - 新增嵌套对象：`brand`、`currency`、`theme`、`features`。
- `GET /api/v1/h5/public/manifest.webmanifest`
  - `Content-Type: application/manifest+json;charset=UTF-8`
  - `Cache-Control: no-cache, no-store, must-revalidate`
  - 返回标准 Web App Manifest JSON。

---

## 3. 服务端功能开关与注册策略拦截矩阵

### 3.1 `SiteFeatureGuardInterceptor`（`app-bootstrap`，注册于 `/api/v1/h5/**`）
- 使用 `AtomicReference` + `500ms` 短 TTL 内存缓存解析 `site_feature_flags_json`；
- 在 `SiteConfigService.saveSiteConfigBundle(...)` 中通过事件或静态/Bean 刷新方法（或短 TTL 500ms 自动过期）保证后台保存后立即可生效；
- 拦截规则：
  - `/api/v1/h5/safe/**` → `enableSafe`
  - `/api/v1/h5/mall/**` → `enableMall`
  - `/api/v1/h5/game/lottery/**` → `enableLottery`
  - `/api/v1/h5/game/third/**` → `enableThirdGames`
  - `/api/v1/h5/activity/championship/**` → `enableChampionship`
- 拦截响应：HTTP `403`，Body 为 JSON `{"code":40300,"message":"当前站点未开启该功能模块","data":null}`。

### 3.2 `MemberAuthService` 注册策略校验
- `register(...)` 开头读取 `site_feature_flags_json`：
  - `requireInviteCode == true` 且邀请码为空 → `PARAM_ERROR(40001)`：`当前站点注册需要填写邀请码`；
  - `registerMode == "PHONE_ONLY"` 且 `account` 不符合 `^\+?[0-9]{7,15}$` → `PARAM_ERROR(40001)`：`当前站点仅支持手机号注册`；
  - `registerMode == "EMAIL_ONLY"` 且 `account` 不符合基本邮箱格式 → `PARAM_ERROR(40001)`：`当前站点仅支持邮箱注册`。

---

## 4. 前后端文件边界

- **数据库**：`backend/app-bootstrap/src/main/resources/db/migration/V43__white_label_site_config.sql`
- **后端**：
  - `module-system`: `SiteConfigBundleVO`, `SiteConfigSaveReq`, `SiteSetupChecklistVO`, `SiteConfigService`, `AdminSystemController`, `H5PublicConfigController`
  - `module-member`: `MemberAuthService`（+ 对应单测）
  - `app-bootstrap`: `SiteFeatureGuardInterceptor`, `WebMvcConfig`, `UploadController`（+ 对应单测）
- **管理端（`admin-web`）**：
  - `src/api/siteConfig.ts`、`src/stores/siteBrand.ts`、`src/views/system/SiteConfigCenterView.vue`
  - 联动更新 `AdminLayout.vue`、`views/login/index.vue`、`views/dashboard/index.vue`、`router/index.ts`、`layout/menuUtils.ts`
- **C 端（`h5-web`）**：
  - `src/shared/config/publicConfig.ts`、`src/shared/utils/currency.ts`、`src/shared/theme/themeEngine.ts`、`src/styles/theme.css`
  - `index.html`、`src/main.ts`、`src/App.vue`、`src/router/index.ts`、`src/shared/i18n/{index,zh-CN,en-US}.ts`
  - 14 个含 `¥` 的 Vue 文件及品牌/开关联动文件
