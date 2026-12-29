# Spec 33: 安全加固、全业务闭环修复与 C 端体验补齐（V30）

## 1. 目标范围
针对全局审计发现的 Critical/High/Medium 安全漏洞、假闭环、前后端契约偏差，以及 C 端体验缺口，完成系统性修复：
1. **安全漏洞与权限加固（Backend）**：
   - **三方无缝钱包回调防绕过**：`StandardSeamlessProviderAdapter` 当 `callbackSecretEnc` 为空且未显式允许测试无密钥模式时拒绝回调；IP 白名单统一走受信任代理校验。
   - **可信代理客户端 IP 解析**：在 `platform-common` 新增 `ClientIpResolver`，仅当 `remoteAddr` 属于受信任代理（默认本地回环 `127.0.0.1`/`::1` 或配置项 `game-next.security.trusted-proxies`）时采信 `X-Forwarded-For`/`X-Real-IP`，统一替换 `AdminIpWhitelistFilter`、`PublicFinanceNotifyController`、`GameCallbackController`。
   - **RBAC `@PreAuthorize` 全覆盖**：补齐 `AdminSafeController`、`AdminMallController`、`AdminActivityController`、`AdminOpsController`、`AdminFinanceController`、`AdminGameController`、`AdminGrowthController` 缺失的方法级 `@PreAuthorize("@perm.has(...)")`，并同步修复 `sys_menu` 中 `member:list` 与 `member:user:list` 不一致。
   - **并发、定时与校验加固**：`SafeService.settleDailyInterest()` 改为事务内 `FOR UPDATE` 行锁防 TOCTOU；新增充值过期自动关单与提现锁单超时释放定时任务；补全 DTO `@DecimalMin` / `@Valid` 校验；`GlobalExceptionHandler` 与 `UploadController` 脱敏异常信息。
2. **业务假闭环与契约修复（Backend + Admin-Web）**：
   - **SuperJackpot 真实闭环**：新增 `GameWinSettledEvent`，在彩票/三方派奖中奖时发布，由 `ActivityEventListener` 匹配 `act_super_jackpot_rule` 自动向 `act_super_jackpot` 写入可领取大奖记录（按 `order_no` 幂等）。
   - **工单 SLA 闭环**：`sys_work_order` 扩展 `category_code` 与 `sla_deadline`；`OpsService.createWorkOrder` 读取 `ops_work_order_config` 计算 SLA 截止时间并写入自动回复话术。
   - **UTR 统计字段对齐**：修正 `admin-web` `ReplenishmentView.vue` / `api/ops.ts` 读取 `approvedAmount` 与后端 `ReplenishmentPageResp` 一致。
3. **C 端体验补齐（H5-Web + H5 Backend）**：
   - **TRX_WINGO 区块哈希溯源**：`H5GameController` 在 `TRX_WINGO` 开奖走势返回 `blockHeight` 与 `blockHash`，`LotteryPage.vue` 展示区块高度与哈希（支持一键复制）。
   - **C 端自助服务页（`/self-service`）**：新增 `SelfServicePage.vue` 与 `H5OpsController` 自助 UTR 掉单补单提交与进度查询接口（`POST/GET /api/v1/h5/ops/replenishments`，严格从当前登录态获取 `userId`）。
