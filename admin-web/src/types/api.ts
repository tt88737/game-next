import type { BankSnapshot } from '@/utils/format'

/**
 * 后端统一响应包装体
 */
export interface Result<T = unknown> {
  code: number
  message: string
  data: T
}

/**
 * 标准扁平分页请求参数
 */
export interface PageQuery {
  pageNo: number
  pageSize: number
}

/**
 * 标准分页响应结构
 */
export interface PageResult<T> {
  list?: T[]
  records?: T[]
  total: number
  pageNo: number
  pageSize: number
}

/**
 * 管理员登录请求与响应
 */
export interface AdminLoginParams {
  username: string
  password: string
  totpCode?: string
}

export interface AdminBindTotpLoginParams {
  bindToken: string
  totpCode: string
}

export interface AdminUserInfo {
  id: string | number
  username: string
  nickname?: string
  status?: number
  roles?: string[]
  permissions?: string[]
}

export interface AdminProfileRecord {
  id: string | number
  username: string
  nickname?: string
  roles?: string[]
  roleCodes?: string[]
  totpBound?: boolean
  totpEnabled?: boolean | number
  require2faHighRisk?: boolean
  highRiskRoleWithout2fa?: boolean
  createTime?: string
}

export interface UpdateAdminProfileParams {
  nickname: string
}

export interface ChangeAdminPasswordParams {
  oldPassword: string
  newPassword: string
}

export interface AdminLoginResponse {
  token?: string
  needTotpBind?: boolean
  needTotpCode?: boolean
  bindToken?: string
  totpSecret?: string
  otpauthUrl?: string
  userId?: string | number
  username?: string
  nickname?: string
  roles?: string[]
  permissions?: string[]
  userInfo?: AdminUserInfo
}

/**
 * 动态菜单项
 */
export interface AdminMenuItem {
  id: string | number
  parentId?: string | number | null
  menuName?: string
  name?: string
  title?: string
  path: string
  icon?: string
  component?: string
  sortOrder?: number
  sort?: number
  children?: AdminMenuItem[]
}

/**
 * 系统用户与角色
 */
export interface SysUser {
  id: string | number
  username: string
  nickname: string
  status: number
  roleIds?: Array<string | number>
  roleNames?: string[]
  totpBound?: boolean
  totpEnabled?: boolean | number
  hasTotpSecret?: boolean
  createTime?: string
}

export interface AdminGoogleAuthSwitchResponse {
  enabled: boolean
}

export interface AdminUserTotpSetupResponse {
  secret?: string
  totpSecret?: string
  otpauthUrl: string
}

export interface CreateSysUserParams {
  username: string
  password: string
  nickname: string
  status: number
  roleIds: Array<string | number>
}

export interface UpdateSysUserParams {
  nickname: string
  roleIds: Array<string | number>
}

export interface SysRole {
  id: string | number
  roleCode: string
  roleName: string
  remark?: string
  status?: number
  createTime?: string
}

export interface CreateSysRoleParams {
  roleCode: string
  roleName: string
  status: number
  remark?: string
}

export interface UpdateSysRoleParams {
  roleCode?: string
  roleName: string
  status: number
  remark?: string
}

export interface SysMenuNode {
  id: string | number
  parentId?: string | number | null
  menuName: string
  path?: string
  component?: string
  icon?: string
  permission?: string
  menuType: number
  sortOrder?: number
  visible?: number
  createTime?: string
  children?: SysMenuNode[]
}

export interface CreateSysMenuParams {
  parentId: string | number
  menuName: string
  path?: string
  component?: string
  icon?: string
  permission?: string
  menuType: number
  sortOrder: number
  visible: number
}

export type UpdateSysMenuParams = CreateSysMenuParams

export interface SysConfigRecord {
  id: string | number
  configKey: string
  configName: string
  configValue: string
  configGroup?: string
  remark?: string
  updateTime?: string
  createTime?: string
}

export interface CreateSysConfigParams {
  configKey: string
  configName: string
  configValue: string
  configGroup?: string
  remark?: string
}

export interface UpdateSysConfigParams {
  configName: string
  configValue: string
  configGroup?: string
  remark?: string
}

/**
 * 系统操作审计日志记录（status: 1成功 / 0失败）
 */
export interface SysAuditLogRecord {
  id: string | number
  operatorId?: string | number | null
  operatorName?: string | null
  module: string
  action: string
  targetType?: string | null
  targetId?: string | null
  hasSnapshot?: boolean
  rollbackOfId?: string | number | null
  requestMethod?: string | null
  requestUri?: string | null
  requestParams?: string | null
  clientIp?: string | null
  status: number
  errorMsg?: string | null
  costMs?: number | null
  createTime: string
}

export interface SysAuditLogPageQuery extends PageQuery {
  operatorName?: string
  module?: string
  status?: number | ''
  targetType?: string
  targetId?: string
  hasSnapshot?: boolean | ''
}

export interface AuditDiffField {
  field: string
  path?: string
  beforeValue?: unknown
  afterValue?: unknown
  before?: unknown
  after?: unknown
  changeType?: 'ADDED' | 'REMOVED' | 'MODIFIED' | 'UNCHANGED' | string
  maskedSecret?: boolean
  masked?: boolean
  isSecret?: boolean
}

export interface SysAuditLogDiffVO {
  auditLogId?: string | number
  id?: string | number
  targetType?: string | null
  targetId?: string | null
  action?: string | null
  module?: string | null
  operatorName?: string | null
  createTime?: string | null
  rollbackOfId?: string | number | null
  hasSnapshot?: boolean
  canRollback?: boolean
  cannotRollbackReason?: string | null
  diffs?: AuditDiffField[]
  fields?: AuditDiffField[]
  beforeJson?: string | null
  afterJson?: string | null
  preservedSecretKeys?: string[]
  preservedSecretFields?: string[]
}

export interface AuditLogRollbackParams {
  confirm: boolean
  reason: string
  totpCode?: string
}

export interface AuditLogRollbackResult {
  newAuditLogId?: string | number
  auditLogId?: string | number
  rollbackOfId?: string | number
  targetType?: string
  targetId?: string
  preservedSecretFields?: string[]
  message?: string
}

/**
 * 会员列表与钱包信息
 */
export interface MemberRecord {
  id: string | number
  account: string
  nickname?: string
  groupId?: string | number | null
  groupName?: string | null
  status: number
  isTest?: number
  totpEnabled?: number | boolean
  balance: string | number
  frozenBalance: string | number
  requiredTurnover?: string | number
  createTime?: string
}

export interface UpdateMemberTestFlagParams {
  isTest: number
}

export interface ManualAdjustParams {
  userId: string | number
  adjustType: 'ADD' | 'SUB'
  amount: string
  remark: string
}

/**
 * 充值审核订单（status: 0待确认 / 1已入账 / 2已驳回）
 */
export interface RechargeOrder {
  id: string | number
  orderNo: string
  userId: string | number
  memberAccount?: string
  amount: string | number
  channelName: string
  status: number
  auditBy?: string
  auditTime?: string
  remark?: string
  riskStatus?: string | null
  riskRemark?: string | null
  createTime: string
}

/**
 * 提现审核订单（status: 0待审核 / 1已通过 / 2已驳回 / 3出款中 / 4出款成功 / 5出款失败）
 */
export interface WithdrawOrder {
  id: string | number
  orderNo: string
  userId: string | number
  memberAccount?: string
  bankCardId?: string | number
  bankSnapshotJson?: string
  bankSnapshot?: BankSnapshot | null
  amount: string | number
  feeAmount?: string | number
  actualAmount?: string | number
  channelId?: string | number | null
  channelCode?: string | null
  thirdPartyOrderNo?: string | null
  status: number
  lockAdminId?: string | number | null
  lockAdminName?: string | null
  lockedAt?: string | null
  auditBy?: string
  auditTime?: string
  remark?: string
  riskStatus?: string | null
  riskRemark?: string | null
  createTime: string
}

/**
 * 自动出款规则配置
 */
export interface AutoWithdrawConfig {
  enabled: boolean
  maxAmount: number | string
}

export interface AuditActionParams {
  remark?: string
}

/**
 * 钱包账变流水
 */
export interface WalletLedgerRecord {
  id: string | number
  ledgerNo: string
  userId: string | number
  memberAccount?: string
  bizType: string
  bizOrderNo?: string
  delta: string | number
  balanceBefore: string | number
  balanceAfter: string | number
  remark?: string
  createTime: string
}

/**
 * 彩票期号记录（status: 0开盘 / 1封盘 / 2已开奖）
 */
export interface LotteryIssueRecord {
  id: string | number
  gameKind: string
  roomCode: string
  issueNo: string
  status: number
  presetResult?: string | null
  drawResult?: string | null
  drawDetailJson?: string | null
  openTime?: string
  closeTime?: string
  drawTime?: string
}

export interface PresetLotteryIssueParams {
  presetResult: string
}

/**
 * 彩票注单记录（status: 0待开奖 / 1已中奖 / 2未中奖）
 */
export interface LotteryBetRecord {
  id: string | number
  orderNo: string
  userId: string | number
  memberAccount?: string
  gameKind: string
  roomCode: string
  issueNo: string
  playCode: string
  betContent: string
  betAmount: string | number
  feeAmount: string | number
  realBetAmount: string | number
  odds: string | number
  winAmount: string | number
  status: number
  createTime: string
  settleTime?: string | null
}

/**
 * 游戏大类记录（status: 1启用 / 0停用）
 */
export interface GameCategoryRecord {
  id: string | number
  categoryCode: string
  categoryName: string
  iconUrl?: string | null
  sortOrder?: number
  status: number
  createTime?: string
  updateTime?: string
}

export interface CreateGameCategoryParams {
  categoryCode: string
  categoryName: string
  iconUrl?: string
  sortOrder?: number
  status: number
}

export interface UpdateGameCategoryParams {
  categoryCode?: string
  categoryName: string
  iconUrl?: string
  sortOrder?: number
  status: number
}

export type GameWalletMode = 'SEAMLESS' | 'TRANSFER'

/**
 * 三方游戏厂商记录（status: 1启用 / 0停用）
 */
export interface GameProviderRecord {
  id: string | number
  providerCode: string
  providerName: string
  walletMode?: GameWalletMode | string | null
  apiGateway?: string | null
  merchantCode?: string | null
  appId?: string | null
  apiSecret?: string | null
  callbackSecret?: string | null
  ipWhitelist?: string | null
  currency?: string | null
  lang?: string | null
  extConfig?: string | null
  feeRate?: string | number
  sortOrder?: number
  status: number
  remark?: string | null
  createTime?: string
  updateTime?: string
}

export interface CreateGameProviderParams {
  providerCode: string
  providerName: string
  walletMode?: string
  apiGateway?: string
  merchantCode?: string
  appId?: string
  apiSecret?: string
  callbackSecret?: string
  ipWhitelist?: string
  currency?: string
  lang?: string
  extConfig?: string
  feeRate?: string | number
  sortOrder?: number
  status: number
  remark?: string
}

export interface UpdateGameProviderParams {
  providerCode?: string
  providerName: string
  walletMode?: string
  apiGateway?: string
  merchantCode?: string
  appId?: string
  apiSecret?: string
  callbackSecret?: string
  ipWhitelist?: string
  currency?: string
  lang?: string
  extConfig?: string
  feeRate?: string | number
  sortOrder?: number
  status: number
  remark?: string
}

/**
 * 三方厂商 Transfer 运维操作请求与响应（Spec 41）
 */
export interface PullProviderOrdersParams {
  startTime?: string
  endTime?: string
}

export interface ProviderActionResult {
  syncedCount?: number
  pulledCount?: number
  createdCount?: number
  updatedCount?: number
  settledCount?: number
  total?: number
  ok?: boolean
  connected?: boolean
  message?: string
  latencyMs?: number
  providerCode?: string
  cursor?: string
  [key: string]: unknown
}

/**
 * 三方游戏目录记录（status: 1正常 / 0维护中）
 */
export interface ThirdGameCatalogRecord {
  id: string | number
  gameCode: string
  externalGameId?: string | null
  providerCode: string
  categoryCode: string
  gameName: string
  coverUrl?: string | null
  supportDemo?: number | boolean
  status: number
  sortOrder?: number
}

export interface CreateThirdGameCatalogParams {
  gameCode: string
  externalGameId?: string
  providerCode: string
  categoryCode: string
  gameName: string
  coverUrl?: string
  supportDemo?: number
  status: number
  sortOrder?: number
}

export interface UpdateThirdGameCatalogParams {
  gameCode?: string
  externalGameId?: string
  providerCode: string
  categoryCode: string
  gameName: string
  coverUrl?: string
  supportDemo?: number
  status: number
  sortOrder?: number
}

/**
 * 三方游戏 API 故障日志记录
 */
export interface ThirdApiErrorLogRecord {
  id: string | number
  providerCode: string
  apiAction: string
  direction: 'OUTBOUND' | 'INBOUND' | string
  requestUrl?: string | null
  traceId?: string | null
  userId?: string | number | null
  roundOrderNo?: string | null
  httpStatus?: number | null
  errorCode?: string | null
  errorMsg?: string | null
  requestBody?: string | null
  responseBody?: string | null
  latencyMs?: number | null
  alertStatus?: number | string | null
  createTime?: string
}

export interface UpdateThirdCatalogStatusParams {
  status: number
}

/**
 * 彩票房间配置记录（status: 1启用 / 0停用）
 */
export interface GameLotteryRoomConfigRecord {
  id: string | number
  gameKind: string
  roomCode: string
  roomName?: string
  intervalSeconds?: number
  closeBeforeSeconds: number
  status: number
  sortOrder?: number
  updateTime?: string
}

export interface UpdateLotteryRoomParams {
  roomName: string
  closeBeforeSeconds: number
  status: number
  sortOrder?: number
}

/**
 * 彩票玩法赔率与限红配置记录（status: 1启用 / 0停用）
 */
export interface GameLotteryPlayConfigRecord {
  id: string | number
  gameKind: string
  playCode: string
  playName?: string
  betOption?: string
  odds: string | number
  minBet: string | number
  maxBet: string | number
  periodMaxBet: string | number
  status: number
  sortOrder?: number
  updateTime?: string
}

export interface UpdateLotteryPlayParams {
  playName: string
  odds: string | number
  minBet: string | number
  maxBet: string | number
  periodMaxBet: string | number
  status: number
  sortOrder?: number
}

export interface BatchUpdateLotteryPlaysParams {
  ids: Array<string | number>
  minBet?: number
  maxBet?: number
  periodMaxBet?: number
  status?: number
}

export interface SyncLotteryPlaysParams {
  sourceGameKind: string
  targetGameKind: string
}

/**
 * 代理返佣记录
 */
export interface RebateRecord {
  id: string | number
  orderNo: string
  beneficiaryId: string | number
  beneficiaryAccount?: string
  fromUserId: string | number
  fromAccount?: string
  distance: number
  gameKind?: string
  betAmount: string | number
  rebateRate: string | number
  rebateAmount: string | number
  createTime: string
}

/**
 * VIP 等级配置记录（VIP0~10）
 */
export interface VipConfigRecord {
  levelId: number
  levelName: string
  requiredExp: number | string
  upgradeBonus: string | number
  weeklyBonus: string | number
  monthlyBonus: string | number
  washRate: string | number
}

/**
 * 会员 VIP 升级日志
 */
export interface VipLogRecord {
  id: string | number
  userId: string | number
  memberAccount?: string
  sourceType: string
  sourceOrderNo?: string
  expDelta: number | string
  expAfter: number | string
  levelBefore: number
  levelAfter: number
  createTime: string
}

/**
 * 会员洗码领取记录
 */
export interface WashRecord {
  id: string | number
  orderNo: string
  userId: string | number
  memberAccount?: string
  betAmount: string | number
  washRate: string | number
  washAmount: string | number
  vipLevel: number
  createTime: string
}

/**
 * 每日签到记录
 */
export interface CheckInRecord {
  id: string | number
  bizNo?: string
  orderNo?: string
  userId: string | number
  memberAccount?: string
  periodKey?: string
  gearNo: number
  rewardAmount: string | number
  createTime: string
}

/**
 * 新会员礼包审核记录（status: 2审核中 / 3待领取 / 4已拒绝 / 5已领取）
 */
export interface NewUserGiftRecord {
  id: string | number
  userId: string | number
  memberAccount?: string
  gearNo: number
  gearName?: string
  requiredBet?: string | number
  rewardAmount: string | number
  status: number
  remark?: string
  auditBy?: string
  auditTime?: string
  claimTime?: string
  createTime: string
}

/**
 * 锦标赛名次奖励阶梯项
 */
export interface ChampionshipRewardTier {
  rank: number
  rate: number
}

/**
 * 锦标赛活动记录
 */
export interface ChampionshipRecord {
  id: string | number
  title: string
  prizePool?: string | number
  rewardPool?: string | number
  rewardTiersJson?: string | null
  fillVirtualBots?: boolean | number | null
  status?: number
  startTime: string
  endTime: string
  createTime?: string
}

export interface CreateChampionshipParams {
  title: string
  prizePool: string | number
  startTime: string
  endTime: string
  rewardTiersJson?: string
  fillVirtualBots?: boolean
}

/**
 * 积分商城商品与夺宝活动（kind: 1实物兑换 / 2夺宝活动；status: 0上架/进行中 / 1下架/已开奖）
 */
export interface MallProductRecord {
  id: string | number
  title: string
  kind: number
  coverUrl?: string
  scoreCost: number
  stock: number
  taskNum?: number
  soldNum?: number
  prizeCash?: string | number
  presetCode?: string
  winCode?: string
  winnerUserId?: string | number
  winnerAccount?: string
  status: number
  createTime?: string
}

export interface CreateMallProductParams {
  title: string
  kind: number
  scoreCost: number
  stock?: number
  taskNum?: number
  prizeCash?: string | number
  presetCode?: string
  coverUrl?: string
}

/**
 * 积分商城兑换与夺宝订单（status: 0待发货/参与中 / 1已发货/已开奖）
 */
export interface MallOrderRecord {
  id: string | number
  orderNo: string
  userId: string | number
  memberAccount?: string
  productId: string | number
  productTitle?: string
  kind: number
  quantity?: number
  scoreSpent: number
  ticketCodes?: string
  receiverInfo?: string
  status: number
  shipBy?: string
  shipTime?: string
  remark?: string
  createTime: string
}

export interface ShipMallOrderParams {
  remark?: string
  trackingNo?: string
}

/**
 * 保险箱流水记录（recordType: TRANSFER_IN / TRANSFER_OUT / INTEREST）
 */
export interface SafeRecord {
  id: string | number
  bizNo: string
  userId: string | number
  memberAccount?: string
  recordType: string
  amount: string | number
  balanceAfter: string | number
  remark?: string
  createTime: string
}

export interface SafeSettleResult {
  settledCount?: number
  totalInterest?: string | number
  settledDate?: string
}

/**
 * 仪表盘汇总指标（今日 / 累计）
 */
export interface DashboardMetrics {
  memberCount?: number
  registerCount?: number
  rechargeAmount?: string | number
  withdrawAmount?: string | number
  validBetAmount?: string | number
  betAmount?: string | number
  payoutAmount?: string | number
  winAmount?: string | number
  netProfit?: string | number
}

export interface DashboardReport {
  today?: DashboardMetrics
  total?: DashboardMetrics
  todayRegisterCount?: number
  totalRegisterCount?: number
  todayMemberCount?: number
  totalMemberCount?: number
  todayRechargeAmount?: string | number
  totalRechargeAmount?: string | number
  todayWithdrawAmount?: string | number
  totalWithdrawAmount?: string | number
  todayValidBet?: string | number
  totalValidBet?: string | number
  todayValidBetAmount?: string | number
  totalValidBetAmount?: string | number
  todayWinAmount?: string | number
  totalWinAmount?: string | number
  todayPayoutAmount?: string | number
  totalPayoutAmount?: string | number
  todayNetProfit?: string | number
  totalNetProfit?: string | number
  pendingRechargeCount?: number
  pendingWithdrawCount?: number
  pendingReplenishCount?: number
  pendingWorkOrderCount?: number
  circuitOpenChannelCount?: number
}

/**
 * 轻量实时待办角标计数响应（Spec 52）
 */
export interface PendingCountsVO {
  pendingRechargeCount: number
  pendingWithdrawCount: number
  pendingReplenishCount: number
  pendingWorkOrderCount: number
  circuitOpenChannelCount: number
  totalPendingCount: number
  pollIntervalSeconds?: number
  serverTime?: string
}

/**
 * 通用批量操作单条结果与汇总（Spec 52）
 */
export interface BatchActionItemResult {
  id: string | number
  success: boolean
  message?: string | null
}

export interface BatchActionResultVO {
  total: number
  successCount: number
  failCount: number
  results: BatchActionItemResult[]
}

/**
 * 运营日报表明细记录
 */
export interface DailyReportRecord {
  statDate?: string
  reportDate?: string
  date?: string
  registerCount?: number
  newMemberCount?: number
  memberCount?: number
  rechargeAmount: string | number
  withdrawAmount: string | number
  validBet?: string | number
  validBetAmount?: string | number
  betAmount?: string | number
  winAmount?: string | number
  payoutAmount?: string | number
  netProfit: string | number
}

/**
 * 代理业绩报表记录
 */
export interface AgentReportRecord {
  userId?: string | number
  agentId?: string | number
  account?: string
  agentAccount?: string
  inviteCode?: string
  vipLevel?: number
  subCount?: number
  subordinateCount?: number
  teamCount?: number
  teamValidBet?: string | number
  teamBetAmount?: string | number
  teamValidBetAmount?: string | number
  validBetAmount?: string | number
  totalEarnedRebate?: string | number
  rebateAmount?: string | number
  totalRebateAmount?: string | number
}

/**
 * 站点公告记录（status: 1启用 / 0停用）
 */
export type NoticeType = 'NORMAL' | 'POPUP_IMAGE' | 'MARQUEE'

export interface SysNoticeRecord {
  id: string | number
  title: string
  content: string
  noticeType?: NoticeType | string
  imageUrl?: string | null
  status: number
  sortOrder?: number
  createTime: string
}

export interface CreateNoticeParams {
  id?: string | number
  title: string
  content: string
  noticeType?: NoticeType | string
  imageUrl?: string
  status: number
  sortOrder?: number
}

export interface UpdateNoticeStatusParams {
  status: number
}

/**
 * 站内信记录（userId: 0 表示全员群发，isRead: 0未读 / 1已读）
 */
export interface SiteMessageRecord {
  id: string | number
  userId: string | number
  memberAccount?: string
  account?: string
  title: string
  content: string
  isRead: number
  createTime: string
}

export interface CreateSiteMessageParams {
  targetAll?: boolean
  account?: string
  userId?: string | number
  title: string
  content: string
}

/**
 * 自助工单记录（status: 0待处理 / 1已回复）
 */
export interface WorkOrderRecord {
  id: string | number
  orderNo: string
  userId: string | number
  account?: string
  memberAccount?: string
  category: string
  content: string
  replyContent?: string | null
  status: number
  replyBy?: string | null
  replyTime?: string | null
  createTime: string
}

export interface ReplyWorkOrderParams {
  replyContent: string
}

/**
 * 支付通道配置记录（status: 1启用 / 0停用）
 */
export type FinanceChannelType = 'BANK' | 'USDT' | 'FAST'
export type FinanceBizScene = 'RECHARGE' | 'WITHDRAW' | 'BOTH'
export type FinanceGatewayCode = 'MOCK' | 'HMAC_STANDARD' | 'LEGACY_CONFIG' | string

/**
 * 预置三方支付商协议模板（Spec 40：28 家旧版支付统一协议引擎）
 */
export interface PaymentProfileRecord {
  profileCode: string
  code?: string
  displayName?: string
  name?: string
  profileName?: string
  rechargePath?: string
  withdrawPath?: string
  queryPath?: string
  contentType?: 'JSON' | 'FORM' | string
  signMode?:
    | 'MD5_ASCII_UPPER'
    | 'MD5_ASCII_LOWER'
    | 'MD5_CONCAT'
    | 'HMAC_SHA256'
    | 'RSA_SHA256'
    | string
  signKeyParam?: string
  signParam?: string
  fieldMapping?: Record<string, string>
  successCode?: string
  defaultApiBaseUrl?: string
  sampleConfig?: Record<string, unknown>
  description?: string
}

export interface FinancePayChannelRecord {
  id: string | number
  channelCode: string
  channelName: string
  channelType: FinanceChannelType
  bizScene?: FinanceBizScene | string | null
  gatewayCode?: FinanceGatewayCode | string | null
  merchantId?: string | null
  apiBaseUrl?: string | null
  gatewayConfigJson?: string | null
  notifyUrl?: string | null
  ipWhitelist?: string | null
  feeRate?: string | number | null
  accountName: string
  accountNo: string
  minAmount: string | number
  maxAmount: string | number
  bonusRate: string | number
  bonusTiersJson?: string | null
  weight?: number | null
  failThreshold?: number | null
  consecutiveFails?: number | null
  circuitOpenUntil?: string | null
  circuitOpen?: boolean | null
  successRate24h?: number | string | null
  successRate1h?: number | string | null
  degradedFromWeight?: number | null
  lastAlertAt?: string | null
  sortOrder: number
  status: number
  remark?: string | null
  updateTime?: string
}

export interface SaveFinancePayChannelParams {
  channelCode: string
  channelName: string
  channelType: FinanceChannelType
  bizScene?: string
  gatewayCode?: string
  merchantId?: string
  apiBaseUrl?: string
  gatewayConfigJson?: string
  notifyUrl?: string
  ipWhitelist?: string
  feeRate?: number | string
  accountName: string
  accountNo: string
  minAmount: number | string
  maxAmount: number | string
  bonusRate: number | string
  bonusTiersJson?: string
  weight?: number
  failThreshold?: number
  sortOrder: number
  status: number
  remark?: string
}

/**
 * 支付三方回调日志记录
 */
export interface FinanceGatewayNotifyLogRecord {
  id: string | number
  notifyId?: string | null
  bizType?: 'RECHARGE' | 'WITHDRAW' | string
  channelCode?: string | null
  orderNo?: string | null
  thirdPartyOrderNo?: string | null
  clientIp?: string | null
  requestHeaders?: string | null
  requestBody?: string | null
  verifyStatus?: number | null
  processStatus?: number | null
  errorMsg?: string | null
  responseBody?: string | null
  createTime?: string
  updateTime?: string
}

/**
 * 活动档位配置记录（status: 1启用 / 0停用）
 */
export type ActCodeType = 'CHECK_IN' | 'FIRST_RECHARGE' | 'NEW_USER'

export interface ActTierConfigRecord {
  id: string | number
  actCode: ActCodeType
  tierNo: number
  tierName: string
  thresholdAmount: string | number
  rewardAmount: string | number
  status: number
  updateTime?: string
}

export interface UpdateActTierConfigParams {
  tierName: string
  thresholdAmount: number | string
  rewardAmount: number | string
  status: number
}

/**
 * 大转盘奖池配置记录（status: 1启用 / 0停用）
 */
export interface ActTurntableSlotRecord {
  id: string | number
  slotNo: number
  label: string
  rewardAmount: string | number
  weight: number
  status: number
  updateTime?: string
}

export interface UpdateActTurntableSlotParams {
  label: string
  rewardAmount: number | string
  weight: number
  status: number
}

/**
 * 代理返佣比例配置记录（status: 1启用 / 0停用）
 */
export interface MemberRebateConfigRecord {
  id: string | number
  levelNo: number
  levelName: string
  rebateRate: string | number
  status: number
  updateTime?: string
}

export interface UpdateMemberRebateConfigParams {
  levelName: string
  rebateRate: number | string
  status: number
}

/**
 * 首页轮播图配置记录（status: 1启用 / 0停用）
 */
export interface OpsBannerRecord {
  id: string | number
  title: string
  imageUrl: string
  linkUrl?: string | null
  sortOrder: number
  status: number
  updateTime?: string
}

export interface SaveOpsBannerParams {
  title: string
  imageUrl: string
  linkUrl?: string
  sortOrder: number
  status: number
}

/**
 * 彩票自动控盘模式
 */
export type LotteryControlMode = 'RANDOM' | 'KILL_PROFIT' | 'TARGET_RATE'

/**
 * 彩票自动控盘配置记录（status: 1启用 / 0停用）
 */
export interface LotteryWinRateConfigRecord {
  id: string | number
  gameKind: string
  controlMode: LotteryControlMode
  targetKillRate: string | number
  minPoolBet: string | number
  status: number
  updateTime?: string
}

export interface UpdateLotteryWinRateParams {
  controlMode: LotteryControlMode
  targetKillRate: string | number
  minPoolBet: string | number
  status: number
}

/**
 * 会员打码量调整模式
 */
export type TurnoverAdjustMode = 'CLEAR' | 'SET' | 'ADD'

export interface AdjustMemberTurnoverParams {
  userId: string | number
  mode: TurnoverAdjustMode
  amount?: string | number
  remark: string
}

/**
 * 口令红包记录（status: 1启用 / 0停用）
 */
export interface ActGiftCodeRecord {
  id: string | number
  batchNo: string
  code: string
  title: string
  rewardAmount: string | number
  totalCount: number
  remainingCount: number
  expireTime: string
  status: number
  createTime?: string
}

export interface CreateGiftCodeParams {
  batchNo?: string
  code: string
  title: string
  rewardAmount: number | string
  totalCount: number
  expireTime: string
  status?: number
}

export interface UpdateGiftCodeStatusParams {
  status: number
}

/**
 * 打码任务类型
 */
export type ActTaskType = 'DAILY' | 'WEEKLY'

/**
 * 打码任务配置记录（status: 1启用 / 0停用）
 */
export interface ActTaskConfigRecord {
  id: string | number
  taskCode: string
  taskType: ActTaskType
  title: string
  targetBet: string | number
  rewardAmount: string | number
  turnoverMultiplier?: string | number
  dailyBudgetLimit?: string | number
  sortOrder: number
  status: number
}

export interface SaveActTaskConfigParams {
  taskCode: string
  taskType: ActTaskType
  title: string
  targetBet: number | string
  rewardAmount: number | string
  turnoverMultiplier?: number | string
  dailyBudgetLimit?: number | string
  sortOrder: number
  status: number
}

/**
 * 亏损救济金阶梯配置记录（status: 1启用 / 0停用）
 */
export interface ActReliefConfigRecord {
  id: string | number
  minLossAmount: string | number
  rewardAmount: string | number
  sortOrder: number
  status: number
}

export interface UpdateActReliefConfigParams {
  minLossAmount: number | string
  rewardAmount: number | string
  sortOrder: number
  status: number
}

/**
 * 推广海报配置记录（status: 1启用 / 0停用）
 */
export interface OpsSharePosterRecord {
  id: string | number
  title: string
  imageUrl: string
  subtitle?: string | null
  sortOrder: number
  status: number
  createdAt?: string
  updatedAt?: string
  createTime?: string
  updateTime?: string
}

export interface SaveOpsPosterParams {
  id?: string | number
  title: string
  imageUrl: string
  subtitle?: string
  sortOrder: number
  status: number
}

/**
 * 国际区号与默认语言配置记录（status: 1启用 / 0停用）
 */
export interface SysAreaCodeRecord {
  id: string | number
  countryName: string
  dialCode: string
  langCode: string
  sortOrder: number
  status: number
  createdAt?: string
  updatedAt?: string
  createTime?: string
  updateTime?: string
}

export interface SaveSysAreaCodeParams {
  id?: string | number
  countryName: string
  dialCode: string
  langCode: string
  sortOrder: number
  status: number
}

/**
 * 会员登录日志记录
 */
export interface MemberLoginLogRecord {
  id: string | number
  userId?: string | number
  username?: string
  account?: string
  loginIp?: string
  ip?: string
  userAgent?: string
  ua?: string
  deviceInfo?: string
  loginStatus?: 'SUCCESS' | 'FAIL' | string
  status?: number
  remark?: string | null
  loginTime?: string
  createTime?: string
  createdAt?: string
}

/**
 * 同 IP 关联排查记录
 */
export interface SameIpGroupRecord {
  ip?: string
  loginIp?: string
  userCount?: number
  accountCount?: number
  usernames?: string[] | string
  accounts?: string[] | string
  lastLoginTime?: string
}

/**
 * 同设备指纹关联排查记录
 */
export interface SameDeviceGroupRecord {
  deviceFp?: string
  deviceFingerprint?: string
  fp?: string
  userCount?: number
  accountCount?: number
  userIds?: Array<number | string>
  usernames?: string[] | string
  accounts?: string[] | string
  lastLoginTime?: string
}

/**
 * 会员黑名单类型
 */
export type MemberBlacklistType = 'ACTIVITY' | 'BETTING' | 'WITHDRAW'

/**
 * 会员黑名单记录
 */
export interface MemberBlacklistRecord {
  id: string | number
  userId?: string | number
  username?: string
  account?: string
  blockType?: MemberBlacklistType
  blacklistType?: MemberBlacklistType
  type?: MemberBlacklistType
  reason?: string | null
  remark?: string | null
  operator?: string | null
  createdBy?: string | null
  createTime?: string
  createdAt?: string
}

export interface CreateMemberBlacklistParams {
  username: string
  blockType: MemberBlacklistType
  reason?: string
}

/**
 * 系统后台 IP 白名单记录
 */
export interface SysIpWhitelistRecord {
  id: string | number
  ipAddress?: string
  ip?: string
  remark?: string | null
  description?: string | null
  createdBy?: string | null
  operator?: string | null
  createTime?: string
  createdAt?: string
}

export interface CreateIpWhitelistParams {
  ip: string
  ipAddress?: string
  remark?: string
}

/**
 * 帮助文章分类
 */
export type HelpArticleCategory = 'GUIDE' | 'ABOUT' | 'PRIVACY'

/**
 * 帮助中心文章记录
 */
export interface OpsHelpArticleRecord {
  id: string | number
  category: HelpArticleCategory
  title: string
  content: string
  sortOrder?: number
  status?: number
  createTime?: string
  createdAt?: string
  updateTime?: string
  updatedAt?: string
}

export interface SaveHelpArticleParams {
  id?: string | number
  category: HelpArticleCategory
  title: string
  content: string
  sortOrder?: number
  status?: number
}

/**
 * 意见反馈记录
 */
export type OpsFeedbackStatus = 'PENDING' | 'REPLIED'

export interface OpsFeedbackRecord {
  id: string | number
  userId?: string | number
  username?: string
  account?: string
  category?: string
  title?: string
  content: string
  contact?: string | null
  replyContent?: string | null
  status: OpsFeedbackStatus | string
  replyBy?: string | null
  replyTime?: string | null
  createTime?: string
  createdAt?: string
}

export interface ReplyFeedbackParams {
  replyContent: string
}

/**
 * 会员已绑定提现账户（银行卡 / USDT / 电子钱包）
 */
export interface MemberBankCardRecord {
  id: string | number
  userId?: string | number
  accountType?: string
  cardType?: string
  bankName?: string
  accountName?: string
  cardNo?: string
  accountNo?: string
  ifscCode?: string | null
  network?: string | null
  isDefault?: number
  createTime?: string
  createdAt?: string
}

/**
 * 会员下级成员记录
 */
export interface MemberSubordinateRecord {
  id?: string | number
  userId?: string | number
  username?: string
  account?: string
  nickname?: string | null
  level?: number
  tier?: number
  totalRecharge?: string | number
  totalBet?: string | number
  status?: number
  createTime?: string
  createdAt?: string
}

/**
 * 推广渠道归因与 ROI 记录（status: 1启用 / 0停用）
 */
export interface OpsChannelRecord {
  id: string | number
  channelCode: string
  channelName?: string
  name?: string
  domainUrl?: string | null
  landingDomain?: string | null
  domain?: string | null
  adCost?: string | number
  costAmount?: string | number
  cost?: string | number
  registerCount?: number
  rechargeTotal?: string | number
  rechargeAmount?: string | number
  totalRecharge?: string | number
  roiPercent?: string | number
  roi?: string | number
  status: number
  createTime?: string
  createdAt?: string
  updateTime?: string
  updatedAt?: string
}

export interface SaveOpsChannelParams {
  id?: string | number
  channelCode: string
  channelName: string
  domainUrl?: string
  adCost?: string | number
  status: number
}

/**
 * 消息通道类型
 */
export type NotifyChannelType = 'SMS' | 'EMAIL' | 'TG_BOT' | string

/**
 * 消息通道配置记录（status: 1启用 / 0停用）
 */
export interface SysNotifyChannelRecord {
  id: string | number
  channelType: NotifyChannelType
  channelName?: string
  name?: string
  endpointConfig?: string | null
  configJson?: string | null
  config?: string | null
  status: number
  createTime?: string
  createdAt?: string
  updateTime?: string
  updatedAt?: string
}

export interface SaveSysNotifyChannelParams {
  id?: string | number
  channelType: NotifyChannelType
  channelName: string
  endpointConfig?: string
  configJson?: string
  status: number
}

export interface TestNotifyChannelParams {
  channelType: NotifyChannelType
  target: string
  content: string
}

export interface TestNotifyChannelResult {
  success?: boolean
  providerMsgId?: string | null
  errorMsg?: string | null
}

/**
 * 消息通道发送记录
 */
export interface SysNotifyLogRecord {
  id: string | number
  channelId?: string | number | null
  channelType: NotifyChannelType
  bizType?: string | null
  target: string
  content: string
  sendStatus?: string
  status?: number | string
  providerMsgId?: string | null
  errorMsg?: string | null
  resultMsg?: string | null
  operator?: string | null
  createTime?: string
  createdAt?: string
}

/**
 * 多维分析报表 - 首/二/三充转化统计对象（对齐后端 AdvancedReportVO.depositTiers）
 */
export interface AdvancedDepositTiers {
  firstDepositUsers?: number
  firstDepositAmount?: string | number
  secondDepositUsers?: number
  secondDepositAmount?: string | number
  thirdPlusDepositUsers?: number
  thirdPlusDepositAmount?: string | number
}

/**
 * 多维分析报表 - 会员活跃留存概览（对齐后端 AdvancedReportVO.retentionSummary）
 */
export interface AdvancedRetentionSummary {
  totalMembers?: number
  activeToday?: number
  active7d?: number
  rechargedMembers?: number
}

/**
 * 多维分析报表 - 保险箱存取与结息日报项（对齐后端 AdvancedReportVO.safeDaily）
 */
export interface AdvancedSafeDailyRecord {
  statDate?: string
  depositAmount?: string | number
  withdrawAmount?: string | number
  interestPaid?: string | number
}

/**
 * 多维分析报表响应体
 */
export interface AdvancedReportResponse {
  depositTiers?: AdvancedDepositTiers | null
  retentionSummary?: AdvancedRetentionSummary | null
  safeDaily?: AdvancedSafeDailyRecord[]
}

/**
 * Cohort 留存队列分析记录
 */
export interface CohortRetentionRecord {
  regDate?: string
  statDate?: string
  date?: string
  regCount?: number
  registerCount?: number
  newUsers?: number
  d1Count?: number | null
  d1Rate?: number | string | null
  d3Count?: number | null
  d3Rate?: number | string | null
  d7Count?: number | null
  d7Rate?: number | string | null
  d14Count?: number | null
  d14Rate?: number | string | null
  d30Count?: number | null
  d30Rate?: number | string | null
}

/**
 * 反刷监控记录（对齐后端 BrushMonitorItemVO）
 */
export interface BrushMonitorRecord {
  userId: string | number
  username?: string
  loginIp?: string
  recentOrderCount?: number
  totalBonus?: string | number
  riskTag?: string
}

/**
 * 大额派奖监控记录（对齐后端 LargePayoutVO）
 */
export interface LargePayoutMonitorRecord {
  id?: string | number
  betId?: string | number
  orderNo?: string
  betNo?: string
  userId: string | number
  username?: string
  memberAccount?: string
  account?: string
  gameName?: string
  roomName?: string
  gameCode?: string
  betAmount?: string | number
  payoutAmount?: string | number
  winAmount?: string | number
  prizeAmount?: string | number
  amount?: string | number
  multiplier?: string | number
  odds?: string | number
  createdAt?: string
  settleTime?: string
  createTime?: string
}

/**
 * 风险处罚类型
 */
export type RiskPenaltyType = 'DEDUCT_BALANCE' | 'WARNING' | 'FREEZE' | 'BLACKLIST'

/**
 * 风险处罚记录
 */
export interface RiskPenaltyRecord {
  id: string | number
  userId: string | number
  username?: string
  memberAccount?: string
  account?: string
  penaltyType: RiskPenaltyType | string
  amountDeducted?: string | number
  reason?: string
  addToBlacklist?: boolean
  operatorName?: string | null
  operator?: string | null
  adminName?: string | null
  createdBy?: string | null
  createTime?: string
  createdAt?: string
}

/**
 * 新增风险处罚请求参数
 */
export interface CreateRiskPenaltyParams {
  userId: string | number
  penaltyType: RiskPenaltyType | string
  amountDeducted: number
  reason: string
  addToBlacklist: boolean
}

/**
 * 会员分组记录
 */
export interface MemberGroupRecord {
  id: string | number
  groupName: string
  remark?: string | null
  sortOrder?: number
  status?: number
  memberCount?: number
  createTime?: string
  createdAt?: string
  updateTime?: string
  updatedAt?: string
}

export interface SaveMemberGroupParams {
  id?: string | number
  groupName: string
  remark?: string
  sortOrder?: number
  status?: number
}

/**
 * 用户回访记录
 */
export interface MemberVisitRecord {
  id: string | number
  userId: string | number
  username?: string
  account?: string
  visitResult: string
  remark?: string | null
  operator?: string | null
  operatorName?: string | null
  createdBy?: string | null
  visitTime?: string
  createTime?: string
  createdAt?: string
}

export interface CreateMemberVisitParams {
  userId: string | number
  visitResult: string
  remark?: string
}

/**
 * 多客服渠道类型
 */
export type CustomerServiceChannelType = 'TELEGRAM' | 'WHATSAPP' | 'LINE' | 'CUSTOM'

/**
 * 多客服分流配置记录
 */
export interface OpsCustomerServiceRecord {
  id: string | number
  groupName: string
  serviceName: string
  channelType: CustomerServiceChannelType | string
  contactUrl: string
  sortOrder: number
  status: number
  createTime?: string
  createdAt?: string
  updateTime?: string
  updatedAt?: string
}

export interface SaveOpsCustomerServiceParams {
  id?: string | number
  groupName: string
  serviceName: string
  channelType: CustomerServiceChannelType | string
  contactUrl: string
  sortOrder: number
  status: number
}

/**
 * 动态多语言翻译词条记录
 */
export interface SysI18nMessageRecord {
  id: string | number
  msgKey: string
  zhCn: string
  enUs: string
  moduleName: string
  createTime?: string
  createdAt?: string
  updateTime?: string
  updatedAt?: string
}

export interface SaveSysI18nMessageParams {
  id?: string | number
  msgKey: string
  zhCn: string
  enUs: string
  moduleName: string
}

/**
 * 更新 VIP 等级配置参数
 */
export interface UpdateVipConfigParams {
  requiredExp: number
  upgradeBonus: string | number
  weeklyBonus: string | number
  monthlyBonus: string | number
}

/**
 * 游戏盈亏汇总报表记录（按彩种/厂商）
 */
export interface GameReportRecord {
  gameType?: string
  gameCode?: string
  dimensionType?: string
  dimensionCode?: string
  dimensionName?: string
  gameName?: string
  lotteryName?: string
  providerName?: string
  betUsers?: number
  betUserCount?: number
  playerCount?: number
  userCount?: number
  betCount?: number
  orderCount?: number
  validBet?: string | number
  validBetAmount?: string | number
  betAmount?: string | number
  payoutAmount?: string | number
  winAmount?: string | number
  prizeAmount?: string | number
  platformProfit?: string | number
  profit?: string | number
  netProfit?: string | number
  killRate?: string | number
  winRate?: string | number
  rtp?: string | number
}

/**
 * 通用文件上传响应
 */
export interface CommonUploadResult {
  url: string
  filename?: string
  originalName?: string
  size?: number
}

/**
 * 邀请阶梯奖励配置（status: 1启用 / 0停用）
 */
export interface ActInvitationTierRecord {
  id: string | number
  invitedCount: number
  minRechargeAmount: string | number
  rewardAmount: string | number
  status: number
  createTime?: string
  updateTime?: string
}

export interface SaveInvitationTierParams {
  id?: string | number
  invitedCount: number
  minRechargeAmount: number
  rewardAmount: number
  status?: number
}

/**
 * 日常复充阶梯配置（periodType: DAILY每日 / WEEKLY每周；status: 1启用 / 0停用）
 */
export type RedepositPeriodType = 'DAILY' | 'WEEKLY'

export interface ActRedepositTierRecord {
  id: string | number
  periodType: RedepositPeriodType | string
  minRechargeAmount: string | number
  rewardAmount: string | number
  status: number
  createTime?: string
  updateTime?: string
}

export interface SaveRedepositTierParams {
  id?: string | number
  periodType: RedepositPeriodType | string
  minRechargeAmount: number
  rewardAmount: number
  status?: number
}

/**
 * ==================== Spec 32：旧版后台高价值运营刚需补齐 ====================
 */

export type ThirdGameCategory =
  | 'SLOT'
  | 'CRASH'
  | 'MINES'
  | 'FISHING'
  | 'LIVE'
  | 'SPORTS'
  | 'CHESS'

export interface ThirdBetRecord {
  id: string | number
  roundOrderNo: string
  externalRoundId?: string
  externalTxId?: string
  userId: string | number
  username?: string
  memberAccount?: string
  categoryCode?: ThirdGameCategory | string
  providerCode: string
  gameCode: string
  gameName?: string
  betAmount: string | number
  validBetAmount?: string | number
  winAmount: string | number
  netProfit?: string | number
  outcome: 'WIN' | 'LOSE' | string
  currency?: string
  status?: number
  createTime?: string
  settleTime?: string
}

export interface ThirdTxRecord {
  id: string | number
  providerCode: string
  externalTxId: string
  roundOrderNo: string
  externalRoundId?: string
  userId: string | number
  username?: string
  memberAccount?: string
  gameCode: string
  action: 'balance' | 'bet' | 'settle' | 'bet_and_settle' | 'cancel' | string
  amount: string | number
  balanceAfter: string | number
  status: number
  createTime?: string
}

export interface StrandedBalanceRecord {
  id: string | number
  userId: string | number
  username?: string
  memberAccount?: string
  providerCode: string
  balance: string | number
  updateTime?: string
}

export interface RecoverBalanceItem {
  userId: string | number
  providerCode: string
}

export interface RecoverBalanceParams {
  items: RecoverBalanceItem[]
  remark?: string
}

export interface ThirdRecoveryLogRecord {
  id: string | number
  recoveryNo: string
  userId: string | number
  username?: string
  providerCode: string
  amount: string | number
  status: 'SUCCESS' | 'FAILED' | string
  operatorName: string
  remark?: string
  createTime?: string
}

export interface TrxBlockRecord {
  id: string | number
  gameKind?: string
  roomCode?: string
  issueNo: string
  status: number
  drawResult?: string
  blockHeight?: string | number
  blockNumber?: string | number
  blockHash?: string
  drawDetailJson?: string
  openTime?: string
  closeTime?: string
  drawTime?: string
  createTime?: string
}

export type DiscountType = 'MANUAL_BONUS' | 'VIP_GIFT' | 'COMPENSATION' | 'ACTIVITY'

export interface DiscountGiftRecord {
  id: string | number
  batchNo: string
  userId: string | number
  username: string
  discountType: DiscountType | string
  amount: string | number
  turnoverMultiplier: string | number
  requiredTurnover: string | number
  operatorName: string
  remark?: string
  createTime?: string
}

export interface BatchGrantDiscountItem {
  account: string
  amount: number
}

export interface BatchGrantDiscountParams {
  discountType: DiscountType | string
  turnoverMultiplier: number
  remark?: string
  items: BatchGrantDiscountItem[]
}

export type ReplenishmentStatus = 'PENDING' | 'APPROVED' | 'REJECTED'

export interface OpsReplenishmentRecord {
  id: string | number
  replenishNo: string
  rechargeOrderNo?: string
  userId: string | number
  username?: string
  utrNo: string
  channelCode?: string
  amount: string | number
  proofUrl?: string
  status: ReplenishmentStatus | string
  submitBy: string
  auditBy?: string
  auditRemark?: string
  createTime?: string
  auditTime?: string
}

export interface ReplenishmentSummary {
  pendingCount?: number
  approvedAmount?: string | number
  approvedTotalAmount?: string | number
  todayCount?: number
}

export interface CreateReplenishmentParams {
  userId?: string | number
  account?: string
  utrNo: string
  channelCode?: string
  rechargeOrderNo?: string
  amount: number
  proofUrl?: string
}

export interface AuditReplenishmentParams {
  action: 'APPROVE' | 'REJECT'
  auditRemark?: string
}

export interface OpsWorkOrderConfigRecord {
  id: string | number
  categoryCode: string
  categoryName: string
  slaMinutes: number
  autoReply: string
  sortOrder: number
  status: number
  createTime?: string
}

export interface SaveWorkOrderConfigParams {
  id?: string | number
  categoryCode: string
  categoryName: string
  slaMinutes: number
  autoReply: string
  sortOrder: number
  status: number
}

export interface SuperJackpotRuleRecord {
  id: string | number
  ruleName: string
  gameCode: string
  minBetAmount: string | number
  minMultiplier: string | number
  bonusAmount: string | number
  sortOrder: number
  status: number
  createTime?: string
}

export interface SaveSuperJackpotRuleParams {
  id?: string | number
  ruleName: string
  gameCode: string
  minBetAmount: number
  minMultiplier: number
  bonusAmount: number
  sortOrder: number
  status: number
}

export interface SuperJackpotRecord {
  id: string | number
  userId: string | number
  username?: string
  gameCode: string
  betAmount: string | number
  winMultiplier: string | number
  bonusAmount: string | number
  status: 'CLAIMABLE' | 'CLAIMED' | string
  createdAt?: string
  createTime?: string
  claimedAt?: string
  claimTime?: string
}

export interface ThirdBlacklistRecord {
  id: string | number
  userId: string | number
  account?: string
  username?: string
  memberAccount?: string
  providerCode: string
  providerName?: string
  reason?: string
  operatorName?: string
  createTime?: string
}

export interface ThirdBlacklistSaveParams {
  userId?: string | number
  account?: string
  providerCode: string
  reason: string
}

export interface ThirdHighWinAlertRecord {
  id?: string | number
  roundOrderNo: string
  userId: string | number
  account?: string
  username?: string
  memberAccount?: string
  providerCode: string
  providerName?: string
  gameCode: string
  gameName?: string
  betAmount: string | number
  winAmount: string | number
  netProfit?: string | number
  multiplier?: string | number
  createTime?: string
  settleTime?: string
}

/**
 * ==================== Spec 38 (Wave B)：沉默会员流失唤醒雷达 ====================
 */

export interface WakeupRadarRecord {
  userId: string | number
  id?: string | number
  account?: string
  username?: string
  memberAccount?: string
  lastLoginTime?: string | null
  registerTime?: string | null
  createTime?: string | null
  inactiveDays?: number
  historyRecharge?: string | number
  totalRecharge?: string | number
  balance?: string | number
  neverRecharged?: boolean
  hasRecharged?: boolean
}

export interface WakeupBatchParams {
  userIds: Array<string | number>
  sendSiteMessage: boolean
  messageTitle?: string
  messageContent?: string
  bonusAmount?: number
  turnoverMultiplier?: number
}

export interface WakeupBatchResult {
  totalCount?: number
  messageSentCount?: number
  bonusGrantedCount?: number
}

/**
 * ==================== Spec 44：财务专项报表与多维分析扩展 ====================
 */

export interface FinanceAnalyticsQuery {
  startDate?: string
  endDate?: string
  excludeTest?: boolean
}

export interface FirstWithdrawReportRecord {
  statDate?: string
  date?: string
  firstWithdrawUsers?: number
  firstWithdrawCount?: number
  totalWithdrawUsers?: number
  firstWithdrawAmount?: string | number
  totalWithdrawAmount?: string | number
  firstWithdrawRatio?: string | number
  ratio?: string | number
}

export interface WithdrawTurnoverReportRecord {
  statDate?: string
  date?: string
  withdrawCount?: number
  totalCount?: number
  approvedCount?: number
  successCount?: number
  passRate?: string | number
  approveRate?: string | number
  withdrawAmount?: string | number
  validBetAmount?: string | number
  validBet?: string | number
  turnoverAmount?: string | number
  turnoverRatio?: string | number
}

export interface RewardOverviewReportRecord {
  statDate?: string
  date?: string
  activityAmount?: string | number
  activityBonus?: string | number
  vipAmount?: string | number
  vipBonus?: string | number
  washAmount?: string | number
  washBonus?: string | number
  rebateAmount?: string | number
  rebateBonus?: string | number
  manualDiscountAmount?: string | number
  discountAmount?: string | number
  totalRewardAmount?: string | number
  totalAmount?: string | number
  rechargeAmount?: string | number
  costRatio?: string | number
  rewardRatio?: string | number
}

export interface SafeDailyReportRecord {
  statDate?: string
  date?: string
  depositAmount?: string | number
  transferInAmount?: string | number
  withdrawAmount?: string | number
  transferOutAmount?: string | number
  netInflow?: string | number
  interestPaid?: string | number
  interestAmount?: string | number
  activeUsers?: number
}

export interface LtvLifecycleRecord {
  regDate?: string
  statDate?: string
  date?: string
  channelCode?: string
  registerCount?: number
  regCount?: number
  depositUsers?: number
  rechargeUsers?: number
  totalRecharge?: string | number
  rechargeAmount?: string | number
  totalWithdraw?: string | number
  withdrawAmount?: string | number
  netContribution?: string | number
  netAmount?: string | number
  arpu?: string | number
  arppu?: string | number
}

export interface TrialRoiRecord {
  statDate?: string
  date?: string
  channelCode?: string
  channelName?: string
  trialUsers?: number
  trialCount?: number
  registerUsers?: number
  registerCount?: number
  regConversionRate?: string | number
  firstDepositUsers?: number
  firstRechargeUsers?: number
  firstDepositConversionRate?: string | number
  firstDepositAmount?: string | number
  adCost?: string | number
  costAmount?: string | number
  roiPercent?: string | number
  roi?: string | number
}

export interface LoginActiveDailyRecord {
  statDate?: string
  date?: string
  dau?: number
  activeUsers?: number
  loginCount?: number
  avgLoginFreq?: string | number
  uniqueDevices?: number
  uniqueIps?: number
}

export interface DuplicatePhoneGroupRecord {
  phone?: string
  mobile?: string
  areaCode?: string
  accountCount?: number
  accounts?: string[] | string
  userIds?: Array<string | number>
  lastLoginTime?: string
  riskLevel?: string
}

export interface LoginActiveResponse {
  daily?: LoginActiveDailyRecord[]
  duplicatePhones?: DuplicatePhoneGroupRecord[]
}

/**
 * ==================== Spec 45：代理与合伙人中心 ====================
 */

export type AgentApplicationStatus = 'PENDING' | 'APPROVED' | 'REJECTED'

export interface AgentApplicationRecord {
  id: string | number
  userId: string | number
  account: string
  contactInfo: string
  promoPlan: string
  status: AgentApplicationStatus | string
  auditBy?: string | null
  auditRemark?: string
  createTime?: string
  auditTime?: string | null
}

export interface AuditAgentApplicationParams {
  action?: 'APPROVE' | 'REJECT'
  status?: 'APPROVED' | 'REJECTED'
  auditRemark?: string
  remark?: string
}

export interface PartnerTierRecord {
  id: string | number
  tierName: string
  minActiveMembers: number
  minTeamBet: string | number
  bonusAmount: string | number
  sortOrder: number
  status: number
  createTime?: string
}

export interface SavePartnerTierParams {
  id?: string | number
  tierName: string
  minActiveMembers: number
  minTeamBet: number | string
  bonusAmount: number | string
  sortOrder: number
  status: number
}

export type ProfitRebateStatus = 'SETTLED' | 'CARRY_OVER'

export interface ProfitRebateRecord {
  id?: string | number
  periodKey: string
  agentUserId: string | number
  agentAccount?: string
  account?: string
  teamBet: string | number
  teamWin: string | number
  netProfitLoss: string | number
  carryOverPrev: string | number
  rebateRate: string | number
  rebateAmount: string | number
  status: ProfitRebateStatus | string
  createTime?: string
}

export interface ProfitRebateSettleParams {
  periodKey: string
  rebateRate: number | string
  agentUserId?: string | number
  agentAccount?: string
}

export interface AgentDirectMemberRecord {
  userId: string | number
  account: string
  nickname?: string
  level?: number
  distance?: number
  registerTime?: string
  createTime?: string
  totalRecharge?: string | number
  totalWithdraw?: string | number
  totalBet?: string | number
  validBet?: string | number
  totalWin?: string | number
  netProfitLoss?: string | number
  status?: number
}

export interface AgentDirectPanoramaResponse {
  agentUserId?: string | number
  agentAccount?: string
  nickname?: string
  vipLevel?: number
  directCount?: number
  teamCount?: number
  totalTeamRecharge?: string | number
  totalTeamWithdraw?: string | number
  totalTeamBet?: string | number
  totalTeamWin?: string | number
  totalRebate?: string | number
  netProfitLoss?: string | number
  directMembers?: AgentDirectMemberRecord[]
  members?: AgentDirectMemberRecord[]
  list?: AgentDirectMemberRecord[]
}

/**
 * ==================== Spec 46：多域名防封池与渠道 APK 分包 ====================
 */

export type DomainType = 'H5_MAIN' | 'LANDING' | 'DOWNLOAD' | 'API'
export type DomainStatus = 'ACTIVE' | 'STANDBY' | 'BLOCKED'

export interface OpsDomainPoolRecord {
  id: string | number
  domainUrl: string
  domainType: DomainType | string
  channelCode?: string
  status: DomainStatus | string
  isPrimary: number
  lastCheckTime?: string | null
  lastCheckOk?: number | null
  remark?: string
  createTime?: string
}

export interface SaveOpsDomainParams {
  id?: string | number
  domainUrl: string
  domainType: DomainType | string
  channelCode?: string
  status: DomainStatus | string
  isPrimary?: number
  remark?: string
}

export interface DomainHealthCheckResult {
  id?: string | number
  domainUrl?: string
  lastCheckOk?: number | boolean
  ok?: boolean
  latencyMs?: number
  message?: string
  lastCheckTime?: string
}

export type AppPlatform = 'ANDROID' | 'IOS' | 'PWA'

export interface OpsAppDownloadRecord {
  id: string | number
  channelCode: string
  platform: AppPlatform | string
  versionName: string
  downloadUrl: string
  forceUpdate: number
  releaseNotes?: string
  downloadCount: number
  status: number
  updateTime?: string
}

export interface SaveOpsAppDownloadParams {
  id?: string | number
  channelCode: string
  platform: AppPlatform | string
  versionName: string
  downloadUrl: string
  forceUpdate: number
  releaseNotes?: string
  status: number
}

export interface PromoFunnelRecord {
  channelCode: string
  channelName?: string
  downloadCount?: number
  registerCount?: number
  firstDepositCount?: number
  firstRechargeCount?: number
  repeatDepositCount?: number
  repeatRechargeCount?: number
  rechargeAmount?: string | number
  totalRecharge?: string | number
  netProfit?: string | number
  netProfitLoss?: string | number
}

/**
 * ==================== Spec 47：落地页模板与合作伙伴徽标 ====================
 */

export type LandingTemplateType = 'APP_STORE_IMITATION' | 'BONUS_CLAIM' | 'VIP_PROMO'

export interface LandingReviewItem {
  user: string
  score: number
  content: string
  time: string
}

export interface OpsLandingPageRecord {
  id: string | number
  pageCode: string
  pageName: string
  templateType: LandingTemplateType | string
  channelCode: string
  title: string
  subtitle?: string
  appIconUrl?: string
  ratingScore: number | string
  downloadText?: string
  developerName?: string
  screenshotsJson?: string
  reviewsJson?: string
  ctaText?: string
  targetUrl?: string
  pvCount: number
  clickCount: number
  ctr?: string | number
  status: number
  createTime?: string
  updateTime?: string
}

export interface SaveOpsLandingPageParams {
  id?: string | number
  pageCode: string
  pageName: string
  templateType: LandingTemplateType | string
  channelCode: string
  title: string
  subtitle?: string
  appIconUrl?: string
  ratingScore: number
  downloadText?: string
  developerName?: string
  screenshotsJson: string
  reviewsJson: string
  ctaText?: string
  targetUrl?: string
  status: number
}

export interface OpsSitePartnerRecord {
  id: string | number
  name: string
  logoUrl?: string
  linkUrl?: string
  sortOrder: number
  status: number
  createTime?: string
}

export interface SaveOpsSitePartnerParams {
  id?: string | number
  name: string
  logoUrl?: string
  linkUrl?: string
  sortOrder: number
  status: number
}

/**
 * ==================== Spec 52：Batch 2 商业闭环收口配置类型 ====================
 */

export interface FirstLossBackConfig {
  enabled: boolean
  rate: number | string
  maxAmount: number | string
  minRecharge: number | string
  minLoss: number | string
  turnoverMultiplier: number | string
  autoPayoutEnabled: boolean
}

export interface FirstLossBackRunResult {
  scanned?: number
  paidCount?: number
  paidAmount?: string | number
  skipped?: boolean
  reason?: string
}

export interface PayChannelCircuitConfig {
  enabled: boolean
  minRate: number | string
  minSamples: number
  cooldownMinutes: number
  tgAlertEnabled: boolean
  tgChatId?: string
}

export interface AgentMentorConfig {
  enabled: boolean
  label: string
  url: string
}

/**
 * ==================== Spec 53：波次 3 审计回滚、安全加固与合规基线 ====================
 */

export interface ComplianceConfig {
  adminRequire2faHighRisk: boolean
  requireAgeTerms: boolean
  enableCookieBanner: boolean
  enableResponsibleGaming: boolean
  requireKycForWithdraw: boolean
}

export type LegalDocType = 'TERMS' | 'PRIVACY' | 'RESPONSIBLE_GAMING' | 'COOKIE'

export interface LegalDocumentRecord {
  id?: string | number
  docType: LegalDocType | string
  locale: string
  version: string
  title: string
  contentMd: string
  contentHtml?: string | null
  requireReconsent: boolean | number
  published: boolean | number
  updateTime?: string
}

export interface SaveLegalDocumentParams {
  id?: string | number
  docType: LegalDocType | string
  locale: string
  version: string
  title: string
  contentMd: string
  requireReconsent: boolean
  published: boolean
}

export type KycStatus = 'UNSUBMITTED' | 'PENDING' | 'APPROVED' | 'REJECTED'

export interface KycSubmissionRecord {
  id: string | number
  userId: string | number
  account?: string
  memberAccount?: string
  username?: string
  realName: string
  idType: string
  idNumberMasked: string
  frontImageUrl?: string | null
  backImageUrl?: string | null
  selfieUrl?: string | null
  status: KycStatus | string
  rejectReason?: string | null
  reviewerId?: string | number | null
  reviewerName?: string | null
  reviewTime?: string | null
  createTime: string
}

export interface AuditKycParams {
  decision: 'APPROVED' | 'REJECTED'
  rejectReason?: string
}
