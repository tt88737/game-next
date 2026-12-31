/** 登录请求 */
export interface LoginPayload {
  account: string;
  password: string;
  areaCode?: string;
}

/** 注册请求 */
export interface RegisterPayload {
  account: string;
  password: string;
  nickname?: string;
  inviteCode?: string;
  areaCode?: string;
  acceptTerms?: boolean;
  termsVersion?: string;
  privacyVersion?: string;
  locale?: string;
}

/** 登录/注册响应 */
export interface AuthTokenResult {
  token: string;
  userId?: string;
  account?: string;
  nickname?: string;
}

/** 会员档案 */
export interface MemberProfile {
  id: string;
  account: string;
  nickname: string;
  avatar?: string | null;
  phone?: string | null;
  email?: string | null;
  totpEnabled?: boolean;
  kycStatus?: KycStatus;
  status: number;
  createTime: string;
}

/** 忘记密码请求 */
export interface ForgetPasswordPayload {
  account: string;
  contact: string;
  newPassword: string;
  otpCode: string;
}

/** 发送验证码请求 */
export interface SendOtpPayload {
  scene: 'FORGET_PWD' | 'REGISTER' | 'BIND_CONTACT' | 'BIND_CARD';
  target: string;
  channelType?: 'SMS' | 'EMAIL';
  account?: string;
}

/** 绑定手机/邮箱请求 */
export interface BindContactPayload {
  phone?: string;
  email?: string;
  otpCode?: string;
  phoneOtpCode?: string;
  emailOtpCode?: string;
}

/** 修改登录密码请求 */
export interface ChangePasswordPayload {
  oldPassword: string;
  newPassword: string;
}

/** 修改头像请求 */
export interface UpdateAvatarPayload {
  avatar: string;
}

/** Google 2FA 初始化响应 */
export interface TotpSetupResp {
  secret: string;
  otpauthUrl?: string;
  qrCodeUrl?: string;
  enabled?: boolean;
}

/** Google 2FA 验证码请求 */
export interface TotpCodePayload {
  code: string;
}

/** 会员钱包账户 */
export interface WalletInfo {
  userId: string;
  balance: string;
  frozenBalance: string;
  requiredTurnover: string;
  updateTime?: string;
}

/** 账变流水记录 */
export interface WalletLedgerItem {
  id: string;
  ledgerNo: string;
  userId: string;
  bizType: string;
  bizOrderNo?: string;
  delta: string;
  balanceBefore: string;
  balanceAfter: string;
  remark?: string;
  createTime: string;
}

/** 提现账户类型 */
export type WithdrawAccountType =
  | 'BANK'
  | 'USDT'
  | 'EWALLET'
  | 'BANK_CARD'
  | 'PIX'
  | 'UPI'
  | 'GCASH'
  | 'PAYMAYA'
  | 'USDT_TRC20';

/** 银行卡/提现账户信息 */
export interface BankCardItem {
  id: string;
  userId: string;
  accountType?: WithdrawAccountType | string;
  network?: string;
  bankName: string;
  accountName: string;
  cardNo: string;
  ifscCode?: string;
  pixKeyType?: string;
  taxId?: string;
  walletAccount?: string;
  isDefault: number | boolean;
}

/** 绑定提现账户请求 */
export interface CreateBankCardPayload {
  accountType?: WithdrawAccountType | string;
  network?: string;
  bankName: string;
  accountName: string;
  cardNo: string;
  ifscCode?: string;
  pixKeyType?: string;
  taxId?: string;
  walletAccount?: string;
  isDefault?: number;
}

/** 绑定提现账户请求别名（对齐契约命名） */
export type CreateBankCardReq = CreateBankCardPayload;

/** H5 充值支付通道 */
export interface H5PayChannelItem {
  id: string | number;
  channelCode: string;
  channelName: string;
  channelType: string;
  bizScene?: string;
  gatewayCode?: string;
  currency?: string;
  accountName?: string;
  accountNo?: string;
  minAmount: string | number;
  maxAmount: string | number;
  bonusRate: string | number;
  bonusTiersJson?: string;
  circuitOpenUntil?: string | null;
  sortOrder?: number;
  remark?: string;
}

/** 首页实时奖池与中奖喜报播报条目 */
export interface JackpotWinnerItem {
  id?: string | number;
  usernameMasked?: string;
  accountMasked?: string;
  gameName?: string;
  winAmount?: string | number;
  amount?: string | number;
  createTime?: string;
}

/** 首页奖池与爆奖跑马灯响应 */
export interface JackpotTickerResp {
  poolAmount?: string | number;
  totalPool?: string | number;
  jackpotAmount?: string | number;
  winners?: JackpotWinnerItem[];
  records?: JackpotWinnerItem[];
  list?: JackpotWinnerItem[];
  items?: JackpotWinnerItem[];
}

/** 充值下单请求 */
export interface CreateRechargePayload {
  amount: string;
  channelName: string;
  channelId?: string | number;
  channelCode?: string;
  remark?: string;
}

/** 充值订单记录 */
export interface RechargeOrderItem {
  id: string;
  orderNo: string;
  userId: string;
  amount: string;
  channelName: string;
  /** 0-待确认，1-已入账，2-已驳回，3-已关闭，4-支付失败 */
  status: number;
  payUrl?: string | null;
  payActionType?: string | null;
  payPayloadJson?: string | null;
  thirdPartyOrderNo?: string | null;
  expireTime?: string | null;
  bonusAmount?: string | null;
  auditBy?: string;
  auditTime?: string;
  remark?: string;
  createTime: string;
}

/** 提现下单请求 */
export interface CreateWithdrawPayload {
  bankCardId: string;
  amount: string;
  remark?: string;
}

/** 提现订单记录 */
export interface WithdrawOrderItem {
  id: string;
  orderNo: string;
  userId: string;
  bankCardId: string;
  bankSnapshotJson?: string;
  amount: string;
  feeAmount?: string;
  actualAmount?: string;
  /** 0-待审核，1-已通过，2-已驳回，3-出款中，4-出款成功，5-出款失败 */
  status: number;
  auditBy?: string;
  auditTime?: string;
  remark?: string;
  createTime: string;
}

/* ==================== Phase 2：自研彩票与三方试玩 ==================== */

export type LotteryGameKind = 'WINGO' | 'TRX_WINGO' | 'FIVE_D' | 'K3' | 'DRAGON_TIGER';

/** 长龙助手提醒条目 */
export interface LongDragonItem {
  gameCode: LotteryGameKind | string;
  gameName?: string;
  roomCode: string;
  playType: string;
  betOption: string;
  streakCount: number;
  latestIssueNo?: string;
  odds?: string | number;
}

/** 开奖期号记录 */
export interface LotteryIssueItem {
  id: string;
  gameKind: LotteryGameKind | string;
  roomCode: string;
  issueNo: string;
  /** 0-开盘，1-封盘，2-已开奖 */
  status: number;
  drawResult?: string | null;
  drawDetailJson?: string | null;
  blockHeight?: number | string | null;
  blockHash?: string | null;
  openTime?: string;
  closeTime?: string;
  drawTime?: string;
}

/** 当前期号与倒计时响应 */
export interface LotteryCurrentResp {
  gameKind: LotteryGameKind | string;
  roomCode: string;
  issueNo: string;
  /** 0-开盘，1-封盘，2-已开奖 */
  status: number;
  countdownSeconds: number;
  closed?: boolean;
  openTime?: string;
  closeTime?: string;
  drawTime?: string;
  history?: LotteryIssueItem[];
}

/** 彩票下注请求 */
export interface LotteryBetPayload {
  roomCode: string;
  issueNo: string;
  playCode: string;
  betContent: string;
  betAmount: string;
}

/** 彩票注单记录 */
export interface LotteryBetItem {
  id: string;
  orderNo: string;
  userId?: string;
  gameKind: LotteryGameKind | string;
  roomCode: string;
  issueNo: string;
  playCode: string;
  betContent: string;
  betAmount: string;
  feeAmount: string;
  realBetAmount: string;
  odds: string;
  winAmount: string;
  /** 0-待开奖，1-已中奖，2-未中奖 */
  status: number;
  createTime: string;
  settleTime?: string;
}

/** 三方游戏目录项 */
export interface ThirdGameItem {
  id: string;
  gameCode: string;
  providerCode: string;
  categoryCode: string;
  gameName: string;
  coverUrl?: string;
  externalGameId?: string;
  supportDemo?: boolean | number;
  deviceType?: string;
  /** 1-正常，0-维护 */
  status: number;
  sortOrder?: number;
}

/** 三方游戏启动请求 */
export interface ThirdLaunchPayload {
  gameCode: string;
  mode?: 'REAL' | 'DEMO';
  device?: 'H5' | 'PC';
  returnUrl?: string;
}

/** 三方游戏启动响应 */
export interface ThirdLaunchResp {
  launchUrl: string;
  launchSessionId?: string;
  providerCode?: string;
  gameCode?: string;
  gameName?: string;
  walletMode?: string;
}

export type SimOutcome = 'RANDOM' | 'WIN' | 'LOSE';

/** 三方试玩结算请求 */
export interface ThirdSimRoundPayload {
  roundOrderNo: string;
  gameCode: string;
  betAmount: string;
  outcome: SimOutcome;
}

/** 三方试玩局记录 */
export interface ThirdRoundItem {
  id: string;
  roundOrderNo: string;
  userId?: string;
  gameCode: string;
  providerCode?: string;
  betAmount: string;
  winAmount: string;
  outcome: string;
  /** 1-已结算 */
  status: number;
  createTime: string;
}

/** 三方游戏大类元数据 */
export interface ThirdCategoryMeta {
  id?: string | number;
  categoryCode: string;
  categoryName: string;
  iconUrl?: string;
  sortOrder?: number;
  status?: number;
}

/** 三方游戏厂商元数据 */
export interface ThirdProviderMeta {
  id?: string | number;
  providerCode: string;
  providerName: string;
  sortOrder?: number;
  status?: number;
}

/** 三方游戏大厅元数据响应 */
export interface ThirdMetaResp {
  categories: ThirdCategoryMeta[];
  providers: ThirdProviderMeta[];
}

/** 彩票房间配置元数据 */
export interface LotteryRoomMeta {
  id?: string | number;
  gameKind: LotteryGameKind | string;
  roomCode: string;
  roomName?: string;
  intervalSeconds?: number;
  closeBeforeSeconds?: number;
  status?: number;
  sortOrder?: number;
}

/** 彩票玩法赔率与限红元数据 */
export interface LotteryPlayMeta {
  id?: string | number;
  gameKind: LotteryGameKind | string;
  playCode: string;
  betOption?: string;
  playName?: string;
  odds: string | number;
  minBet?: string | number | null;
  maxBet?: string | number | null;
  periodMaxBet?: string | number | null;
  status?: number;
}

/** 彩票配置元数据响应 */
export interface LotteryMetaResp {
  rooms: LotteryRoomMeta[];
  plays: LotteryPlayMeta[];
}

/* ==================== Phase 3：代理推广、VIP 成长与会员洗码 ==================== */

/** 推广返佣概览 */
export interface PromotionOverview {
  inviteCode: string;
  directCount: number;
  teamCount: number;
  pendingRebate: string;
  totalClaimedRebate: string;
}

/** 推广下级团队成员 */
export interface PromotionTeamItem {
  userId: string;
  account: string;
  nickname?: string;
  /** 层级距离：1-直属，2~6-多级下属 */
  distance: number;
  createTime: string;
}

/** 一键领取返佣响应 */
export interface ClaimRebateResult {
  orderNo?: string;
  amount: string;
}

export type VipRewardType = 'UPGRADE' | 'WEEKLY' | 'MONTHLY';

/** VIP 等级配置与礼金可领状态 */
export interface VipLevelConfigItem {
  levelId: number;
  levelName: string;
  requiredExp: number;
  upgradeBonus: string;
  weeklyBonus: string;
  monthlyBonus: string;
  /** 洗码比例（百分比字符串或小数字符串，如 0.0020 或 0.20） */
  washRate: string;
  unlocked?: boolean;
  upgradeClaimed?: boolean;
  weeklyClaimed?: boolean;
  monthlyClaimed?: boolean;
}

/** VIP 成长概览 */
export interface VipOverview {
  vipLevel: number;
  vipName?: string;
  vipExp: number;
  nextLevelExp?: number;
  washRate?: string;
  levels: VipLevelConfigItem[];
}

/** 领取 VIP 礼金请求 */
export interface ClaimVipRewardPayload {
  rewardType: VipRewardType;
  levelId: number;
}

/** 领取 VIP 礼金响应 */
export interface ClaimVipRewardResult {
  orderNo?: string;
  amount: string;
}

/** 会员洗码池信息 */
export interface WashInfo {
  vipLevel: number;
  washRate: string;
  pendingBetAmount: string;
  estimatedWashAmount: string;
  minClaimAmount: string;
  totalWashedAmount?: string;
  canClaim?: boolean;
}

/** 一键洗码领取响应 */
export interface ClaimWashResult {
  orderNo?: string;
  amount: string;
}

/* ==================== Phase 4：统一活动引擎、积分商城/夺宝与保险箱 ==================== */

/** 每日签到阶梯项 */
export interface CheckInTierItem {
  day: number;
  rewardAmount: string;
}

/** 每日签到概览 */
export interface CheckInInfo {
  claimedToday: boolean;
  streakDays: number;
  todayRecharge: string;
  minRecharge: string;
  nextDay?: number;
  nextReward?: string;
  missedDays?: number;
  canMakeup?: boolean;
  makeupCost?: number | string;
  makeupCards?: number;
  makeupScoreCost?: number | string;
  makeupCardMinRecharge?: number | string;
  makeupCardDailyLimit?: number;
  makeupCardGrantedToday?: number;
  tiers: CheckInTierItem[];
}

/** 每日签到领奖响应 */
export interface ClaimCheckInResult {
  orderNo?: string;
  dayNo?: number;
  rewardAmount: string;
}

/** 连续签到积分补签响应 */
export interface MakeupCheckInResult {
  orderNo?: string;
  dayNo?: number;
  streakDays?: number;
  scoreCost?: number;
  costScore?: number;
  rewardAmount?: string;
  usedMakeupCard?: boolean;
  remainingMakeupCards?: number;
}

/** 客户端/桌面安装见面礼领取响应 */
export interface AppInstallBonusResult {
  claimed?: boolean;
  alreadyClaimed?: boolean;
  rewardAmount?: string;
  amount?: string;
  orderNo?: string;
  message?: string;
}

/** 首充礼包档位 */
export interface FirstRechargeTier {
  gearNo: number;
  minAmount: string;
  rewardAmount: string;
  qualified?: boolean;
}

/** 首充礼包概览 */
export interface FirstRechargeInfo {
  firstRechargeAmount: string;
  claimed: boolean;
  claimedGearNo?: number | null;
  claimedAmount?: string;
  matchedGearNo?: number | null;
  matchedReward?: string;
  tiers: FirstRechargeTier[];
}

/** 首充礼包领奖响应 */
export interface ClaimFirstRechargeResult {
  orderNo?: string;
  gearNo?: number;
  rewardAmount: string;
}

/** 幸运大转盘格子配置（slotNo: 1..8） */
export interface TurntableSlot {
  slotNo: number;
  label: string;
  rewardAmount: string;
}

/** 幸运大转盘概览 */
export interface TurntableInfo {
  spunToday: boolean;
  remainingSpins: number;
  todaySlotNo?: number | null;
  todayReward?: string;
  slots: TurntableSlot[];
}

/** 幸运大转盘抽奖响应 */
export interface TurntableSpinResult {
  slotNo: number;
  label?: string;
  rewardAmount: string;
  orderNo?: string;
}

/** 新会员礼包档位项（0-可申请，1-未达标，2-审核中，3-待领取，4-已拒绝，5-已领取） */
export interface NewUserGiftItem {
  id?: string | number | null;
  gearNo: number;
  requiredBet: string;
  rewardAmount: string;
  status: number;
  remark?: string;
}

/** 新会员礼包列表响应 */
export interface NewUserGiftOverview {
  totalValidBet?: string;
  items: NewUserGiftItem[];
}

/** 新会员礼包申请请求 */
export interface ApplyNewUserGiftPayload {
  gearNo: number;
}

/** 新会员礼包领取请求 */
export interface ClaimNewUserGiftPayload {
  id?: string | number | null;
  gearNo?: number;
}

/** 新会员礼包领取响应 */
export interface ClaimNewUserGiftResult {
  id?: string | number;
  orderNo?: string;
  rewardAmount: string;
}

/** 锦标赛多档奖励阶梯 */
export interface ChampionshipRewardTier {
  rank?: number;
  rankFrom?: number;
  rankTo?: number;
  label?: string;
  rate?: number | string;
  percent?: number | string;
  ratio?: number | string;
  rewardRate?: number | string;
}

/** 锦标赛活动项 */
export interface ChampionshipItem {
  id: string;
  title: string;
  /** 1-进行中，0/2-已结束 */
  status: number;
  startTime: string;
  endTime: string;
  prizePool?: string;
  joined: boolean;
  myBetAmount?: string;
  myRank?: number | null;
  gapToPrev?: string | number | null;
  prevBetAmount?: string | number | null;
  rewardTiers?: ChampionshipRewardTier[];
  rewardTiersJson?: string;
  fillVirtualBots?: boolean;
}

/** 锦标赛实时排名项 */
export interface ChampionshipRankItem {
  rank: number;
  userId: string;
  memberAccount?: string;
  betAmount: string;
  isBot?: boolean;
  isVirtual?: boolean;
  virtual?: boolean;
  bot?: boolean;
  isMe?: boolean;
  currentUser?: boolean;
  rewardRate?: number | string;
}

/** 锦标赛实时排名响应（兼容数组或带阶梯/差额的对象结构） */
export interface ChampionshipRanksResponse {
  ranks?: ChampionshipRankItem[];
  list?: ChampionshipRankItem[];
  rewardTiers?: ChampionshipRewardTier[];
  rewardTiersJson?: string;
  myRank?: number | null;
  myBetAmount?: string | number;
  gapToPrev?: string | number | null;
  prevBetAmount?: string | number | null;
}

/** 积分商城账户信息 */
export interface MallAccountInfo {
  userId?: string;
  score: string | number;
  totalEarned?: string | number;
}

/** 积分商城 / 夺宝商品项（kind: 1-实物兑换，2-夺宝活动） */
export interface MallProductItem {
  id: string;
  title: string;
  kind: number;
  coverUrl?: string;
  scoreCost: string | number;
  stock: number;
  taskNum: number;
  soldNum: number;
  prizeCash: string;
  /** 0-上架/进行中，1-已开奖/下架 */
  status: number;
  winCode?: string;
  winnerUserId?: string | number | null;
}

/** 实物兑换下单请求 */
export interface MallExchangePayload {
  productId: string | number;
  quantity?: number;
  receiverInfo: string;
}

/** 夺宝购票请求 */
export interface MallRaffleBuyPayload {
  productId: string | number;
  quantity: number;
}

/** 夺宝购票响应 */
export interface MallRaffleBuyResult {
  orderNo?: string;
  ticketCodes?: string[];
  soldNum?: number;
  taskNum?: number;
  drawn?: boolean;
  winCode?: string;
  winnerUserId?: string | number | null;
}

/** 商城/夺宝订单记录 */
export interface MallOrderItem {
  id: string;
  orderNo: string;
  userId?: string;
  productId: string;
  productTitle?: string;
  /** 1-实物兑换，2-夺宝活动 */
  kind: number;
  scoreSpent: string | number;
  quantity?: number;
  ticketCodes?: string;
  receiverInfo?: string;
  /** 实物：0-待发货，1-已发货；夺宝：0-待开奖，1-已中奖，2-未中奖 */
  status: number;
  createTime: string;
}

/** 保险箱账户概览 */
export interface SafeInfo {
  userId?: string;
  safeBalance: string;
  totalInterest?: string;
  walletBalance: string;
  dailyRate: string;
  updateTime?: string;
}

/** 保险箱转入/转出请求 */
export interface SafeTransferPayload {
  amount: string;
}

/** 保险箱转入/转出响应 */
export interface SafeTransferResult {
  orderNo?: string;
  safeBalance?: string;
  walletBalance?: string;
  amount?: string;
}

/** 保险箱流水记录 */
export interface SafeRecordItem {
  id: string;
  bizNo: string;
  userId?: string;
  memberAccount?: string;
  /** TRANSFER_IN / TRANSFER_OUT / INTEREST */
  recordType: string;
  amount: string;
  balanceAfter: string;
  remark?: string;
  createTime: string;
}

/* ==================== Phase 5：站点公告、站内信与自助工单 ==================== */

/** 公告类型 */
export type NoticeType = 'NORMAL' | 'POPUP_IMAGE' | 'MARQUEE';

/** 站点公告项 */
export interface NoticeItem {
  id: string;
  title: string;
  content: string;
  noticeType?: NoticeType | string;
  imageUrl?: string | null;
  /** 1-启用，0-停用 */
  status?: number;
  sortOrder?: number;
  createTime?: string;
}

/** 多客服分流项 */
export interface CustomerServiceItem {
  id: string | number;
  groupName: string;
  serviceName: string;
  channelType: string;
  contactUrl: string;
  sortOrder?: number;
  status?: number;
}

/** 站内信消息项 */
export interface SiteMessageItem {
  id: string;
  /** 0 表示全员群发，否则为指定会员 ID */
  userId?: string | number;
  title: string;
  content: string;
  /** 0-未读，1-已读 */
  isRead: number | boolean;
  createTime: string;
}

/** 自助工单项 */
export interface WorkOrderItem {
  id: string;
  orderNo: string;
  userId?: string;
  category: string;
  content: string;
  replyContent?: string | null;
  /** 0-待处理，1-已回复 */
  status: number;
  replyBy?: string | null;
  replyTime?: string | null;
  createTime: string;
}

/** 首页轮播 Banner 项 */
export interface H5BannerItem {
  id: string | number;
  title: string;
  imageUrl: string;
  linkUrl?: string | null;
  sortOrder?: number;
  status?: number;
}

/** 提交自助工单请求 */
export interface CreateWorkOrderPayload {
  category: string;
  content: string;
}

/** UTR 掉单补单状态 */
export type ReplenishmentStatus = 'PENDING' | 'APPROVED' | 'REJECTED';

/** C 端自助补单记录 */
export interface H5ReplenishmentItem {
  id: string | number;
  replenishNo?: string;
  rechargeOrderNo?: string | null;
  utrNo: string;
  channelCode?: string | null;
  amount: string | number;
  proofUrl?: string | null;
  status: ReplenishmentStatus | string;
  auditRemark?: string | null;
  createTime?: string;
  auditTime?: string | null;
}

/** 提交 C 端自助补单请求（无需传 userId，由后端登录态自动识别） */
export interface CreateH5ReplenishmentPayload {
  rechargeOrderNo?: string;
  utrNo: string;
  channelCode?: string;
  amount: number | string;
  proofUrl?: string;
}

/* ==================== Phase B：高留存裂变活动闭环 ==================== */

/** 口令红包核销请求 */
export interface GiftCodeRedeemPayload {
  code: string;
}

/** 口令红包核销响应 */
export interface GiftCodeRedeemResult {
  orderNo?: string;
  code?: string;
  title?: string;
  amount?: string;
  rewardAmount?: string;
}

/** 裂变大转盘概览（status: 0-进行中, 1-可提现/可领奖, 2-已领取） */
export interface PddWheelInfo {
  roundNo: number;
  targetAmount: string;
  currentAmount: string;
  spinsLeft: number;
  status: number;
  inviteCount?: number;
  spinAmount?: string;
  recentPrize?: string;
}

/** 裂变大转盘抽奖响应 */
export interface PddWheelSpinResult {
  roundNo?: number;
  spinAmount?: string;
  recentPrize?: string;
  deltaAmount?: string;
  rewardAmount?: string;
  currentAmount: string;
  targetAmount: string;
  spinsLeft: number;
  status: number;
}

/** 裂变大转盘满额领奖响应 */
export interface PddWheelClaimResult {
  orderNo?: string;
  roundNo?: number;
  nextRoundNo?: number;
  rewardAmount?: string;
  amount?: string;
}

export type ActivityTaskType = 'DAILY' | 'WEEKLY';

/** 活动任务配置与进度项（status: 0-进行中, 1-可领取, 2-已领取） */
export interface ActivityTaskItem {
  id: string | number;
  taskCode?: string;
  taskType: ActivityTaskType | string;
  title: string;
  targetBet: string;
  currentBet?: string;
  rewardAmount: string;
  status?: number;
  claimed?: boolean;
  canClaim?: boolean;
  periodKey?: string;
}

/** 任务中心列表响应 */
export interface ActivityTaskOverview {
  dailyBet?: string;
  weeklyBet?: string;
  tasks?: ActivityTaskItem[];
  items?: ActivityTaskItem[];
}

/** 任务领奖响应 */
export interface ClaimActivityTaskResult {
  orderNo?: string;
  taskId?: string | number;
  rewardAmount?: string;
  amount?: string;
}

/** 亏损救济金阶梯档位（对齐后端 ActReliefConfigVO） */
export interface ReliefTierItem {
  id?: string | number;
  minLossAmount: string;
  rewardAmount: string;
}

/** 亏损救济金概览（对齐后端 H5ReliefInfoVO） */
export interface ReliefInfo {
  yesterdayLoss: string;
  eligible: boolean;
  claimed: boolean;
  rewardAmount: string;
  tiers: ReliefTierItem[];
}

/** 领取亏损救济金响应 */
export interface ClaimReliefResult {
  orderNo?: string;
  rewardAmount?: string;
  amount?: string;
}

/** 首充当日净负盈利兜底包（对齐 GET /h5/activity/first-loss-back） */
export interface FirstLossBackInfo {
  enabled?: boolean;
  firstRechargeAmount?: string | number;
  netLoss?: string | number;
  lossAmount?: string | number;
  rebateRate?: string | number;
  rate?: string | number;
  maxReward?: string | number;
  capAmount?: string | number;
  rewardAmount?: string | number;
  eligible?: boolean;
  claimed?: boolean;
  reason?: string;
  statusText?: string;
  firstRechargeDate?: string;
}

/** 领取首充包赔体验金响应 */
export interface ClaimFirstLossBackResult {
  orderNo?: string;
  rewardAmount?: string | number;
  amount?: string | number;
}

/* ==================== Phase C+D：代理团队详情、推广海报与专享福利 ==================== */

/** 代理下级筛单类型（Spec 52） */
export type TeamSubordinateFilter =
  | 'ALL'
  | 'DIRECT'
  | 'PENDING_FIRST_RECHARGE'
  | 'FIRST_RECHARGED'
  | 'INACTIVE_7D';

/** 代理下级成员明细（对齐 GET /h5/growth/team/subordinates） */
export interface TeamSubordinateItem {
  userId?: string | number;
  usernameMasked: string;
  vipLevel: number;
  level: number;
  totalDeposit: string | number;
  totalBet: string | number;
  createdAt: string;
  lastLoginTime?: string | null;
  firstRecharged?: boolean;
}

/** 代理下级成员明细别名（对齐 Spec 52 契约命名） */
export type SubordinateItem = TeamSubordinateItem;

/** 代理下级团队响应（含今日团队业绩汇总） */
export interface TeamSubordinatesResp {
  todayTeamDeposit?: string | number;
  todayTeamBet?: string | number;
  todayDeposit?: string | number;
  todayBet?: string | number;
  records?: TeamSubordinateItem[];
  list?: TeamSubordinateItem[];
  total?: number;
  page?: number;
  size?: number;
}

/** 推广海报配置项（对齐 GET /h5/growth/posters） */
export interface SharePosterItem {
  id: string | number;
  title: string;
  subtitle?: string;
  imageUrl?: string;
  shareDesc?: string;
  sortOrder?: number;
}

/** 专享福利项（绑卡送礼 / 老会员回归） */
export interface SpecialBonusCardInfo {
  eligible?: boolean;
  claimed?: boolean;
  hasBankCard?: boolean;
  hasBoundCard?: boolean;
  boundCard?: boolean;
  bonusAmount?: string | number;
  amount?: string | number;
  inactiveDays?: number;
  minInactiveDays?: number;
  status?: string;
  reason?: string;
}

/** 专享福利概览响应（对齐 GET /h5/activity/special-bonuses） */
export interface SpecialBonusesInfo {
  bindCard?: SpecialBonusCardInfo;
  returnBonus?: SpecialBonusCardInfo;
  bindCardBonusAmount?: string | number;
  bindCardClaimed?: boolean;
  hasBankCard?: boolean;
  hasBoundCard?: boolean;
  returnBonusAmount?: string | number;
  returnBonusClaimed?: boolean;
  returnBonusEligible?: boolean;
}

/** 领取专享福利响应 */
export interface ClaimSpecialBonusResult {
  orderNo?: string;
  amount?: string | number;
  rewardAmount?: string | number;
}

/* ==================== P1 补齐：商城流水/地址簿、超级大奖、代理礼包码、帮助中心与意见反馈 ==================== */

/** 积分收支流水项（对齐 GET /h5/mall/points-records） */
export interface MallPointsRecordItem {
  id: string | number;
  bizNo?: string;
  orderNo?: string;
  bizType?: string;
  type?: string;
  reason?: string;
  remark?: string;
  changePoints?: string | number;
  afterPoints?: string | number;
  points?: string | number;
  delta?: string | number;
  amount?: string | number;
  changeScore?: string | number;
  balanceAfter?: string | number;
  afterScore?: string | number;
  createTime?: string;
  createdAt?: string;
}

/** 收货地址簿项（对齐 GET/POST/DELETE /h5/mall/addresses） */
export interface MallAddressItem {
  id: string | number;
  receiverName: string;
  receiverPhone: string;
  province?: string;
  city?: string;
  district?: string;
  detailAddress: string;
  isDefault?: number | boolean;
  createTime?: string;
}

/** 新增/更新收货地址请求 */
export interface SaveMallAddressPayload {
  id?: string | number;
  receiverName: string;
  receiverPhone: string;
  province?: string;
  city?: string;
  district?: string;
  detailAddress: string;
  isDefault?: number;
}

/** 超级大奖项（对齐 GET /h5/activity/super-jackpots） */
export interface SuperJackpotItem {
  id: string | number;
  title?: string;
  name?: string;
  gameCode?: string;
  gameName?: string;
  minBet?: string | number;
  betAmount?: string | number;
  winMultiplier?: string | number;
  multiplier?: string | number;
  rewardAmount?: string | number;
  bonusAmount?: string | number;
  amount?: string | number;
  /** 'CLAIMABLE' / 'CLAIMED' 或 0-可领取，1-已领取，2-已过期 */
  status?: number | string;
  claimed?: boolean;
  canClaim?: boolean;
  eligible?: boolean;
  createdAt?: string;
  winTime?: string;
  createTime?: string;
}

/** 领取超级大奖响应 */
export interface ClaimSuperJackpotResult {
  orderNo?: string;
  rewardAmount?: string | number;
  amount?: string | number;
}

/** 代理自建礼包码项（对齐 GET /h5/growth/gift-codes） */
export interface AgentGiftCodeItem {
  id: string | number;
  code: string;
  totalAmount?: string | number;
  rewardAmount?: string | number;
  maxCount?: number;
  totalCount?: number;
  remainingCount?: number;
  usedCount?: number;
  claimedCount?: number;
  remainingAmount?: string | number;
  status?: number;
  createTime?: string;
  createdAt?: string;
}

/** 生成代理礼包码请求 */
export interface CreateAgentGiftCodePayload {
  totalAmount: string | number;
  maxCount: number;
}

export type HelpArticleCategory = 'GUIDE' | 'ABOUT' | 'PRIVACY';

/** 帮助中心文章项（对齐 GET /h5/ops/help-articles） */
export interface HelpArticleItem {
  id: string | number;
  category: HelpArticleCategory | string;
  title: string;
  content: string;
  sortOrder?: number;
  createTime?: string;
  updateTime?: string;
}

/** 意见反馈项（对齐 GET /h5/ops/feedbacks） */
export interface FeedbackItem {
  id: string | number;
  title: string;
  content: string;
  replyContent?: string | null;
  reply?: string | null;
  /** 'PENDING' / 'REPLIED' 或 0-待回复，1-已回复 */
  status?: number | string;
  replyTime?: string | null;
  createTime?: string;
  createdAt?: string;
}

/** 提交意见反馈请求 */
export interface CreateFeedbackPayload {
  title: string;
  content: string;
}

export type BetHistoryType = 'ALL' | 'LOTTERY' | 'THIRD';

/** 全局投注历史查询参数 */
export interface BetHistoryQuery {
  type: BetHistoryType;
  page: number;
  size: number;
}

/** 全局投注历史记录项（对齐 GET /h5/game/bet-history） */
export interface BetHistoryItem {
  id?: string | number;
  orderNo?: string;
  roundOrderNo?: string;
  gameType?: 'LOTTERY' | 'THIRD' | string;
  betType?: 'LOTTERY' | 'THIRD' | string;
  type?: string;
  gameCode?: string;
  gameKind?: string;
  gameName?: string;
  providerCode?: string;
  issueNo?: string;
  betAmount: string | number;
  winAmount?: string | number;
  payoutAmount?: string | number;
  status: number | string;
  statusText?: string;
  createTime?: string;
  createdAt?: string;
}

/** 三方游戏收藏与最近游玩响应（对齐 GET /h5/game/third/favorites-recent） */
export interface ThirdFavoritesRecentResp {
  favoriteCodes: string[];
  recentCodes: string[];
}

/** 切换三方游戏收藏请求 */
export interface ToggleThirdFavoritePayload {
  gameCode: string;
}

/** 切换三方游戏收藏响应 */
export interface ToggleThirdFavoriteResp {
  gameCode?: string;
  favorited?: boolean;
  favorite?: boolean;
  isFavorite?: boolean;
}

/** 通用文件上传响应（对齐 POST /h5/common/upload） */
export interface CommonUploadResp {
  url: string;
}

/* ==================== Spec 31：1:1 对齐第二批营销活动与独立记录 ==================== */

/** 邀请阶梯奖档位项 */
export interface InvitationTierItem {
  id: string | number;
  tierId?: string | number;
  tierName?: string;
  title?: string;
  invitedCount?: number;
  inviteCount?: number;
  requiredCount?: number;
  targetCount?: number;
  minInviteCount?: number;
  minRechargeAmount?: string | number;
  minRecharge?: string | number;
  requiredRecharge?: string | number;
  rewardAmount?: string | number;
  bonusAmount?: string | number;
  amount?: string | number;
  claimed?: boolean;
  canClaim?: boolean;
  eligible?: boolean;
  qualified?: boolean;
  status?: number | string;
}

/** 邀请阶梯奖概览（对齐 GET /h5/activity/invitation-bonus） */
export interface InvitationBonusInfo {
  qualifiedCount?: number;
  validInviteCount?: number;
  effectiveInviteCount?: number;
  inviteCount?: number;
  tiers?: InvitationTierItem[];
  list?: InvitationTierItem[];
  items?: InvitationTierItem[];
}

/** 每日流水榜排名项 */
export interface DailyRankItem {
  rank: number;
  userId?: string | number;
  account?: string;
  usernameMasked?: string;
  memberAccount?: string;
  username?: string;
  betAmount?: string | number;
  validBet?: string | number;
  totalBet?: string | number;
  rewardAmount?: string | number;
  bonusAmount?: string | number;
}

/** 每日流水榜概览（对齐 GET /h5/activity/daily-rank） */
export interface DailyRankInfo {
  todayBetAmount?: string | number;
  myTodayBet?: string | number;
  myBetAmount?: string | number;
  myTodayRank?: number | null;
  myRank?: number | null;
  todayRank?: number | null;
  myYesterdayRank?: number | null;
  yesterdayRank?: number | null;
  yesterdayBonus?: string | number;
  yesterdayReward?: string | number;
  rewardAmount?: string | number;
  claimableAmount?: string | number;
  canClaimYesterday?: boolean;
  canClaim?: boolean;
  eligible?: boolean;
  yesterdayClaimed?: boolean;
  claimed?: boolean;
  bonuses?: {
    top1?: string | number;
    top2?: string | number;
    top3?: string | number;
  };
  top1Bonus?: string | number;
  top2Bonus?: string | number;
  top3Bonus?: string | number;
  todayRanks?: DailyRankItem[];
  ranks?: DailyRankItem[];
  topList?: DailyRankItem[];
  list?: DailyRankItem[];
  leaderboard?: DailyRankItem[];
}

/** 存钱罐概览（对齐 GET /h5/activity/piggy-bank） */
export interface PiggyBankInfo {
  savedAmount?: string | number;
  balance?: string | number;
  amount?: string | number;
  totalClaimed?: string | number;
  saveRate?: string | number;
  rate?: string | number;
  piggyBankRate?: string | number;
  minClaimAmount?: string | number;
  minClaim?: string | number;
  canClaim?: boolean;
}

/** 日常复充阶梯档位项 */
export interface RedepositTierItem {
  id: string | number;
  tierId?: string | number;
  tierName?: string;
  title?: string;
  minRechargeAmount?: string | number;
  minRecharge?: string | number;
  minAmount?: string | number;
  minDeposit?: string | number;
  requiredAmount?: string | number;
  rewardAmount?: string | number;
  bonusAmount?: string | number;
  amount?: string | number;
  claimed?: boolean;
  canClaim?: boolean;
  eligible?: boolean;
  qualified?: boolean;
  status?: number | string;
}

/** 日常复充概览（对齐 GET /h5/activity/redeposit-bonus） */
export interface RedepositBonusInfo {
  todayRecharge?: string | number;
  todayDeposit?: string | number;
  redepositAmount?: string | number;
  tiers?: RedepositTierItem[];
  list?: RedepositTierItem[];
  items?: RedepositTierItem[];
}

/** 通用营销领奖响应 */
export interface MarketingClaimResult {
  orderNo?: string;
  claimedAmount?: string | number;
  rewardAmount?: string | number;
  amount?: string | number;
}

/** 成长模块通用分页记录响应 */
export interface GrowthRecordsPageResp<T> {
  records?: T[];
  list?: T[];
  items?: T[];
  total?: number;
  page?: number;
  pageNo?: number;
  size?: number;
  pageSize?: number;
}

/** VIP 领奖记录项（对齐 GET /h5/growth/vip/records） */
export interface VipRecordItem {
  id: string | number;
  orderNo?: string;
  sourceOrderNo?: string;
  rewardType?: VipRewardType | string;
  sourceType?: string;
  levelId?: number;
  vipLevel?: number;
  levelBefore?: number;
  levelAfter?: number;
  rewardAmount?: string | number;
  amount?: string | number;
  expDelta?: number;
  createTime?: string;
  createdAt?: string;
}

/** 洗码记录项（对齐 GET /h5/growth/wash/records） */
export interface WashRecordItem {
  id: string | number;
  orderNo?: string;
  betAmount?: string | number;
  washRate?: string | number;
  washAmount?: string | number;
  amount?: string | number;
  vipLevel?: number;
  createTime?: string;
  createdAt?: string;
}

/** 佣金结算明细项（对齐 GET /h5/growth/rebate/records） */
export interface RebateRecordItem {
  id: string | number;
  orderNo?: string;
  fromUserId?: string | number;
  fromAccount?: string;
  distance?: number;
  gameKind?: string;
  betAmount?: string | number;
  rebateRate?: string | number;
  rebateAmount?: string | number;
  amount?: string | number;
  createTime?: string;
  createdAt?: string;
}

/* ==================== Spec 45：团队合伙人阶梯与高级代理申请 ==================== */

/** 团队合伙人阶梯项 */
export interface PartnerTierItem {
  id: string | number;
  tierName: string;
  minActiveMembers: number;
  minTeamBet: string | number;
  bonusAmount: string | number;
  sortOrder?: number;
  status?: number;
  achieved?: boolean;
}

/** 代理申请状态信息 */
export interface AgentApplicationInfo {
  id?: string | number;
  status?: 'PENDING' | 'APPROVED' | 'REJECTED' | string;
  contactInfo?: string;
  promoPlan?: string;
  auditRemark?: string;
  createTime?: string;
  auditTime?: string;
}

/** 团队合伙人阶梯进度响应（对齐 GET /h5/growth/partner-progress） */
export interface PartnerProgressResp {
  activeMembers?: number;
  directActiveCount?: number;
  teamBet?: string | number;
  teamValidBet?: string | number;
  currentTierName?: string;
  tiers?: PartnerTierItem[];
  list?: PartnerTierItem[];
  latestApplication?: AgentApplicationInfo | null;
  application?: AgentApplicationInfo | null;
  applicationStatus?: string | null;
}

/** 高级代理申请请求（对齐 POST /h5/growth/agent-apply） */
export interface AgentApplyPayload {
  contactInfo: string;
  promoPlan: string;
}

/** 高级代理申请响应 */
export interface AgentApplyResp {
  id?: string | number;
  status?: string;
  message?: string;
}

/* ==================== Spec 47：公开落地页模板引擎 ==================== */

export type LandingTemplateType = 'APP_STORE_IMITATION' | 'BONUS_CLAIM' | 'VIP_PROMO' | string;

/** 落地页玩家评论项 */
export interface LandingReviewItem {
  user?: string;
  username?: string;
  score?: number;
  rating?: number;
  content?: string;
  time?: string;
}

/** 落地页配置响应（对齐 GET /h5/public/landing/{pageCode}） */
export interface LandingPageConfig {
  id?: string | number;
  pageCode: string;
  pageName?: string;
  templateType: LandingTemplateType;
  channelCode?: string;
  title: string;
  subtitle?: string;
  appIconUrl?: string;
  ratingScore?: number | string;
  downloadText?: string;
  developerName?: string;
  screenshots?: string[];
  screenshotsJson?: string;
  reviews?: LandingReviewItem[];
  reviewsJson?: string;
  ctaText?: string;
  targetUrl?: string;
  pvCount?: number;
  clickCount?: number;
  status?: number;
}

/** 落地页点击埋点响应 */
export interface LandingClickResp {
  ok?: boolean;
  targetUrl?: string;
  clickCount?: number;
}

/* ==================== Spec 53：海外合规与负责任博彩 ==================== */

export type LegalDocType = 'TERMS' | 'PRIVACY' | 'RESPONSIBLE_GAMING' | 'COOKIE';

/** 动态法律协议文档 */
export interface LegalDocItem {
  id?: string | number;
  docType: LegalDocType;
  locale: string;
  version: string;
  title: string;
  contentMd: string;
  contentHtml?: string | null;
  requireReconsent?: boolean | number;
  published?: boolean | number;
  updateTime?: string;
}

/** 协议签署确认请求 */
export interface LegalConsentPayload {
  docType: LegalDocType;
  version: string;
}

/** 待生效放宽限额单项 */
export interface ResponsibleGamingPendingLimitItem {
  value: string | number;
  effectiveAt: string;
}

export type ResponsibleGamingPendingLimitKey =
  | 'dailyDepositLimit'
  | 'weeklyDepositLimit'
  | 'monthlyDepositLimit'
  | 'dailyLossLimit';

/** 待生效放宽限额配置（对齐后端 Map<fieldName, { value, effectiveAt }>） */
export type ResponsibleGamingPendingLimits = Partial<
  Record<ResponsibleGamingPendingLimitKey, ResponsibleGamingPendingLimitItem>
>;

/** 负责任博彩配置与状态 */
export interface ResponsibleGamingInfo {
  userId?: string | number;
  enabled?: boolean;
  restricted?: boolean;
  dailyDepositLimit?: string | number | null;
  weeklyDepositLimit?: string | number | null;
  monthlyDepositLimit?: string | number | null;
  dailyLossLimit?: string | number | null;
  coolingOffUntil?: string | null;
  selfExcludedUntil?: string | null;
  pendingLimits?: ResponsibleGamingPendingLimits | null;
  pendingLimitsJson?: string | null;
  updateTime?: string | null;
}

/** 保存负责任博彩设置请求 */
export interface SaveResponsibleGamingPayload {
  dailyDepositLimit?: string | number | null;
  weeklyDepositLimit?: string | number | null;
  monthlyDepositLimit?: string | number | null;
  dailyLossLimit?: string | number | null;
  coolingOffHours?: number | null;
  selfExcludeDays?: number | null;
}

export type KycStatus = 'UNSUBMITTED' | 'PENDING' | 'APPROVED' | 'REJECTED';

export type KycIdType = 'ID_CARD' | 'PASSPORT' | 'DRIVER_LICENSE';

/** KYC 实名状态与最新提交记录（仅返脱敏证件号） */
export interface KycSubmissionInfo {
  id?: string | number | null;
  status: KycStatus;
  realName?: string | null;
  idType?: KycIdType | string | null;
  idNumberMasked?: string | null;
  frontImageUrl?: string | null;
  backImageUrl?: string | null;
  selfieUrl?: string | null;
  rejectReason?: string | null;
  reviewTime?: string | null;
  createTime?: string | null;
}

/** 提交 KYC 实名请求 */
export interface SubmitKycPayload {
  realName: string;
  idType: KycIdType;
  idNumber: string;
  frontImageUrl: string;
  backImageUrl?: string;
  selfieUrl: string;
}
