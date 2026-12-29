import { http } from '@/utils/http'
import type {
  AgentApplicationRecord,
  AgentDirectPanoramaResponse,
  AuditAgentApplicationParams,
  MemberRebateConfigRecord,
  PageQuery,
  PageResult,
  PartnerTierRecord,
  ProfitRebateRecord,
  ProfitRebateSettleParams,
  RebateRecord,
  SavePartnerTierParams,
  UpdateMemberRebateConfigParams,
  UpdateVipConfigParams,
  VipConfigRecord,
  VipLogRecord,
  WashRecord
} from '@/types/api'

export interface RebateRecordQuery extends PageQuery {
  beneficiaryAccount?: string
  fromAccount?: string
  orderNo?: string
  distance?: number | ''
}

export interface VipLogQuery extends PageQuery {
  memberAccount?: string
  sourceType?: string
}

export interface WashRecordQuery extends PageQuery {
  memberAccount?: string
  orderNo?: string
}

/**
 * 格式化百分比比例（兼容小数如 0.006 -> 0.60%）
 */
export function formatRatePercent(rate: string | number | null | undefined): string {
  if (rate === null || rate === undefined || rate === '') return '-'
  const num = Number(rate)
  if (Number.isNaN(num)) return String(rate)
  // 若 <= 1 视为小数比例（如 0.006 表示 0.60%），否则视为已乘 100 的百分比值
  const pct = num <= 1 ? num * 100 : num
  return `${pct.toFixed(2)}%`
}

/**
 * 分页查询代理返佣记录
 */
export function fetchRebateRecords(
  params: RebateRecordQuery
): Promise<PageResult<RebateRecord>> {
  return http.get<PageResult<RebateRecord>>('/admin/growth/rebate/records', { params })
}

/**
 * 查询 VIP0~10 等级配置列表（兼容数组与分页响应）
 */
export function fetchVipConfigs(): Promise<VipConfigRecord[] | PageResult<VipConfigRecord>> {
  return http.get<VipConfigRecord[] | PageResult<VipConfigRecord>>('/admin/growth/vip/configs')
}

/**
 * 分页查询会员 VIP 升级日志
 */
export function fetchVipLogs(params: VipLogQuery): Promise<PageResult<VipLogRecord>> {
  return http.get<PageResult<VipLogRecord>>('/admin/growth/vip/logs', { params })
}

/**
 * 分页查询会员洗码领取记录
 */
export function fetchWashRecords(params: WashRecordQuery): Promise<PageResult<WashRecord>> {
  return http.get<PageResult<WashRecord>>('/admin/growth/wash/records', { params })
}

/**
 * 查询 1~6 级代理返佣比例配置列表
 */
export function fetchRebateConfigs(): Promise<
  MemberRebateConfigRecord[] | PageResult<MemberRebateConfigRecord>
> {
  return http.get<MemberRebateConfigRecord[] | PageResult<MemberRebateConfigRecord>>(
    '/admin/growth/rebate-configs'
  )
}

/**
 * 更新代理返佣比例配置
 */
export function updateRebateConfig(
  id: string | number,
  data: UpdateMemberRebateConfigParams
): Promise<MemberRebateConfigRecord | void> {
  return http.put<MemberRebateConfigRecord | void, UpdateMemberRebateConfigParams>(
    `/admin/growth/rebate-configs/${id}`,
    data,
    { noMutationReplay: true }
  )
}

/**
 * 更新指定 VIP 等级配置（升级经验、升级礼金、周俸、月俸）
 */
export function updateVipConfig(
  level: number,
  data: UpdateVipConfigParams
): Promise<VipConfigRecord | void> {
  return http.put<VipConfigRecord | void, UpdateVipConfigParams>(
    `/admin/growth/vip/${level}`,
    data,
    { noMutationReplay: true }
  )
}

/**
 * ==================== Spec 45：代理与合伙人中心 ====================
 */

export interface AgentApplicationQuery extends PageQuery {
  account?: string
  status?: string
}

export interface ProfitRebateQuery extends PageQuery {
  periodKey?: string
  agentAccount?: string
  agentUserId?: string | number
  status?: string
}

/**
 * 查询高级代理申请列表
 */
export function fetchAgentApplications(
  params?: AgentApplicationQuery
): Promise<PageResult<AgentApplicationRecord> | AgentApplicationRecord[]> {
  return http.get<PageResult<AgentApplicationRecord> | AgentApplicationRecord[]>(
    '/admin/growth/agent-applications',
    { params }
  )
}

/**
 * 审核高级代理申请（通过 / 驳回）
 */
export function auditAgentApplication(
  id: string | number,
  data: AuditAgentApplicationParams
): Promise<void> {
  return http.post<void, AuditAgentApplicationParams>(
    `/admin/growth/agent-applications/${id}/audit`,
    data,
    { noMutationReplay: true }
  )
}

/**
 * 查询团队合伙人阶梯配置列表
 */
export function fetchPartnerTiers(): Promise<
  PartnerTierRecord[] | PageResult<PartnerTierRecord>
> {
  return http.get<PartnerTierRecord[] | PageResult<PartnerTierRecord>>(
    '/admin/growth/partner-tiers'
  )
}

/**
 * 新增或更新团队合伙人阶梯
 */
export function savePartnerTier(
  data: SavePartnerTierParams
): Promise<PartnerTierRecord | void> {
  return http.post<PartnerTierRecord | void, SavePartnerTierParams>(
    '/admin/growth/partner-tiers',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 删除团队合伙人阶梯
 */
export function deletePartnerTier(id: string | number): Promise<void> {
  return http.delete<void>(`/admin/growth/partner-tiers/${id}`, {
    noMutationReplay: true
  })
}

/**
 * 查询净负盈利返佣结算台账
 */
export function fetchProfitRebateRecords(
  params?: ProfitRebateQuery
): Promise<PageResult<ProfitRebateRecord> | ProfitRebateRecord[]> {
  return http.get<PageResult<ProfitRebateRecord> | ProfitRebateRecord[]>(
    '/admin/growth/profit-rebates',
    { params }
  )
}

/**
 * 试算净负盈利返佣（不落库、不发佣）
 */
export function previewProfitRebate(
  data: ProfitRebateSettleParams
): Promise<ProfitRebateRecord[]> {
  return http.post<ProfitRebateRecord[], ProfitRebateSettleParams & { dryRun: boolean }>(
    '/admin/growth/profit-rebates/settle',
    { ...data, dryRun: true },
    { noMutationReplay: true }
  )
}

/**
 * 正式结算净负盈利返佣（落库并派发）
 */
export function settleProfitRebate(
  data: ProfitRebateSettleParams
): Promise<ProfitRebateRecord[] | { settledCount?: number; totalRebate?: string | number }> {
  return http.post<
    ProfitRebateRecord[] | { settledCount?: number; totalRebate?: string | number },
    ProfitRebateSettleParams & { dryRun: boolean }
  >('/admin/growth/profit-rebates/settle', { ...data, dryRun: false }, { noMutationReplay: true })
}

/**
 * 代理直属穿透查询（团队全景与直属下级明细）
 */
export function fetchAgentDirectPanorama(params: {
  account: string
}): Promise<AgentDirectPanoramaResponse> {
  return http.get<AgentDirectPanoramaResponse>('/admin/growth/direct-query', {
    params
  })
}
