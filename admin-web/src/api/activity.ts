import { http } from '@/utils/http'
import type {
  ActGiftCodeRecord,
  ActInvitationTierRecord,
  ActRedepositTierRecord,
  ActReliefConfigRecord,
  ActTaskConfigRecord,
  ActTaskType,
  ActTierConfigRecord,
  ActTurntableSlotRecord,
  AuditActionParams,
  ChampionshipRecord,
  CheckInRecord,
  CreateChampionshipParams,
  CreateGiftCodeParams,
  FirstLossBackConfig,
  FirstLossBackRunResult,
  NewUserGiftRecord,
  PageQuery,
  PageResult,
  SaveActTaskConfigParams,
  SaveInvitationTierParams,
  SaveRedepositTierParams,
  SaveSuperJackpotRuleParams,
  SuperJackpotRecord,
  SuperJackpotRuleRecord,
  UpdateActReliefConfigParams,
  UpdateActTierConfigParams,
  UpdateActTurntableSlotParams,
  UpdateGiftCodeStatusParams
} from '@/types/api'

export interface CheckInRecordQuery extends PageQuery {
  userId?: string
  memberAccount?: string
  periodKey?: string
}

export interface NewUserGiftQuery extends PageQuery {
  userId?: string
  memberAccount?: string
  status?: number | ''
}

export interface ChampionshipQuery extends PageQuery {
  title?: string
  status?: number | ''
}

/**
 * 分页查询每日签到记录
 */
export function fetchCheckInRecords(
  params: CheckInRecordQuery
): Promise<PageResult<CheckInRecord>> {
  return http.get<PageResult<CheckInRecord>>('/admin/activity/check-in/records', { params })
}

/**
 * 分页查询新会员礼包审核记录
 */
export function fetchNewUserRecords(
  params: NewUserGiftQuery
): Promise<PageResult<NewUserGiftRecord>> {
  return http.get<PageResult<NewUserGiftRecord>>('/admin/activity/new-user/records', { params })
}

/**
 * 审核通过新会员礼包申请
 */
export function passNewUserGift(
  id: string | number,
  data?: AuditActionParams
): Promise<void> {
  return http.post<void, AuditActionParams>(`/admin/activity/new-user/${id}/pass`, data ?? {}, {
    noMutationReplay: true
  })
}

/**
 * 拒绝新会员礼包申请
 */
export function rejectNewUserGift(
  id: string | number,
  data: AuditActionParams
): Promise<void> {
  return http.post<void, AuditActionParams>(`/admin/activity/new-user/${id}/reject`, data, {
    noMutationReplay: true
  })
}

/**
 * 分页查询锦标赛列表（兼容 PageResult 与数组响应）
 */
export function fetchChampionshipList(
  params: ChampionshipQuery
): Promise<PageResult<ChampionshipRecord> | ChampionshipRecord[]> {
  return http.get<PageResult<ChampionshipRecord> | ChampionshipRecord[]>(
    '/admin/activity/championship/list',
    { params }
  )
}

/**
 * 新建锦标赛
 */
export function createChampionship(data: CreateChampionshipParams): Promise<ChampionshipRecord | void> {
  return http.post<ChampionshipRecord | void, CreateChampionshipParams>(
    '/admin/activity/championship/create',
    data,
    { noMutationReplay: true }
  )
}

export interface ActTierQuery {
  actCode?: string
  status?: number | ''
}

/**
 * 查询活动档位配置列表
 */
export function fetchActivityTiers(
  params?: ActTierQuery
): Promise<ActTierConfigRecord[] | PageResult<ActTierConfigRecord>> {
  return http.get<ActTierConfigRecord[] | PageResult<ActTierConfigRecord>>(
    '/admin/activity/tiers',
    { params }
  )
}

/**
 * 更新活动档位配置
 */
export function updateActivityTier(
  id: string | number,
  data: UpdateActTierConfigParams
): Promise<ActTierConfigRecord | void> {
  return http.put<ActTierConfigRecord | void, UpdateActTierConfigParams>(
    `/admin/activity/tiers/${id}`,
    data,
    { noMutationReplay: true }
  )
}

/**
 * 查询大转盘奖池配置列表
 */
export function fetchTurntableSlots(): Promise<
  ActTurntableSlotRecord[] | PageResult<ActTurntableSlotRecord>
> {
  return http.get<ActTurntableSlotRecord[] | PageResult<ActTurntableSlotRecord>>(
    '/admin/activity/turntable-slots'
  )
}

/**
 * 更新大转盘奖池配置
 */
export function updateTurntableSlot(
  id: string | number,
  data: UpdateActTurntableSlotParams
): Promise<ActTurntableSlotRecord | void> {
  return http.put<ActTurntableSlotRecord | void, UpdateActTurntableSlotParams>(
    `/admin/activity/turntable-slots/${id}`,
    data,
    { noMutationReplay: true }
  )
}

export interface GiftCodeQuery extends PageQuery {
  batchNo?: string
  code?: string
  status?: number | ''
}

/**
 * 分页查询口令红包列表（兼容 PageResult 与数组响应）
 */
export function fetchGiftCodes(
  params?: GiftCodeQuery
): Promise<PageResult<ActGiftCodeRecord> | ActGiftCodeRecord[]> {
  return http.get<PageResult<ActGiftCodeRecord> | ActGiftCodeRecord[]>(
    '/admin/activity/gift-codes',
    { params }
  )
}

/**
 * 新增口令红包
 */
export function createGiftCode(data: CreateGiftCodeParams): Promise<ActGiftCodeRecord | void> {
  return http.post<ActGiftCodeRecord | void, CreateGiftCodeParams>(
    '/admin/activity/gift-codes',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 更新口令红包启停状态
 */
export function updateGiftCodeStatus(
  id: string | number,
  data: UpdateGiftCodeStatusParams
): Promise<void> {
  return http.post<void, UpdateGiftCodeStatusParams>(
    `/admin/activity/gift-codes/${id}/status`,
    data,
    { noMutationReplay: true }
  )
}

export interface ActivityTaskQuery {
  taskType?: ActTaskType | ''
  status?: number | ''
}

/**
 * 查询打码任务配置列表
 */
export function fetchActivityTasks(
  params?: ActivityTaskQuery
): Promise<ActTaskConfigRecord[] | PageResult<ActTaskConfigRecord>> {
  return http.get<ActTaskConfigRecord[] | PageResult<ActTaskConfigRecord>>(
    '/admin/activity/tasks',
    { params }
  )
}

/**
 * 新增打码任务配置
 */
export function createActivityTask(
  data: SaveActTaskConfigParams
): Promise<ActTaskConfigRecord | void> {
  return http.post<ActTaskConfigRecord | void, SaveActTaskConfigParams>(
    '/admin/activity/tasks',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 更新打码任务配置
 */
export function updateActivityTask(
  id: string | number,
  data: SaveActTaskConfigParams
): Promise<ActTaskConfigRecord | void> {
  return http.put<ActTaskConfigRecord | void, SaveActTaskConfigParams>(
    `/admin/activity/tasks/${id}`,
    data,
    { noMutationReplay: true }
  )
}

/**
 * 查询亏损救济金配置列表
 */
export function fetchReliefConfigs(): Promise<
  ActReliefConfigRecord[] | PageResult<ActReliefConfigRecord>
> {
  return http.get<ActReliefConfigRecord[] | PageResult<ActReliefConfigRecord>>(
    '/admin/activity/relief-configs'
  )
}

/**
 * 新增亏损救济金配置
 */
export function createReliefConfig(
  data: UpdateActReliefConfigParams
): Promise<ActReliefConfigRecord | void> {
  return http.post<ActReliefConfigRecord | void, UpdateActReliefConfigParams>(
    '/admin/activity/relief-configs',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 更新亏损救济金配置
 */
export function updateReliefConfig(
  id: string | number,
  data: UpdateActReliefConfigParams
): Promise<ActReliefConfigRecord | void> {
  return http.put<ActReliefConfigRecord | void, UpdateActReliefConfigParams>(
    `/admin/activity/relief-configs/${id}`,
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除亏损救济金配置
 */
export function deleteReliefConfig(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/activity/relief-configs/${id}`, {
    noMutationReplay: true
  })
}

/**
 * 查询邀请阶梯奖励配置列表
 */
export function fetchInvitationTiers(): Promise<
  ActInvitationTierRecord[] | PageResult<ActInvitationTierRecord>
> {
  return http.get<ActInvitationTierRecord[] | PageResult<ActInvitationTierRecord>>(
    '/admin/activity/invitation-tiers'
  )
}

/**
 * 新增或更新邀请阶梯奖励配置
 */
export function saveInvitationTier(
  data: SaveInvitationTierParams
): Promise<ActInvitationTierRecord | void> {
  return http.post<ActInvitationTierRecord | void, SaveInvitationTierParams>(
    '/admin/activity/invitation-tiers',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除邀请阶梯奖励配置
 */
export function deleteInvitationTier(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/activity/invitation-tiers/${id}`, {
    noMutationReplay: true
  })
}

/**
 * 查询日常复充阶梯配置列表
 */
export function fetchRedepositTiers(): Promise<
  ActRedepositTierRecord[] | PageResult<ActRedepositTierRecord>
> {
  return http.get<ActRedepositTierRecord[] | PageResult<ActRedepositTierRecord>>(
    '/admin/activity/redeposit-tiers'
  )
}

/**
 * 新增或更新日常复充阶梯配置
 */
export function saveRedepositTier(
  data: SaveRedepositTierParams
): Promise<ActRedepositTierRecord | void> {
  return http.post<ActRedepositTierRecord | void, SaveRedepositTierParams>(
    '/admin/activity/redeposit-tiers',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除日常复充阶梯配置
 */
export function deleteRedepositTier(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/activity/redeposit-tiers/${id}`, {
    noMutationReplay: true
  })
}

export interface SuperJackpotRuleQuery {
  gameCode?: string
  status?: number | ''
}

/**
 * 查询超级大奖触发规则配置列表
 */
export function fetchSuperJackpotRules(
  params?: SuperJackpotRuleQuery
): Promise<SuperJackpotRuleRecord[] | PageResult<SuperJackpotRuleRecord>> {
  return http.get<SuperJackpotRuleRecord[] | PageResult<SuperJackpotRuleRecord>>(
    '/admin/activity/super-jackpot/rules',
    { params }
  )
}

/**
 * 新增或更新超级大奖触发规则
 */
export function saveSuperJackpotRule(
  data: SaveSuperJackpotRuleParams
): Promise<SuperJackpotRuleRecord | void> {
  return http.post<SuperJackpotRuleRecord | void, SaveSuperJackpotRuleParams>(
    '/admin/activity/super-jackpot/rules',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除超级大奖触发规则
 */
export function deleteSuperJackpotRule(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/activity/super-jackpot/rules/${id}`, {
    noMutationReplay: true
  })
}

export interface SuperJackpotRecordQuery extends PageQuery {
  userId?: string
  gameCode?: string
  status?: string
}

/**
 * 分页查询超级大奖中奖与领取记录
 */
export function fetchSuperJackpotRecords(
  params: SuperJackpotRecordQuery
): Promise<PageResult<SuperJackpotRecord> | SuperJackpotRecord[]> {
  return http.get<PageResult<SuperJackpotRecord> | SuperJackpotRecord[]>(
    '/admin/activity/super-jackpot/records',
    { params }
  )
}

/**
 * 查询首充负盈利兜底配置
 */
export function fetchFirstLossBackConfig(): Promise<FirstLossBackConfig> {
  return http.get<FirstLossBackConfig>('/admin/activity/first-loss-back/config')
}

/**
 * 更新首充负盈利兜底配置
 */
export function updateFirstLossBackConfig(
  data: FirstLossBackConfig
): Promise<FirstLossBackConfig | void> {
  return http.put<FirstLossBackConfig | void, FirstLossBackConfig>(
    '/admin/activity/first-loss-back/config',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 立即执行首充负盈利兜底自动派发
 */
export function runFirstLossBackAutoPayout(): Promise<FirstLossBackRunResult | void> {
  return http.post<FirstLossBackRunResult | void, Record<string, never>>(
    '/admin/activity/first-loss-back/run-auto-payout',
    {},
    { noMutationReplay: true }
  )
}
