# QA 验收报告：Batch 3 波次 1（Spec 51 — P0 止血与出海交付硬门槛）

- **日期**：2026-12-31
- **分支 / 基线**：`main`（接续 commit `3979381`）
- **PRD**：[product-discovery-batch3.md](../prd/product-discovery-batch3.md)（提案 #1 + 提案 #2）
- **架构契约**：[2026-12-31-batch3-wave1-arch.md](../arch/2026-12-31-batch3-wave1-arch.md)
- **验收结论**：`APPROVED`

---

## 1. 核心交付内容

1. **Flyway 迁移（`V45__batch3_wave1_security_fx_local_pay.sql`）**
   - 兼容 MySQL 8.0 与 H2 2.x（`CURRENT_TIMESTAMP`、幂等预置 4 项 `sys_config` 键）；
   - `member_bank_card` 扩展 `pix_key_type`、`tax_id`、`wallet_account`；
   - `act_reward_claim` 扩展 `device_fp`、`claim_ip`、`device_unique_key`（含唯一索引 `uk_act_claim_device_unique` 防同设备并发双花）；
   - 本地 MySQL 8 核验 `installed_rank=45, version=45, success=1`。
2. **D-01 安装见面礼防薅羊毛（P0）**
   - 服务端按顺序强制校验黑名单、账号幂等（`50001`）、`X-Client-Mode` 白名单（`40001`）、`X-Device-Fp` 正则（`40001`）、同设备唯一性（DB 唯一键防竞态，`40001`）、同 IP 限频（事务外 64 槽分段锁串行，`>=3` 拦截 `40001`）及可选首充门槛；
   - `ClientIpResolver` 加固：可信代理下优先采信合法 `X-Real-IP`，`X-Forwarded-For` 从右向左跳过受信任代理节点，封堵最左段伪造绕过；
   - H5 新增 `clientMode.ts` 并在 `http.ts` 自动注入 `X-Client-Mode`。
3. **D-03 动态 USDT / 法币汇率（P0）**
   - 移除 `RechargePage.vue` 写死 `7.25` 与仅 `CNY` 条件，对任意非 `USDT` 币种按 `decimal.js` 实时换算并展示参考汇率及站点时区更新时间；
   - `SysConfigService.MANAGED_SITE_KEYS` 纳管 `site_usdt_exchange_rate`/`site_usdt_rate_updated_at`；仅当数值真实变更或时间戳为空时刷新更新时间；
   - Admin 站点配置中心 Tab 3 新增汇率输入（`:precision="6"`，区间 `[0.0001, 1000000]`）与更新时间只读展示。
4. **D-02 本地支付账户扩展与校验（P0）**
   - 新增 `GCASH`、`PAYMAYA` 提现开关，兼容全部 9 种 `accountType` 枚举；
   - 前后端同构 `LocalPayValidator.java` & `localPayValidator.ts`（巴西 CPF 11 位 mod-11 算法、PIX 四类 KeyType、UPI VPA + 可选 IFSC、GCash/PayMaya 菲律宾手机号、TRC20/ERC20、银行卡号，统一 `EMAIL` 正则及 `<=128` 长度上限，补齐 `@Size` 注解）；
   - `WithdrawOrderVO` 透出 `bankSnapshot`，H5 提现页适配全部 9 类型与 `walletAccount`/`pixKeyType`/`taxId`，Admin 提现审核页提供逐字段分行展示与单字段一键复制弹窗。
5. **D-04/D-05 5 语种真多语言与 `check-i18n.mjs`**
   - 锁定并下线 `th-TH`/`es-ES` 空声明（后端白名单同步校验）；
   - 5 语种（`zh-CN`/`en-US`/`pt-BR`/`vi-VN`/`hi-IN`）× **1,011** 个叶子 Key 100% 齐平，清零模板、`format.ts` 与核心 `<script>` 硬编码中文及 `isZh ?` 三元分支。
6. **D-06/D-07/D-11/D-14 浅色皮肤、时区与窄屏修复**
   - `theme.css` 收敛 4 套皮肤语义变量，改造 11 个重灾区页面与 `AppSkeleton.vue`；修复 `HomePage.vue` `emerald-light` 对比度冲突；
   - 双端新增 `datetime.ts`（按 UTC 解析后以 `Intl.DateTimeFormat` 转换至站点时区），`RechargePage.vue` 倒计时修复为 `parseUtcDate`；
   - `HomePage.vue` 优化 `360px–430px` 窄屏 Header 紧凑布局与底部安全留白。

---

## 2. 验证结果

| 检查项 | 命令 / 工具 | 结果 |
| :--- | :--- | :--- |
| Flyway `V45` 迁移 | MySQL 8 `flyway_schema_history` | **`installed_rank=45, version=45, success=1`** |
| 后端全量测试 | `mvn -pl app-bootstrap -am test -B` | **`92/92 PASS`**（0 失败 0 错误 0 跳过） |
| H5 多语言静态门禁 | `node h5-web/scripts/check-i18n.mjs` | **PASS**（5 语种 × **1,011 Keys**，0 缺/0 多/0 空/0 占位符偏差/0 非中文词典泄漏/0 `format.ts` 与模板硬编码中文/0 `isZh ?`） |
| H5 类型检查与构建 | `vue-tsc --noEmit` + `vite build` | **PASS（0 错误）**（442 modules） |
| Admin 类型检查与构建 | `vue-tsc --noEmit` + `vite build` | **PASS（0 错误）**（1884 modules） |
| 端到端接口验收 | `scripts/verify-batch3-wave1.ps1` | **`13/13 PASS`**（动态汇率 5.65、浏览器领礼 40001 / PWA 放行 / 重复 50001、实测第 4 次同 IP 被 40001 拦截、非法 CPF 40001 / 合法 PIX 与 GCash 入库、`th-TH` 拦截、默认配置已复原） |
| 独立 Code Review | `code-reviewer`（2 轮对抗审查） | **`PASS`**（首轮 0 Blocker / 5 Major 全部修复闭环，复审通过） |

---

## 3. 非阻断后续优化备注
- `BankCardCreateReq.cardNo` `@Size(max=64)` 与 `walletAccount` `128` 长度差异（超长 EMAIL/UPI VPA 在非银行卡通道下由参数校验安全拒绝，不会 500，后续可对齐）；
- `H5ActivityController.INSTALL_IP_LOCKS` 为单 JVM 分段锁，多实例部署时可平滑替换为 Redis 分布式锁；
- 浏览器视觉截图巡检待内置浏览器面板重启恢复后统一复核 `emerald-light` 与 `390×844` Header。
