# QA 验收报告：Batch 3 波次 2（Spec 52 — B 端运营提效与 Batch 2 商业闭环收口）

- **日期**：2026-12-31
- **分支 / 基线**：`main`（接续 commit `dd545fd`）
- **PRD**：[product-discovery-batch3.md](../prd/product-discovery-batch3.md)（提案 #3 + 提案 #4 + D-15）
- **架构契约**：[2026-12-31-batch3-wave2-arch.md](../arch/2026-12-31-batch3-wave2-arch.md)
- **验收结论**：`APPROVED`

---

## 1. 核心交付内容

1. **Flyway 迁移（`V46__batch3_wave2_ops_efficiency_and_growth_loop.sql`）**
   - 兼容 MySQL 8.0 与 H2 2.x；新增 `act_makeup_card_log` 幂等补签卡流水表、`member_user.makeup_cards`、`finance_pay_channel` 3 列（`success_rate_1h`/`degraded_from_weight`/`last_alert_at`）、`finance_withdraw_order` 2 列（`risk_status`/`risk_remark`）及幂等预置 20 项 `sys_config` 键。
   - 本地 MySQL 8 核验 **`installed_rank=46, version=46, success=1`**。
2. **轻量实时待办角标、提示音与 D-15 视觉微调**
   - 后端 `GET /api/v1/admin/dashboard/pending-counts` 按模块权限逐项收敛无权限返 0，`circuitOpenChannelCount` 统一 UTC 口径；
   - 管理端 `pendingTodos.ts` 30s 全局轮询（`visibilitychange` 隐藏暂停、恢复即拉）+ 侧边栏红点角标 + Web Audio 双音提示（默认静音）；
   - `TagsView.vue` 左右溢出滚动渐变遮罩；工作台待办卡片移除冗余重复数字、新增熔断通道告警横幅、加深快捷入口对比度。
3. **8 类高频表（9 端点）服务端流式 CSV 导出**
   - 公共 `CsvExportHelper`：UTF-8 BOM、500 行分批流式写、站点时区格式化、公式注入防护（拦截前导 `\t`/`\r`/`\n` 与空白后 `=+-@` 非纯数值前置 `'`）、10000 行上限与响应头 `X-Export-Truncated`/`X-Export-Total`、会员手机号/邮箱脱敏；
   - 覆盖充值、提现、账变、会员、彩票注单、三方注单、UTR 补单、风控黑名单（已改分批 `LIMIT 500 OFFSET`）、审计日志。
4. **6 大高频页批量操作**
   - 统一限制单次 `<= 100`、单条事务隔离、返回逐条明细弹窗 `BatchResultDialog.vue`；
   - 提现批量操作（`finance/withdraw/batch-action`）**严格仅允许 `WATCH`/`UNWATCH`/`REJECT`，绝不允许批量通过/批量打款**；
   - 同设备关联批量处置对齐 `userIds`，`MemberRiskService` 扩展 `WITHDRAW` 黑名单并在提现下单拦截。
5. **Batch 2 商业闭环收口**
   - 首充负盈利：`GET/PUT /config` + `run-auto-payout` + `@Scheduled` 幂等自动派发 + 公开透出 `turnoverMultiplier` + `RechargePage.vue` 未首充包赔角标 + Admin 独立配置 Tab；
   - 支付通道 1h 熔断：`FinancePayChannelHealthJob`（5 分钟巡检、UTC 时间、降权至 1 + 熔断 + 冷却防抖 TG 告警优雅降级 + 恢复还原原权重）+ 1h 熔断配置弹窗；
   - 代理下级筛单（`FIRST_RECHARGED`/`INACTIVE_7D`）与专属导师入口（三端统一 `https://`/`http://`/`tg://` + `host` 非空校验）；
   - 补签卡：监听 `RechargeApprovedEvent`（`REQUIRES_NEW` + `FOR UPDATE` 行锁保护每日上限防并发超发）+ `check-in/makeup` 优先原子扣卡无卡回退扣积分。

---

## 2. 验证结果

| 检查项 | 命令 / 工具 | 结果 |
| :--- | :--- | :--- |
| Flyway `V46` 迁移 | MySQL 8 `flyway_schema_history` | **`installed_rank=46, version=46, success=1`** |
| 后端全量测试 | `mvn -pl app-bootstrap -am test -B` | **`103/103 PASS`**（0 失败 0 错误 0 跳过） |
| H5 多语言门禁 | `node h5-web/scripts/check-i18n.mjs` | **PASS**（5 语种 × **1,031 Keys** 齐平） |
| H5 类型检查与构建 | `vue-tsc --noEmit` + `vite build` | **PASS（0 错误）**（442 modules） |
| Admin 类型检查与构建 | `vue-tsc --noEmit` + `vite build` | **PASS（0 错误）**（1888 modules） |
| 端到端接口验收 | `scripts/verify-batch3-wave2.ps1` | **`12/12 PASS`**（待办计数、BOM CSV 导出、提现批量拒收 `APPROVE`/`PAYOUT`、负盈利配置含 `turnoverMultiplier` 透出、1h 熔断配置、导师 `javascript:` 拦截与 `https://` 放行、配置已复原） |
| 独立 Code Review | `code-reviewer`（2 轮对抗审查） | **`PASS`**（首轮 3 Blocker + 6 Major 全部闭环修复，复审通过） |

---

## 3. 遗留非阻断备注
- `CsvExportHelper` 为预填截断响应头使用 `StringBuilder` 缓存最多 10,000 行；高并发大字段导出后续可演进为流式无缓冲；
- `FinancePayChannelHealthJob` 对原权重手动设为 `0`/`1` 的通道恢复时会还原为 `100`，以及低流量样本 `< minSamples` 需人工恢复熔断；
- `docs/arch/2026-12-31-batch3-wave2-arch.md` §1“19 项配置”实为 20 项（已于本报告更正口径）。
