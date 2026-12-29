# Spec 41: 三方游戏 Transfer 统一调度底座与第一批 6 大核心流量厂商

## 1. 目标范围
1. **数据库迁移（`V37__init_third_game_transfer_engine.sql`）**：
   - 新增 `game_third_pull_cursor`（各厂商定时拉单游标表）。
   - 新增 `game_third_transfer_order`（Transfer 上下分订单与查单状态表）。
   - 向 `game_provider` 幂等补齐旧版全部 20 家真实三方厂商元数据（默认 `wallet_mode = 'TRANSFER'`、`status = 0`，无硬编码密钥）。
2. **Transfer 统一调度底座（`module-game`）**：
   - 新增 `TransferGameAdapter` 接口与模型（`TransferResult`, `ThirdGameCatalogItem`, `ThirdGameOrderItem`, `ThirdLaunchContext`）及 `TransferGameRegistry`。
   - 新增 `TransferGameOrchestrator`：统一接管建号、余额查询、进场带入上分、退场/提现前回收下分（联动 `game_third_wallet_balance` 与 `WalletMutationApi`）、游标定时拉单（写 `game_third_round` 并发布 `BetSettledEvent` & `GameWinSettledEvent`）及每厂商代理支持。
   - `AdminGameController` 新增：`POST /api/v1/admin/game/providers/{code}/sync-games`、`POST /api/v1/admin/game/providers/{code}/pull-orders`、`POST /api/v1/admin/game/providers/{code}/test-connection`。
3. **第一批 6 大核心厂商适配器（参考旧版 `*Strategy.java` 协议，零硬编码密钥）**：
   - `JiliTransferAdapter`（`JILI`：KeyG UTC-4 `yyMMd` + MD5）
   - `SpribeTransferAdapter`（`SPRIBE`：`/Player/Register`, `/Player/GetBalance`, `/Transaction/PerformTransfer` 等）
   - `Cq9TransferAdapter`（`CQ9`：`/gameboy/player/...` Bearer Token）
   - `JdbTransferAdapter`（`JDB`：AES-128-CBC 加密 `x` 参数）
   - `EvoTransferAdapter`（`EVO`：`/api/ecashier` `RWA`/`ECR`/`EDB`/`TRI` + `/api/gamehistory/v1/casino/games`）
   - `PgTransferAdapter`（`PG_SOFT`：兼容 Seamless 与 Transfer 扩展）
4. **B 端管理后台（`admin-web`）**：
   - `game/providers/index.vue` 新增「同步游戏目录」、「手动拉取注单」、「连通性测试」按钮与 Transfer 扩展配置（`memberPrefix`、`proxy`、`pullEnabled`、`dryRun`）。
