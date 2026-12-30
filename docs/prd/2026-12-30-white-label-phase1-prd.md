# 产品需求文档（PRD）：白标多客户全后台可配置化 Phase 1（Spec 48）

- **版本**：v1.0
- **日期**：2026-12-30
- **关联架构**：[2026-12-30-white-label-phase1-arch.md](../arch/2026-12-30-white-label-phase1-arch.md)
- **架构路线**：方案 A（一客一库独立容器实例 + 全后台白标配置化）

---

## 1. 背景与目标

`game-next` 已完成单客户全业务闭环与准生产验证。为支持向 **A/B/C 不同客户快速交付差异化站点**（不同品牌名、Logo、PWA 图标、币种、C 端皮肤、开放模块、注册策略与收款方式），Phase 1 聚焦最高 ROI 的「白标换壳核心闭环」，实现 **10 分钟内通过后台可视化完成新客户换壳与功能裁剪，无需改代码或重新打包前端**。

## 2. 需求范围（In-Scope）

### 2.1 品牌视觉与动态 PWA Manifest 配置中心
- 后台新增独立可视化页面「站点配置中心」（`/system/site-config`），替代纯 KV 参数表格进行品牌配置；
- 支持配置：站点名称（`siteName`）、品牌标语（`brandTagline`）、版权声明（`copyright`）、Logo（上传/URL）、Favicon（上传/URL，支持 `.ico`）、PWA 应用名/短名称/主题色/背景色/192 & 512 图标、客服链接、APK 下载地址；
- 后端提供动态 `/api/v1/h5/public/manifest.webmanifest`（`no-cache`），C 端与管理端启动后自动同步站点名、Logo、Favicon、`theme-color`；
- 顶部提供「新站开站自检进度清单（Setup Checklist）」，直观提示站点名、Logo、支付通道、三方游戏、主域名、管理员 2FA 等初始化完成度并提供快捷跳转。

### 2.2 全球币种引擎与清零 C 端硬编码 `¥`
- 支持后台配置：币种代码（如 `CNY/INR/BRL/VND/THB/PHP/USD/USDT`）、币种符号（`¥/₹/R$/₫/฿/₱/$`）、小数位（0 或 2）、符号位置（前缀 `PREFIX` / 后缀 `SUFFIX`）；
- 内置 8 个常用市场一键预设按钮；
- 支持配置充值快捷筹码组与投注快捷筹码组，联动 `RechargePage` 与 `LotteryPage`；
- 清零 `h5-web/src` 中业务页面、组件与 i18n 词条内全部硬编码 `¥` 符号，统一通过响应式 `formatMoney()` / `currencySymbol` 渲染。

### 2.3 C 端多皮肤主题引擎
- 内置 **4 套预设皮肤**，通过 `<html data-theme="...">` 实时切换并配合 `localStorage` 无闪烁预加载：
  1. `black-gold`：黑金奢华（深色，默认，保持既有视觉零破坏）
  2. `emerald-light`：翡翠清爽浅色（浅色，联动 Vant `theme="light"`）
  3. `royal-blue`：皇家深蓝（深色）
  4. `crimson-vip`：红金庆典（深色）
- 支持可选高级自定义覆写：主色（`primaryColor`）、强调色（`accentColor`）、卡片圆角（`cardRadius`）。

### 2.4 核心功能开关矩阵（Feature Flags，前后端双端拦截生效）
- 业务模块开关：`enableLottery`、`enableThirdGames`、`enableSafe`、`enableMall`、`enableChampionship`、`enableAgentApply`、`enablePwaBanner`、`enableLiveChat`；
- 注册与安全策略：`registerMode`（`ALL` / `PHONE_ONLY` / `EMAIL_ONLY` / `USERNAME_ONLY`）、`requireInviteCode`；
- 提现方式白名单：`enabledWithdrawTypes`（`BANK_CARD` / `UPI` / `PIX` / `USDT_TRC20`）；
- 前端动态隐藏关闭入口并拦截直达路由；后端通过拦截器与 `MemberAuthService` 强制校验，返回 403 / 40001。

## 3. 非目标（Non-Goals，留待 Phase 2 / 3）

- 单库多租户（`tenant_id` 全表改造）；
- 开放式多语言包导入导出（如 `pt-BR`/`vi-VN`/`hi-IN` 完整翻译）；
- 云对象存储（OSS/S3/R2）与多客户 `docker-compose` 一键开站脚本；
- C 端首页楼层拖拽式可视化编排与巨型组件拆分。

## 4. 验收标准

1. **数据库与兼容性**：Flyway `V43` 幂等迁移通过，默认值与当前黑金 + `CNY ¥` + 全功能开启状态 100% 一致，`PublicConfigVO` 保留全部原有顶层字段；
2. **安全校验**：Logo/Favicon/PWA 图标 URL 拒绝 `javascript:` 等危险协议；颜色仅接受合法 Hex；保存配置需 `system:site-config:edit` 权限并记录操作审计日志；
3. **动态 Manifest**：修改站点名/主题色后，`/api/v1/h5/public/manifest.webmanifest` 立即返回 `Content-Type: application/manifest+json` 及更新内容；
4. **币种清零**：`h5-web/src` 业务页面与 i18n 中不再存在硬编码 `¥`（仅允许 `publicConfig.ts` 与 `currency.ts` 的默认值/预设定义）；
5. **双端开关拦截**：关闭保险箱/商城后，C 端入口隐藏、路由直达回跳 `/home`，服务端调用 `/api/v1/h5/safe/info`、`/api/v1/h5/mall/products` 返回 HTTP `403`；开启 `requireInviteCode` 后不传邀请码注册返回错误码 `40001`；
6. **多皮肤视觉**：4 套皮肤（含浅色 `emerald-light`）在 C 端核心页面文字对比度清晰、无“白底白字”、无 Console/网络报错；
7. **测试与演示复原**：后端 `mvn test -B` 全量通过，前后端构建成功，脚本及浏览器验收完成后还原默认配置。
