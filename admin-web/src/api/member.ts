import { http } from '@/utils/http'
import type {
  AuditKycParams,
  BatchActionResultVO,
  BrushMonitorRecord,
  CreateMemberBlacklistParams,
  CreateMemberVisitParams,
  CreateRiskPenaltyParams,
  KycSubmissionRecord,
  LargePayoutMonitorRecord,
  ManualAdjustParams,
  MemberBankCardRecord,
  MemberBlacklistRecord,
  MemberGroupRecord,
  MemberLoginLogRecord,
  MemberRecord,
  MemberSubordinateRecord,
  MemberVisitRecord,
  PageQuery,
  PageResult,
  RiskPenaltyRecord,
  SameDeviceGroupRecord,
  SameIpGroupRecord,
  SaveMemberGroupParams,
  UpdateMemberTestFlagParams,
  WakeupBatchParams,
  WakeupBatchResult,
  WakeupRadarRecord
} from '@/types/api'

export interface MemberQuery extends PageQuery {
  userId?: string | number
  account?: string
  status?: number | ''
  isTest?: number | ''
  groupId?: string | number | ''
}

/**
 * 分页查询会员列表
 */
export function fetchMemberPage(params: MemberQuery): Promise<PageResult<MemberRecord>> {
  return http.get<PageResult<MemberRecord>>('/admin/member/page', { params })
}

/**
 * 管理员人工加减款（非幂等资金接口，禁止重放）
 */
export function submitManualAdjust(data: ManualAdjustParams): Promise<void> {
  return http.post<void, ManualAdjustParams>('/admin/finance/manual-adjust', data, {
    noMutationReplay: true
  })
}

/**
 * 切换会员测试账号标记（1测试号 / 0正式号）
 */
export function updateMemberTestFlag(id: string | number, isTest: number): Promise<void> {
  return http.post<void, UpdateMemberTestFlagParams>(
    `/admin/member/users/${id}/test-flag`,
    { isTest },
    { noMutationReplay: true }
  )
}

/**
 * 重置会员 Google 2FA（TOTP）绑定
 */
export function resetMemberTotp(id: string | number): Promise<void> {
  return http.post<void, Record<string, never>>(
    `/admin/member/users/${id}/reset-totp`,
    {},
    { noMutationReplay: true }
  )
}

export interface MemberLoginLogQuery {
  username?: string
  ip?: string
  page?: number
  size?: number
}

/**
 * 分页查询会员登录日志
 */
export function fetchMemberLoginLogs(
  params: MemberLoginLogQuery
): Promise<PageResult<MemberLoginLogRecord> | MemberLoginLogRecord[]> {
  return http.get<PageResult<MemberLoginLogRecord> | MemberLoginLogRecord[]>(
    '/admin/member/risk/login-logs',
    { params }
  )
}

/**
 * 查询同 IP 多账号关联排查列表
 */
export function fetchSameIpGroups(): Promise<SameIpGroupRecord[] | PageResult<SameIpGroupRecord>> {
  return http.get<SameIpGroupRecord[] | PageResult<SameIpGroupRecord>>(
    '/admin/member/risk/same-ip'
  )
}

/**
 * 查询同设备指纹关联排查列表
 */
export function fetchSameDeviceRisk(): Promise<
  SameDeviceGroupRecord[] | PageResult<SameDeviceGroupRecord>
> {
  return http.get<SameDeviceGroupRecord[] | PageResult<SameDeviceGroupRecord>>(
    '/admin/member/risk/same-device'
  )
}

export interface MemberBlacklistQuery {
  username?: string
  blockType?: string
  page?: number
  size?: number
}

/**
 * 查询会员黑白名单列表
 */
export function fetchMemberBlacklist(
  params?: MemberBlacklistQuery
): Promise<PageResult<MemberBlacklistRecord> | MemberBlacklistRecord[]> {
  return http.get<PageResult<MemberBlacklistRecord> | MemberBlacklistRecord[]>(
    '/admin/member/risk/blacklist',
    { params }
  )
}

/**
 * 新增会员黑名单（活动 / 投注）
 */
export function createMemberBlacklist(
  data: CreateMemberBlacklistParams
): Promise<MemberBlacklistRecord | void> {
  return http.post<MemberBlacklistRecord | void, CreateMemberBlacklistParams>(
    '/admin/member/risk/blacklist',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 移除会员黑名单
 */
export function deleteMemberBlacklist(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/member/risk/blacklist/${id}`, {
    noMutationReplay: true
  })
}

/**
 * 查询会员已绑定提现账户列表
 */
export function fetchMemberBankCards(
  userId: string | number
): Promise<MemberBankCardRecord[] | PageResult<MemberBankCardRecord>> {
  return http.get<MemberBankCardRecord[] | PageResult<MemberBankCardRecord>>(
    `/admin/member/users/${userId}/bank-cards`
  )
}

/**
 * 解绑会员提现账户
 */
export function unbindMemberBankCard(
  userId: string | number,
  cardId: string | number
): Promise<void> {
  return http.delete<void>(`/admin/member/users/${userId}/bank-cards/${cardId}`, {
    noMutationReplay: true
  })
}

/**
 * 查询会员下级成员列表
 */
export function fetchMemberSubordinates(
  userId: string | number
): Promise<MemberSubordinateRecord[] | PageResult<MemberSubordinateRecord>> {
  return http.get<MemberSubordinateRecord[] | PageResult<MemberSubordinateRecord>>(
    `/admin/member/users/${userId}/subordinates`
  )
}

/**
 * 查询反刷监控列表
 */
export function fetchBrushMonitoring(): Promise<
  BrushMonitorRecord[] | PageResult<BrushMonitorRecord>
> {
  return http.get<BrushMonitorRecord[] | PageResult<BrushMonitorRecord>>(
    '/admin/member/monitoring/brush'
  )
}

export interface LargePayoutMonitoringQuery {
  minAmount?: number
}

/**
 * 查询大额派奖监控列表
 */
export function fetchLargePayoutMonitoring(
  params?: LargePayoutMonitoringQuery
): Promise<LargePayoutMonitorRecord[] | PageResult<LargePayoutMonitorRecord>> {
  return http.get<LargePayoutMonitorRecord[] | PageResult<LargePayoutMonitorRecord>>(
    '/admin/member/monitoring/payouts',
    { params }
  )
}

export interface RiskPenaltyQuery {
  page?: number
  size?: number
}

/**
 * 分页查询风险处罚记录
 */
export function fetchMonitoringPenalties(
  params?: RiskPenaltyQuery
): Promise<PageResult<RiskPenaltyRecord> | RiskPenaltyRecord[]> {
  return http.get<PageResult<RiskPenaltyRecord> | RiskPenaltyRecord[]>(
    '/admin/member/monitoring/penalties',
    { params }
  )
}

/**
 * 新增风险处罚
 */
export function createMonitoringPenalty(
  data: CreateRiskPenaltyParams
): Promise<RiskPenaltyRecord | void> {
  return http.post<RiskPenaltyRecord | void, CreateRiskPenaltyParams>(
    '/admin/member/monitoring/penalties',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 查询会员分组列表
 */
export function fetchMemberGroups(): Promise<MemberGroupRecord[] | PageResult<MemberGroupRecord>> {
  return http.get<MemberGroupRecord[] | PageResult<MemberGroupRecord>>('/admin/member/groups')
}

/**
 * 新增或更新会员分组
 */
export function saveMemberGroup(data: SaveMemberGroupParams): Promise<MemberGroupRecord | void> {
  return http.post<MemberGroupRecord | void, SaveMemberGroupParams>('/admin/member/groups', data, {
    noMutationReplay: true
  })
}

/**
 * 删除会员分组
 */
export function deleteMemberGroup(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/member/groups/${id}`, {
    noMutationReplay: true
  })
}

export interface MemberVisitQuery {
  username?: string
  page?: number
  size?: number
}

/**
 * 分页查询用户回访记录
 */
export function fetchMemberVisits(
  params?: MemberVisitQuery
): Promise<PageResult<MemberVisitRecord> | MemberVisitRecord[]> {
  return http.get<PageResult<MemberVisitRecord> | MemberVisitRecord[]>('/admin/member/visits', {
    params
  })
}

/**
 * 新增用户回访记录
 */
export function createMemberVisit(data: CreateMemberVisitParams): Promise<MemberVisitRecord | void> {
  return http.post<MemberVisitRecord | void, CreateMemberVisitParams>('/admin/member/visits', data, {
    noMutationReplay: true
  })
}

/**
 * 调整会员所属分组
 */
export function updateMemberGroup(
  userId: string | number,
  groupId: string | number | null
): Promise<void> {
  return http.put<void, { groupId: string | number | null }>(
    `/admin/member/users/${userId}/group`,
    { groupId },
    { noMutationReplay: true }
  )
}

/**
 * 启用或禁用会员账号（1启用 / 0禁用）
 */
export function updateMemberStatus(id: string | number, status: number): Promise<void> {
  return http.put<void, { status: number }>(
    `/admin/member/users/${id}/status`,
    { status },
    { noMutationReplay: true }
  )
}

/**
 * 重置会员登录密码
 */
export function resetMemberPassword(id: string | number, newPassword: string): Promise<void> {
  return http.post<void, { newPassword: string }>(
    `/admin/member/users/${id}/reset-password`,
    { newPassword },
    { noMutationReplay: true }
  )
}

export interface WakeupRadarQuery {
  inactiveDays?: number
  onlyNeverRecharged?: boolean
  minHistoryRecharge?: number
  pageNo?: number
  pageSize?: number
}

/**
 * 查询沉默/流失会员唤醒雷达列表
 */
export function fetchWakeupRadar(
  params?: WakeupRadarQuery
): Promise<PageResult<WakeupRadarRecord> | WakeupRadarRecord[]> {
  return http.get<PageResult<WakeupRadarRecord> | WakeupRadarRecord[]>(
    '/admin/member/wakeup-radar',
    { params }
  )
}

/**
 * 一键批量唤醒沉默会员（发送站内信 / 发放唤醒彩金）
 */
export function submitWakeupBatch(
  data: WakeupBatchParams
): Promise<WakeupBatchResult | void> {
  return http.post<WakeupBatchResult | void, WakeupBatchParams>(
    '/admin/member/wakeup-batch',
    data,
    { noMutationReplay: true }
  )
}

export interface BatchMemberActionParams {
  ids: Array<string | number>
  action: 'FREEZE' | 'UNFREEZE' | 'BLACKLIST'
  remark?: string
}

/**
 * 会员批量操作（冻结 / 解冻 / 拉黑）
 */
export function batchMemberAction(
  data: BatchMemberActionParams
): Promise<BatchActionResultVO> {
  return http.post<BatchActionResultVO, BatchMemberActionParams>(
    '/admin/member/batch-action',
    data,
    { noMutationReplay: true }
  )
}

export type SameDeviceBatchActionType =
  | 'BLACKLIST_ACTIVITY'
  | 'BLACKLIST_BETTING'
  | 'BLACKLIST_BOTH'
  | 'FREEZE_WITHDRAW_WATCH'

export interface BatchSameDeviceActionParams {
  userIds: number[]
  action: SameDeviceBatchActionType
  reason?: string
}

/**
 * 同设备指纹关联账号批量处置
 */
export function batchSameDeviceAction(
  data: BatchSameDeviceActionParams
): Promise<BatchActionResultVO> {
  return http.post<BatchActionResultVO, BatchSameDeviceActionParams>(
    '/admin/member/risk/same-device/batch-action',
    data,
    { noMutationReplay: true }
  )
}

/**
 * ==================== Spec 53：KYC 实名审核 ====================
 */

export interface KycSubmissionQuery extends PageQuery {
  status?: string
  userId?: string | number
  account?: string
  keyword?: string
}

/**
 * 分页查询 KYC 实名提交记录（仅返脱敏证件号）
 */
export function fetchKycSubmissions(
  params: KycSubmissionQuery
): Promise<PageResult<KycSubmissionRecord>> {
  return http.get<PageResult<KycSubmissionRecord>>('/admin/member/kyc/page', { params })
}

/**
 * 审核 KYC 实名提交（通过 / 驳回，CAS 防并发双审，禁止重放）
 */
export function auditKycSubmission(
  id: string | number,
  data: AuditKycParams
): Promise<void> {
  return http.post<void, AuditKycParams>(`/admin/member/kyc/${id}/audit`, data, {
    noMutationReplay: true
  })
}
