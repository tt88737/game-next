import { http } from '@/utils/http'
import type {
  BatchActionResultVO,
  BatchUpdateLotteryPlaysParams,
  CreateGameCategoryParams,
  CreateGameProviderParams,
  CreateThirdGameCatalogParams,
  GameCategoryRecord,
  GameLotteryPlayConfigRecord,
  GameLotteryRoomConfigRecord,
  GameProviderRecord,
  LotteryBetRecord,
  LotteryIssueRecord,
  LotteryWinRateConfigRecord,
  PageQuery,
  PageResult,
  PresetLotteryIssueParams,
  ProviderActionResult,
  PullProviderOrdersParams,
  RecoverBalanceParams,
  StrandedBalanceRecord,
  SyncLotteryPlaysParams,
  ThirdApiErrorLogRecord,
  ThirdBetRecord,
  ThirdBlacklistRecord,
  ThirdBlacklistSaveParams,
  ThirdGameCatalogRecord,
  ThirdHighWinAlertRecord,
  ThirdRecoveryLogRecord,
  ThirdTxRecord,
  TrxBlockRecord,
  UpdateGameCategoryParams,
  UpdateGameProviderParams,
  UpdateLotteryPlayParams,
  UpdateLotteryRoomParams,
  UpdateLotteryWinRateParams,
  UpdateThirdCatalogStatusParams,
  UpdateThirdGameCatalogParams
} from '@/types/api'

export interface LotteryIssueQuery extends PageQuery {
  gameKind?: string
  roomCode?: string
  status?: number | ''
}

export interface LotteryBetQuery extends PageQuery {
  gameKind?: string
  memberAccount?: string
  issueNo?: string
}

export interface ThirdCatalogQuery {
  categoryCode?: string
  providerCode?: string
  keyword?: string
  status?: number | ''
}

export interface GameCategoryQuery {
  keyword?: string
  status?: number | ''
}

export interface GameProviderQuery {
  keyword?: string
  status?: number | ''
}

export interface LotteryConfigQuery {
  gameKind?: string
  status?: number | ''
}

export const GAME_KIND_OPTIONS = [
  { label: 'WinGo', value: 'WINGO' },
  { label: 'TrxWinGo', value: 'TRX_WINGO' },
  { label: '5D', value: 'FIVE_D' },
  { label: 'K3', value: 'K3' },
  { label: '龙虎斗', value: 'DRAGON_TIGER' }
] as const

export function formatGameKindLabel(gameKind?: string): string {
  if (!gameKind) return '-'
  const matched = GAME_KIND_OPTIONS.find(
    (item) => item.value.toUpperCase() === gameKind.toUpperCase() || item.label.toUpperCase() === gameKind.toUpperCase()
  )
  return matched ? matched.label : gameKind
}

/**
 * 分页查询彩票期号列表
 */
export function fetchLotteryIssues(
  params: LotteryIssueQuery
): Promise<PageResult<LotteryIssueRecord>> {
  return http.get<PageResult<LotteryIssueRecord>>('/admin/game/lottery/issues', { params })
}

/**
 * 设置期号预设开奖号
 */
export function presetLotteryIssue(
  id: string | number,
  data: PresetLotteryIssueParams
): Promise<void> {
  return http.post<void, PresetLotteryIssueParams>(
    `/admin/game/lottery/issues/${id}/preset`,
    data,
    { noMutationReplay: true }
  )
}

/**
 * 立即触发人工开奖结算
 */
export function drawLotteryIssueNow(id: string | number): Promise<void> {
  return http.post<void, Record<string, never>>(
    `/admin/game/lottery/issues/${id}/draw-now`,
    {},
    { noMutationReplay: true }
  )
}

/**
 * 分页查询统一彩票注单列表
 */
export function fetchLotteryBets(params: LotteryBetQuery): Promise<PageResult<LotteryBetRecord>> {
  return http.get<PageResult<LotteryBetRecord>>('/admin/game/lottery/bets', { params })
}

/**
 * 查询三方游戏目录列表（兼容数组与分页响应）
 */
export function fetchThirdCatalog(
  params?: ThirdCatalogQuery
): Promise<ThirdGameCatalogRecord[] | PageResult<ThirdGameCatalogRecord>> {
  return http.get<ThirdGameCatalogRecord[] | PageResult<ThirdGameCatalogRecord>>(
    '/admin/game/third/catalog',
    { params }
  )
}

/**
 * 切换三方游戏目录状态（1正常 / 0维护中）
 */
export function updateThirdCatalogStatus(
  id: string | number,
  data: UpdateThirdCatalogStatusParams
): Promise<void> {
  return http.post<void, UpdateThirdCatalogStatusParams>(
    `/admin/game/third/catalog/${id}/status`,
    data,
    { noMutationReplay: true }
  )
}

/**
 * 新增三方游戏目录
 */
export function createThirdGameCatalog(data: CreateThirdGameCatalogParams): Promise<void> {
  return http.post<void, CreateThirdGameCatalogParams>('/admin/game/third/catalog', data, {
    noMutationReplay: true
  })
}

/**
 * 更新三方游戏目录
 */
export function updateThirdGameCatalog(
  id: string | number,
  data: UpdateThirdGameCatalogParams
): Promise<void> {
  return http.put<void, UpdateThirdGameCatalogParams>(`/admin/game/third/catalog/${id}`, data, {
    noMutationReplay: true
  })
}

/**
 * 查询游戏大类列表（兼容数组与分页响应）
 */
export function fetchGameCategories(
  params?: GameCategoryQuery
): Promise<GameCategoryRecord[] | PageResult<GameCategoryRecord>> {
  return http.get<GameCategoryRecord[] | PageResult<GameCategoryRecord>>(
    '/admin/game/categories',
    { params }
  )
}

/**
 * 新增游戏大类
 */
export function createGameCategory(data: CreateGameCategoryParams): Promise<void> {
  return http.post<void, CreateGameCategoryParams>('/admin/game/categories', data, {
    noMutationReplay: true
  })
}

/**
 * 更新游戏大类
 */
export function updateGameCategory(
  id: string | number,
  data: UpdateGameCategoryParams
): Promise<void> {
  return http.put<void, UpdateGameCategoryParams>(`/admin/game/categories/${id}`, data, {
    noMutationReplay: true
  })
}

/**
 * 查询三方游戏厂商列表（兼容数组与分页响应）
 */
export function fetchGameProviders(
  params?: GameProviderQuery
): Promise<GameProviderRecord[] | PageResult<GameProviderRecord>> {
  return http.get<GameProviderRecord[] | PageResult<GameProviderRecord>>(
    '/admin/game/providers',
    { params }
  )
}

/**
 * 新增三方游戏厂商
 */
export function createGameProvider(data: CreateGameProviderParams): Promise<void> {
  return http.post<void, CreateGameProviderParams>('/admin/game/providers', data, {
    noMutationReplay: true
  })
}

/**
 * 更新三方游戏厂商
 */
export function updateGameProvider(
  id: string | number,
  data: UpdateGameProviderParams
): Promise<void> {
  return http.put<void, UpdateGameProviderParams>(`/admin/game/providers/${id}`, data, {
    noMutationReplay: true
  })
}

/**
 * 同步三方厂商游戏目录（Spec 41）
 */
export function syncProviderGames(code: string): Promise<ProviderActionResult> {
  return http.post<ProviderActionResult, Record<string, never>>(
    `/admin/game/providers/${encodeURIComponent(code)}/sync-games`,
    {},
    { noMutationReplay: true }
  )
}

/**
 * 手动拉取三方厂商注单（Spec 41）
 */
export function pullProviderOrders(
  code: string,
  params?: PullProviderOrdersParams
): Promise<ProviderActionResult> {
  return http.post<ProviderActionResult, PullProviderOrdersParams>(
    `/admin/game/providers/${encodeURIComponent(code)}/pull-orders`,
    params ?? {},
    { noMutationReplay: true }
  )
}

/**
 * 测试三方厂商连通性（Spec 41）
 */
export function testProviderConnection(code: string): Promise<ProviderActionResult> {
  return http.post<ProviderActionResult, Record<string, never>>(
    `/admin/game/providers/${encodeURIComponent(code)}/test-connection`,
    {},
    { noMutationReplay: true }
  )
}

/**
 * 查询彩票房间配置列表（兼容数组与分页响应）
 */
export function fetchLotteryRooms(
  params?: LotteryConfigQuery
): Promise<GameLotteryRoomConfigRecord[] | PageResult<GameLotteryRoomConfigRecord>> {
  return http.get<GameLotteryRoomConfigRecord[] | PageResult<GameLotteryRoomConfigRecord>>(
    '/admin/game/lottery/rooms',
    { params }
  )
}

/**
 * 更新彩票房间配置
 */
export function updateLotteryRoom(
  id: string | number,
  data: UpdateLotteryRoomParams
): Promise<void> {
  return http.put<void, UpdateLotteryRoomParams>(`/admin/game/lottery/rooms/${id}`, data, {
    noMutationReplay: true
  })
}

/**
 * 查询彩票玩法赔率与限红配置列表（兼容数组与分页响应）
 */
export function fetchLotteryPlays(
  params?: LotteryConfigQuery
): Promise<GameLotteryPlayConfigRecord[] | PageResult<GameLotteryPlayConfigRecord>> {
  return http.get<GameLotteryPlayConfigRecord[] | PageResult<GameLotteryPlayConfigRecord>>(
    '/admin/game/lottery/plays',
    { params }
  )
}

/**
 * 更新彩票玩法赔率与限红配置
 */
export function updateLotteryPlay(
  id: string | number,
  data: UpdateLotteryPlayParams
): Promise<void> {
  return http.put<void, UpdateLotteryPlayParams>(`/admin/game/lottery/plays/${id}`, data, {
    noMutationReplay: true
  })
}

/**
 * 批量更新彩票玩法限红与启停状态
 */
export function batchUpdateLotteryPlays(data: BatchUpdateLotteryPlaysParams): Promise<void> {
  return http.post<void, BatchUpdateLotteryPlaysParams>(
    '/admin/game/lottery/plays/batch-update',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 一键同步同类型彩种玩法赔率与限红（如 WinGo -> TrxWinGo）
 */
export function syncLotteryPlaysKind(data: SyncLotteryPlaysParams): Promise<void> {
  return http.post<void, SyncLotteryPlaysParams>('/admin/game/lottery/plays/sync-kind', data, {
    noMutationReplay: true
  })
}

/**
 * 查询彩票自动控盘配置列表
 */
export function fetchLotteryWinRates(): Promise<
  LotteryWinRateConfigRecord[] | PageResult<LotteryWinRateConfigRecord>
> {
  return http.get<LotteryWinRateConfigRecord[] | PageResult<LotteryWinRateConfigRecord>>(
    '/admin/game/win-rates'
  )
}

/**
 * 更新彩票自动控盘配置
 */
export function updateLotteryWinRate(
  id: string | number,
  data: UpdateLotteryWinRateParams
): Promise<void> {
  return http.put<void, UpdateLotteryWinRateParams>(`/admin/game/win-rates/${id}`, data, {
    noMutationReplay: true
  })
}

export interface ThirdApiErrorLogQuery extends PageQuery {
  providerCode?: string
  direction?: string
  apiAction?: string
  roundOrderNo?: string
  userId?: string
}

/**
 * 分页查询三方游戏 API 故障日志
 */
export function fetchThirdErrorLogs(
  params: ThirdApiErrorLogQuery
): Promise<PageResult<ThirdApiErrorLogRecord> | ThirdApiErrorLogRecord[]> {
  return http.get<PageResult<ThirdApiErrorLogRecord> | ThirdApiErrorLogRecord[]>(
    '/admin/game/third-error-logs',
    { params }
  )
}

export interface ThirdBetQuery extends PageQuery {
  categoryCode?: string
  providerCode?: string
  gameCode?: string
  account?: string
  roundOrderNo?: string
  outcome?: string
}

/**
 * 分页查询三方游戏注单明细
 */
export function fetchThirdBets(
  params: ThirdBetQuery
): Promise<PageResult<ThirdBetRecord> | ThirdBetRecord[]> {
  return http.get<PageResult<ThirdBetRecord> | ThirdBetRecord[]>('/admin/game/third/bets', {
    params
  })
}

export interface ThirdTxQuery extends PageQuery {
  providerCode?: string
  gameCode?: string
  account?: string
  roundOrderNo?: string
  externalTxId?: string
  action?: string
}

/**
 * 分页查询无缝钱包交易流水
 */
export function fetchThirdTxs(
  params: ThirdTxQuery
): Promise<PageResult<ThirdTxRecord> | ThirdTxRecord[]> {
  return http.get<PageResult<ThirdTxRecord> | ThirdTxRecord[]>('/admin/game/third/txs', {
    params
  })
}

export interface StrandedBalanceQuery extends PageQuery {
  providerCode?: string
  account?: string
}

/**
 * 查询三方场馆滞留余额列表
 */
export function fetchStrandedBalances(
  params?: StrandedBalanceQuery
): Promise<PageResult<StrandedBalanceRecord> | StrandedBalanceRecord[]> {
  return http.get<PageResult<StrandedBalanceRecord> | StrandedBalanceRecord[]>(
    '/admin/game/third/stranded-balances',
    { params }
  )
}

/**
 * 单笔或批量回收三方滞留余额
 */
export function recoverThirdBalance(data: RecoverBalanceParams): Promise<void> {
  return http.post<void, RecoverBalanceParams>('/admin/game/third/recover-balance', data, {
    noMutationReplay: true
  })
}

export interface ThirdRecoveryLogQuery extends PageQuery {
  providerCode?: string
  account?: string
  recoveryNo?: string
  status?: string
}

/**
 * 分页查询三方余额回收台账
 */
export function fetchThirdRecoveryLogs(
  params: ThirdRecoveryLogQuery
): Promise<PageResult<ThirdRecoveryLogRecord> | ThirdRecoveryLogRecord[]> {
  return http.get<PageResult<ThirdRecoveryLogRecord> | ThirdRecoveryLogRecord[]>(
    '/admin/game/third/recovery-logs',
    { params }
  )
}

export interface TrxBlockQuery extends PageQuery {
  issueNo?: string
  status?: number | ''
}

/**
 * 分页查询波场 TRX_WINGO 区块哈希开奖溯源
 */
export function fetchTrxBlocks(
  params: TrxBlockQuery
): Promise<PageResult<TrxBlockRecord> | TrxBlockRecord[]> {
  return http.get<PageResult<TrxBlockRecord> | TrxBlockRecord[]>(
    '/admin/game/lottery/trx-blocks',
    { params }
  )
}

export interface ThirdBlacklistQuery extends PageQuery {
  keyword?: string
  userId?: string | number
  account?: string
  providerCode?: string
}

/**
 * 分页查询三方厂商级准入黑名单
 */
export function fetchThirdBlacklist(
  params?: ThirdBlacklistQuery
): Promise<PageResult<ThirdBlacklistRecord> | ThirdBlacklistRecord[]> {
  return http.get<PageResult<ThirdBlacklistRecord> | ThirdBlacklistRecord[]>(
    '/admin/game/third/blacklist',
    { params }
  )
}

/**
 * 新增三方厂商级准入黑名单
 */
export function saveThirdBlacklist(data: ThirdBlacklistSaveParams): Promise<void> {
  return http.post<void, ThirdBlacklistSaveParams>('/admin/game/third/blacklist', data, {
    noMutationReplay: true
  })
}

/**
 * 解除三方厂商级准入黑名单
 */
export function deleteThirdBlacklist(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/game/third/blacklist/${id}`, {
    noMutationReplay: true
  })
}

export interface ThirdHighWinAlertQuery extends PageQuery {
  minWinAmount?: number | string
  providerCode?: string
}

/**
 * 查询三方异常大额盈利告警
 */
export function fetchThirdHighWinAlerts(
  params?: ThirdHighWinAlertQuery
): Promise<PageResult<ThirdHighWinAlertRecord> | ThirdHighWinAlertRecord[]> {
  return http.get<PageResult<ThirdHighWinAlertRecord> | ThirdHighWinAlertRecord[]>(
    '/admin/game/third/high-win-alerts',
    { params }
  )
}

export interface BatchThirdCatalogStatusParams {
  ids: Array<string | number>
  status: 0 | 1
}

/**
 * 批量上架 / 下架三方游戏目录
 */
export function batchUpdateThirdCatalogStatus(
  data: BatchThirdCatalogStatusParams
): Promise<BatchActionResultVO> {
  return http.post<BatchActionResultVO, BatchThirdCatalogStatusParams>(
    '/admin/game/third/catalog/batch-status',
    data,
    { noMutationReplay: true }
  )
}
