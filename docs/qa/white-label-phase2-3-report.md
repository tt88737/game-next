# QA 验收报告：白标多客户全后台可配置化 Phase 2 & 3（Spec 49 & Spec 50）

- **日期**：2026-12-30
- **分支 / 基线**：`main`（基于 Phase 1 commit `e67b583`）
- **PRD**：[2026-12-30-white-label-phase2-3-prd.md](../prd/2026-12-30-white-label-phase2-3-prd.md)
- **架构契约**：[2026-12-30-white-label-phase2-3-arch.md](../arch/2026-12-30-white-label-phase2-3-arch.md)
- **运维指南**：[white-label-onboarding-guide.md](../ops/white-label-onboarding-guide.md)
- **验收结论**：`APPROVED`

---

## 1. 核心交付内容

1. **数据库迁移（`V44__white_label_phase2_3_i18n_storage_layout.sql`）**
   - `sys_config.config_value` 扩充至 `VARCHAR(2048)`；
   - `sys_i18n_message` 新增 `translations_json TEXT NULL`；
   - 新增 `locale` / `storage` / `layout` 三组共 12 项默认参数；本地 MySQL 8 与 H2 测试库均 `success=1`。
2. **开放式多语言词条引擎**
   - 后端 `SysI18nMessageService` 支持多语种 JSON 存储、按语种导出 `GET /api/v1/admin/system/i18n/export` 与批量幂等导入 `POST /api/v1/admin/system/i18n/import`（已优化 `IN` 批量预查消除 N+1 SQL 与 `moduleName` 校验）；
   - C 端新增 `pt-BR.ts`、`vi-VN.ts`、`hi-IN.ts` 基础词典、Vant 4 全部 7 语种映射及 `LocalePickerPopup.vue` 底部选择器弹窗。
3. **统一对象存储 SPI（Local / S3 兼容）与强 SSRF 防护**
   - 新增 `PublicUrlGuard`（`platform-common`），强制 `https://`、`InetAddress.getAllByName` 全记录检查、阻断 IPv4 loopback/private/CGNAT/link-local/IPv6 ULA/IPv4-mapped/十进制与十六进制 IP，DNS 失败 Fail-Closed；
   - 新增 `StorageProvider` / `LocalStorageProvider` / `S3CompatibleStorageProvider`（纯 JDK 21 `AWS4-HMAC-SHA256`、`Redirect.NEVER`、错误响应体截断）/ `StorageProviderRouter`；
   - 密钥绝不返回明文、C 端公开接口零暴露 `storage`，`/configs` 通用列表对密钥强制脱敏且需 `system:config:list` 权限。
4. **C 端首页 8 楼层积木式编排与巨型组件拆分治理**
   - 管理端「站点配置中心」新增 Tab 5「地区语言与云存储」与 Tab 6「首页楼层编排」，右侧手机壳预览同步联动；
   - H5 `HomePage.vue` 支持全部 8 楼层（含新增 `partners` 官方合作伙伴楼层）动态排序与显隐；
   - 拆分 `LotteryLongDragonPopup.vue` 与 `ActivityAppInstallPanel.vue`（完整迁入 `<style scoped>` 保持视觉零回归）；
   - `LandingPagesView.vue` 移除硬编码 `localhost:5175/lp`，挂载时按权限同步 `h5BaseUrl`；
   - `admin-web/vite.config.ts` 精细拆分 `ep-icons`、`utils-vendor`、`ep-core`（`index` 由 `118 kB` 降至 `54.85 kB`）。
5. **模板化多开部署、一键开站、白标 APK 与 CI/CD**
   - `docker-compose.yml` 容器名参数化 `${SITE_CODE:-game-next}-*` 并全部绑定 `127.0.0.1:`；
   - 新增 `scripts/create-client-site.ps1` / `.sh`（含全参数白名单、SQL 反斜杠+单引号双转义、`.env` `chmod 600`、`.gitignore` 忽略 `sites/`）；
   - 新增 `scripts/build-client-apk.mjs`（支持 `--dry-run`）与 `.github/workflows/ci.yml`。

---

## 2. 验证与审查闭环

| 检查项 | 命令 / 工具 | 结果 |
| :--- | :--- | :--- |
| Flyway `V44` 迁移 | MySQL 8 `flyway_schema_history` | `installed_rank=44, success=1` |
| 后端全量测试 | `mvn -pl app-bootstrap -am test -B` + `ConfigWiringIntegrationTest` 复跑 | **81/81 PASS**（首轮 80/81，`ConfigWiringIntegrationTest` 命中 `00:03:56` 每分钟末尾封盘窗口；随即单跑 `1/1 PASS`，0 失败 0 跳过） |
| `admin-web` 构建 | `vite build` | **PASS**（1883 modules，0 错误） |
| `h5-web` 构建 | `vite build` | **PASS**（441 modules，0 错误） |
| 一键开站脚本演练 | `create-client-site.ps1` | **PASS**（4 文件生成成功并清理） |
| APK 白标脚本演练 | `build-client-apk.mjs --dry-run` | **PASS** |
| 端到端接口验收 | `scripts/verify-white-label-phase2-3.ps1` | **7/7 PASS**（导入导出/密钥脱敏/C端零泄露/楼层排序/SSRF 40001） |
| 双端浏览器终审 QA | `browser` 子智能体（`3335` + `5175`） | **PASS（0 Console / HTTP >= 400 错误）**：第一轮通过 Admin Tab 5/6、`/system/i18n`、`/ops/landing-pages`、H5 8 楼层编排（含 `partners`）、`/lottery` 长龙弹窗与 `/activity?tab=app-install` 样式；捕获 `LocalePickerPopup.vue` 未解构 `t` 的问题后立即修复并重建 `h5-web`；第二轮复测确认弹出 4 语种（`zh-CN`/`en-US`/`pt-BR`/`vi-VN`）、切换 `Português (BR)` 即时更新首页与 Tabbar、切回 `简体中文` 且后台默认 2 语种配置完整复原 |

### 独立 Code Review 关键加固（3 Blocker + 核心 Major 全清）
1. `GET /configs` 明文泄露 `storage_s3_secret_key` 与缺读权限 → 已脱敏并补 `@PreAuthorize("@perm.has('system:config:list')")`；
2. SSRF 防护多重绕过 → 抽离统一 `PublicUrlGuard`，覆盖 IPv6/CGNAT/十进制 IP/全 DNS 记录/Fail-Closed/`Redirect.NEVER`；
3. 开站脚本 SQL/Nginx/`.env` 安全 → 参数全白名单、反斜杠+单引号双转义、去除 `README.txt` 明文密码、`.sh` 加 `chmod 600`；
4. 拆分组件 scoped CSS 丢失 → 完整迁入 `LotteryLongDragonPopup.vue` 与 `ActivityAppInstallPanel.vue`；
5. `HomePage.vue` 补齐 `partners` 第 8 楼层、`SiteConfigService` S3 必填完整性与精确掩码比对、`SysI18nMessageService` 批量预查消除 N+1、上传按钮 `:disabled="!canEdit"`、`LandingPagesView` 自动同步 `h5BaseUrl`、`docker-compose` 绑定 `127.0.0.1`。
