# 产品需求文档（PRD）：白标多客户全后台可配置化 Phase 2 & 3（Spec 49 & Spec 50）

- **版本**：v1.0
- **日期**：2026-12-30
- **前置基线**：Phase 1 / Spec 48（commit `e67b583`）
- **关联架构**：[2026-12-30-white-label-phase2-3-arch.md](../arch/2026-12-30-white-label-phase2-3-arch.md)

---

## 1. 目标

在 Phase 1 已实现「10 分钟后台换壳交付」的基础上，彻底补齐 **出海全球化、对象存储扩展、首页积木式编排、前端巨型组件治理、同机多开一键开站、白标 APK 构建与自动化 CI**，达成完整的企业级白标交付平台能力。

## 2. 需求范围（In-Scope）

### Phase 2（Spec 49）：全球化出海与 5 分钟一键开站
1. **开放式多语言词条引擎**：
   - 突破中/英双语限制，内置 `zh-CN`、`en-US`、`pt-BR`（巴西葡语）、`vi-VN`（越南语）、`hi-IN`（印地语）基础词典，后台支持配置 `defaultLang` 与 `enabledLangs`（可扩展 `th-TH`、`es-ES` 等）；
   - `sys_i18n_message` 扩展 `translations_json` 字段，支持多语种行内编辑、按语种 **导出 JSON 语言包** 与 **批量导入 JSON 语言包**（幂等合并）；
   - H5 仅启用 2 语种时保持一键切换，启用 >2 语种时弹出 `LocalePickerPopup` 自由切换。
2. **地区时区与预览基准域名**：
   - 后台可配置展示时区（如 `Asia/Shanghai` / `Asia/Kolkata` / `America/Sao_Paulo` / `Asia/Ho_Chi_Minh` / `UTC`）与 `h5BaseUrl`；
   - 移除 `LandingPagesView.vue` 硬编码 `http://localhost:5175/lp`，改读站点动态 `h5BaseUrl`。
3. **统一对象存储 SPI（Local / S3 兼容）**：
   - 支持本地磁盘与 S3 兼容对象存储（Cloudflare R2 / AWS S3 / MinIO / 阿里云 OSS）热切换，采用纯 JDK 21 `AWS4-HMAC-SHA256` 签名上传，严格 SSRF 防护与密钥脱敏回显；
   - C 端公开接口绝对禁止暴露存储密钥与内部端点。
4. **模板化多开部署与白标工程化**：
   - `docker-compose.yml` 容器名参数化 `${SITE_CODE:-game-next}-*`，支持同机多客户完全隔离部署；
   - 提供 `scripts/create-client-site.ps1` 与 `scripts/create-client-site.sh` 一键生成 `.env`（含强随机密钥）、`init-brand.sql`、`nginx-site.conf`、`README.txt`，并将 `sites/` 加入 `.gitignore`；
   - 提供 `scripts/build-client-apk.mjs` 参数化构建白标 Android APK（支持 `--dry-run` 演练）；
   - 提供 `.github/workflows/ci.yml` 与 `docs/ops/white-label-onboarding-guide.md`。

### Phase 3（Spec 50）：首页积木编排与工程治理
1. **C 端首页 8 楼层积木式可视化编排**：
   - 支持后台开关显隐与上移/下移排序 8 个首页楼层：`banner`、`notice`、`jackpot`、`wallet`、`quickGrid`、`lottery`、`thirdGames`、`partners`；
   - 管理端右侧 300px 手机壳实时同步预览，H5 `/home` 动态按配置顺序与显隐渲染（并与 `features.enableLottery` / `features.enableThirdGames` 取交集）。
2. **前端工程治理**：
   - 从 `LotteryPage.vue` 拆出独立子组件 `LotteryLongDragonPopup.vue`、`LotteryQuickNavStrip.vue`；
   - 从 `ActivityPage.vue` 拆出独立子组件 `ActivityAppInstallPanel.vue`、`ActivityReliefPanel.vue`；
   - 优化 `admin-web/vite.config.ts` 打包分包策略，拆分 `element-plus` 与 `@element-plus/icons-vue`。

## 3. 验收标准

1. Flyway `V44` 在 MySQL 8 与 H2 测试库均无报错通过；
2. 后端全量测试通过（含新增 `S3CompatibleStorageProviderTest`、`SysI18nMessageServiceTest` 与扩展后的 `SiteConfigServiceTest`）；
3. `admin-web` 与 `h5-web` 生产构建零报错，且 `admin-web` 最大 chunk 体积显著下降；
4. 端到端接口脚本 `scripts/verify-white-label-phase2-3.ps1` 全绿（含多语种导入导出、`storage` 脱敏保底与 C 端零泄露、`homeLayout` 排序生效、SSRF 拦截、一键开站脚本沙箱验证、`build-client-apk.mjs --dry-run`）；
5. 双端真实浏览器验收通过：后台 Tab 5/Tab 6 与多语种管理页正常，H5 首页楼层重排/隐藏生效、多语种弹窗切 `pt-BR` 生效、拆分组件交互正常、0 Console/HTTP 报错，且完成后还原默认配置。
