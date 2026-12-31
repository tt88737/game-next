# Game Next 波次 2（Spec 52）架构与前后端接口契约

- **文档路径**：`docs/arch/2026-12-31-batch3-wave2-arch.md`
- **对应 PRD**：`docs/prd/product-discovery-batch3.md`（提案 #3：B 端运营提效 + 提案 #4：Batch 2 商业闭环收口 + D-15 视觉微调）
- **状态**：`Ready for Implementation`（门禁 2 通过）
- **基线**：`main` commit `dd545fd`（Flyway 最新版本已确认 `V45`，本波次为 `V46`）

---

## 1. 数据库迁移：`V46__batch3_wave2_ops_efficiency_and_growth_loop.sql`

兼容 **MySQL 8.0** 与 **H2 2.x**（时间统一 `CURRENT_TIMESTAMP`，`sys_config` 使用 `INSERT ... SELECT ... FROM (SELECT 1 AS dummy) t WHERE NOT EXISTS (...)` 幂等写入，不重复建已存在列）：

1. `member_user` 新增 `makeup_cards INT NOT NULL DEFAULT 0`；
2. 新建 `act_makeup_card_log`（`id`, `user_id`, `biz_type`, `biz_key`, `delta`, `balance_after`, `remark`, `create_time`，唯一键 `uk_makeup_card_biz(user_id, biz_type, biz_key)`，索引 `idx_makeup_card_user_time(user_id, create_time)`）；
3. `finance_pay_channel` 新增 `success_rate_1h DECIMAL(5,2) NULL`、`degraded_from_weight INT NULL`、`last_alert_at TIMESTAMP NULL`；
4. `finance_withdraw_order` 新增 `risk_status VARCHAR(16) NOT NULL DEFAULT 'NORMAL'`、`risk_remark VARCHAR(255) NOT NULL DEFAULT ''`；
5. `sys_config` 幂等预置 19 项配置（归属 `activity`、`finance`、`growth`、`ops` 组，绝不冲突 `MANAGED_SITE_GROUPS`）：
   - `first_recharge_loss_back_enabled` (`1`), `first_recharge_loss_back_rate` (`0.10`), `first_recharge_loss_back_max` (`188.00`), `first_recharge_loss_back_min_recharge` (`100.00`), `first_recharge_loss_back_min_loss` (`50.00`), `first_recharge_loss_back_turnover_multiplier` (`1.00`), `first_recharge_loss_back_auto_payout_enabled` (`1`)
   - `pay_channel_circuit_1h_enabled` (`1`), `pay_channel_circuit_1h_min_rate` (`60.00`), `pay_channel_circuit_1h_min_samples` (`10`), `pay_channel_circuit_1h_cooldown_minutes` (`30`), `pay_channel_circuit_tg_alert_enabled` (`1`), `pay_channel_circuit_tg_chat_id` (`''`)
   - `agent_mentor_enabled` (`0`), `agent_mentor_label` (`'专属导师一对一扶持'`), `agent_mentor_url` (`''`)
   - `checkin_makeup_card_min_recharge` (`200.00`), `checkin_makeup_card_daily_limit` (`1`), `checkin_makeup_score_cost` (`50`)
   - `admin_todo_poll_interval_seconds` (`30`)

---

## 2. 轻量实时待办角标与提示音 API 契约

- `GET /api/v1/admin/dashboard/pending-counts`（`@PreAuthorize("hasRole('ADMIN')")`，按模块权限收敛计数，无权限项返回 `0`）：
  - 返回 `PendingCountsVO`：`pendingRechargeCount`、`pendingWithdrawCount`、`pendingReplenishCount`、`pendingWorkOrderCount`、`circuitOpenChannelCount`、`totalPendingCount`、`pollIntervalSeconds`、`serverTime`（UTC ISO-8601）。
- `DashboardReportVO` 同步追加 `circuitOpenChannelCount`。
- 管理端 `src/stores/pendingTodos.ts`：全局 30s 轮询（取后端 `pollIntervalSeconds` 钳制 `10~300s`），`document.visibilitychange` 隐藏暂停、恢复可见即拉 1 次；侧边栏动态红点角标；顶栏 Web Audio 合成双音提示开关（**默认静音**，仅 `soundEnabled && !isFirstFetch && anyDelta > 0` 时播放）。
- **D-15**：`TagsView.vue` 左右溢出渐变遮罩与长标签宽度保护；工作台待办卡片移除右上角冗余重复数字；新增熔断通道告警卡片；加深浅色模式快捷入口文字对比度。

---

## 3. 8 类高频表服务端流式 CSV 导出契约（9 端点）

- `platform-common` 新增 `CsvExportHelper`：UTF-8 BOM (`\uFEFF`)、分批 500 行流式写入、按 `site_timezone` 格式化时间、**CSV 公式注入防护**（非纯数值字符串以 `=`, `+`, `-`, `@`, `\t`, `\r` 开头一律前置 `'`）、单次上限 `10000` 行（响应头 `X-Export-Truncated` / `X-Export-Total`）、`@AuditLog` + `@PreAuthorize`。
- 端点列表：
  1. `GET /api/v1/admin/finance/recharge/export` (`finance:recharge:list`)
  2. `GET /api/v1/admin/finance/withdraw/export` (`finance:withdraw:list`)
  3. `GET /api/v1/admin/finance/ledger/export` (`finance:ledger:list`)
  4. `GET /api/v1/admin/member/export` (`member:user:list`，手机号/邮箱脱敏)
  5. `GET /api/v1/admin/game/lottery/bets/export` (`game:bet:list`)
  6. `GET /api/v1/admin/game/third/bets/export` (`game:thirdbet:list`)
  7. `GET /api/v1/admin/ops/replenishments/export` (`ops:replenish:list`)
  8. `GET /api/v1/admin/member/risk/blacklist/export` (`member:risk:list`)
  9. `GET /api/v1/admin/system/audit-logs/export` (`hasRole('ADMIN')`)

---

## 4. 6 大高频页批量操作 API 契约

- 统一限制 `size <= 100`、单条事务隔离、返回 `BatchActionResultVO`（`{ total, successCount, failCount, results: [{ id, success, message }] }`）、标注 `@AuditLog` + `@PreAuthorize`。
  1. `POST /api/v1/admin/member/batch-action` (`FREEZE` / `UNFREEZE` / `BLACKLIST`)
  2. `POST /api/v1/admin/finance/recharge/batch-action` (`APPROVE` / `REJECT`，驳回必填备注)
  3. `POST /api/v1/admin/finance/withdraw/batch-action` (`WATCH` / `UNWATCH` / `REJECT` — **安全红线：严禁批量通过/批量打款**)
  4. `POST /api/v1/admin/game/third/catalog/batch-status` (`status: 0 | 1`)
  5. `POST /api/v1/admin/ops/replenishments/batch-audit` (`APPROVE` / `REJECT`)
  6. `POST /api/v1/admin/member/risk/same-device/batch-action` (`BLACKLIST_ACTIVITY` / `BLACKLIST_BETTING` / `BLACKLIST_BOTH` / `FREEZE_WITHDRAW_WATCH`；`MemberRiskService` 扩展允许 `WITHDRAW` 黑名单类型并在提现下单处拦截/标红提示)

---

## 5. Batch 2 商业闭环收口契约

1. **首充负盈利兜底**：
   - `GET/PUT /api/v1/admin/activity/first-loss-back/config` + `POST /api/v1/admin/activity/first-loss-back/run-auto-payout`；
   - `@Scheduled(cron = "0 15 * * * ?")` 幂等自动派发（打码倍数取配置 `turnoverMultiplier`）；
   - `H5PublicConfigController` 透出 `firstLossBack`；`RechargePage.vue` 未首充玩家展示「首充无忧 / 亏损包赔」角标；`admin-web/src/views/activity/rules/index.vue` 新增独立可视化配置 Tab。
2. **支付通道 1h 成功率自动熔断 + TG 告警**：
   - `FinancePayChannelHealthJob`（5 分钟巡检，UTC 时间）；样本量 `>= minSamples` 且 `successRate1h < minRate` 时降权至 `1` 并开启熔断 + 冷却防抖调用 `NotifySendApi`（TG 无 token 时 mock 降级不报错）；恢复/重置熔断还原 `degraded_from_weight`；
   - `GET/PUT /api/v1/admin/finance/channels/circuit-config`；`finance/channels/index.vue` 展示 1h 成功率徽章与配置弹窗。
3. **代理下级筛单 + 专属导师入口**：
   - `GET /api/v1/h5/growth/team/subordinates` 新增可选 `filter`（`ALL` / `DIRECT` / `PENDING_FIRST_RECHARGE` / `FIRST_RECHARGED` / `INACTIVE_7D`）；`SubordinateItemVO` 可选追加 `lastLoginTime`、`firstRecharged`；
   - `GET/PUT /api/v1/admin/ops/agent-mentor-config`；`H5PublicConfigController` 透出 `agentMentor`（URL 安全白名单校验）；`PromotionPage.vue` 增加「已首充」「近 7 日沉默」筛选胶囊与专属导师按钮。
4. **补签卡优先消耗 + 充值达标送卡**：
   - 监听 `RechargeApprovedEvent`（`AFTER_COMMIT` + 独立事务，幂等写入 `act_makeup_card_log` 并原子 +1）；
   - `check-in/info` 追加 `makeupCards`、`makeupScoreCost`、`makeupCardMinRecharge`、`makeupCardDailyLimit`、`makeupCardGrantedToday`；
   - `check-in/makeup` 原子优先扣卡（`scoreCost=0, usedMakeupCard=true`），无卡回退扣积分。

---

## 6. 三路零重叠并行开发文件边界

- **Backend**：`backend/**`
- **Admin**：`admin-web/**`
- **H5**：`h5-web/**`（新增文案必须同步对齐 5 语种，`node scripts/check-i18n.mjs` 必过）
