# 架构与契约设计：白标多客户全后台可配置化 Phase 2 & 3（Spec 49 & Spec 50）

- **日期**：2026-12-30
- **对应 PRD**：[2026-12-30-white-label-phase2-3-prd.md](../prd/2026-12-30-white-label-phase2-3-prd.md)

---

## 1. 数据库变更（Flyway `V44`）

1. `sys_i18n_message` 新增列：
   - `translations_json TEXT NULL`（存储扩展语种翻译 JSON，如 `{"pt-BR":"...","vi-VN":"..."}`）
2. `sys_config` 新增三组受管参数（全部加入 `SysConfigService.MANAGED_SITE_GROUPS` 与 `MANAGED_SITE_KEYS`，禁止通过通用 `/configs` 接口篡改或读取）：
   - `locale` 组：`site_default_lang`、`site_enabled_langs`、`site_timezone`、`site_h5_base_url`
   - `storage` 组：`storage_provider`、`storage_s3_endpoint`、`storage_s3_bucket`、`storage_s3_region`、`storage_s3_access_key`、`storage_s3_secret_key`、`storage_cdn_base_url`
   - `layout` 组：`site_home_layout_json`

---

## 2. API 契约

### 2.1 多语言导入/导出接口（`ROLE_ADMIN`）
- `GET /api/v1/admin/system/i18n/export?locale=pt-BR`（权限：`system:i18n:list`）
  - 返回 `Result<Map<String, String>>`（`msgKey -> translatedText`）。
- `POST /api/v1/admin/system/i18n/import`（权限：`system:i18n:save`，记录 `@AuditLog`）
  - 请求体 `{ locale, moduleName, entries: Map<String, String> }`（单次 ≤ 2000 条，校验语种代码与 Key 正则）。
  - 返回 `Result<{ imported, created, updated, locale }>`。

### 2.2 站点配置中心扩展（`GET/PUT /api/v1/admin/system/site-config`）
新增嵌套对象：
- `locale`: `{ defaultLang, enabledLangs[], timezone, h5BaseUrl }`
- `storage`: `{ provider, s3Endpoint, s3Bucket, s3Region, s3AccessKey, s3SecretKeyMasked, hasSecretKey, cdnBaseUrl }`（PUT 时接收 `s3SecretKey`，为空或含 `*` 则保留原密钥）
- `homeLayout`: `[{ key, title, visible, sortOrder }]`（白名单 8 个 `key`）

### 2.3 C 端公开配置（`GET /api/v1/h5/public/config`）
保留原有全部顶层与 Phase 1 字段，新增 3 个**非敏感**字段（严禁包含 `storage`）：
- `locale`: `{ defaultLang, enabledLangs[], timezone }`
- `i18nBundles`: `Map<String, Map<String, String>>`
- `homeLayout`: `List<HomeSectionConfig>`

---

## 3. 安全基线

1. **SSRF 防护**：`storage.s3Endpoint` 与 `storage.cdnBaseUrl` 仅允许 `http://` 或 `https://`，拒绝 `localhost`、`127.0.0.1`、`::1`、`0.0.0.0`、`169.254.169.254` 及 RFC1918 内网 IP 字面量。
2. **密钥脱敏**：`s3SecretKey` 永不返回明文；通用 `/api/v1/admin/system/configs` 接口拦截全部 `locale`/`storage`/`layout` 受管组与键名（`40300`）。
3. **路径穿越防护**：`LocalStorageProvider` 校验 `normalize().startsWith(baseDir)`；`S3CompatibleStorageProvider` 使用纯 JDK 21 `AWS4-HMAC-SHA256` 签名上传。
4. **密钥不入库**：`.gitignore` 排除 `sites/`，客户生产 `.env` 由开站脚本本地生成。
