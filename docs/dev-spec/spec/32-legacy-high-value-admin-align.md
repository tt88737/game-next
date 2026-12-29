# Spec 32: 旧版后台高价值运营刚需补齐（V29）

## 1. 背景与目标
针对旧版后台（277 目录）与新版 `admin-web` 差异盘点中识别出的 6 项高价值运营刚需，完成从数据库迁移、后端管理 API 到 B 端 Vue 管理页面的 1:1 对齐补齐：
1. **三方游戏分类型注单明细**（`/game/third-bets`）：支持按游戏分类（Slot / Crash / Mines / Fishing / Live / Sports / Chess）、厂商、会员、局号查询三方单笔注单与无缝交易流水。
2. **三方余额批量回收**（`/game/balance-recovery`）：支持查询 Transfer 模式下滞留在三方场馆的会员余额，单笔或批量回收归集至主钱包，并记录完整回收审计台账。
3. **波场区块哈希开奖溯源**（`/game/trx-blocks`）：支持查询 `TRX_WINGO` 期号对应的 TRON 区块高度、区块哈希与开奖时间，提供可追溯的链上开奖凭证。
4. **批量导入发放优惠与赠送台账**（`/finance/manual-discounts`）：支持批量录入/CSV 导入发放优惠彩金（含打码倍数设置）及独立赠送台账审计查询。
5. **客服 UTR 掉单补单与工单配置**（`/ops/replenishment`）：支持 UTR 掉单补单申请、审核入账、补单统计汇总及工单分类/SLA 规则配置。
6. **超级大奖后台配置与领奖记录**（`/activity/super-jackpot`）：补齐 `act_super_jackpot` 的触发规则配置（最低投注、最低倍数、奖金）及中奖领取记录查询。

## 2. 数据库变更（`V29__init_legacy_high_value_admin.sql`）
- 新增 `game_third_wallet_balance`：三方场馆滞留余额表（支持 Transfer 模式测试与回收）。
- 新增 `game_third_recovery_log`：三方余额回收记录表。
- 新增 `finance_discount_gift_record`：批量优惠发放与赠送独立台账表。
- 新增 `ops_replenishment_record`：客服 UTR 掉单补单记录表。
- 新增 `ops_work_order_config`：工单分类与 SLA 配置表。
- 新增 `act_super_jackpot_rule`：超级大奖触发规则配置表。
- 菜单与权限种子：`sys_menu` 新增菜单 ID `72`–`77` 及按钮权限 ID `148`–`153`，并授权 `role_id = 1`。

## 3. 后端接口契约
- `AdminGameController`（`/api/v1/admin/game`）：
  - `GET /third/bets`
  - `GET /third/txs`
  - `GET /third/stranded-balances`
  - `POST /third/recover-balance`
  - `GET /third/recovery-logs`
  - `GET /lottery/trx-blocks`
- `AdminFinanceController`（`/api/v1/admin/finance`）：
  - `GET /discounts`
  - `POST /discounts/batch-grant`
- `AdminOpsController`（`/api/v1/admin/ops`）：
  - `GET /replenishments`
  - `POST /replenishments`
  - `POST /replenishments/{id}/audit`
  - `GET /work-order-configs`
  - `POST /work-order-configs`
  - `DELETE /work-order-configs/{id}`
- `AdminActivityController`（`/api/v1/admin/activity`）：
  - `GET /super-jackpot/rules`
  - `POST /super-jackpot/rules`
  - `DELETE /super-jackpot/rules/{id}`
  - `GET /super-jackpot/records`
