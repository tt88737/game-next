import { http } from '@/utils/http'
import type {
  AdjustMemberTurnoverParams,
  AuditActionParams,
  AutoWithdrawConfig,
  BatchActionResultVO,
  BatchGrantDiscountParams,
  DiscountGiftRecord,
  FinanceGatewayNotifyLogRecord,
  FinancePayChannelRecord,
  PageQuery,
  PageResult,
  PayChannelCircuitConfig,
  PaymentProfileRecord,
  RechargeOrder,
  SaveFinancePayChannelParams,
  WalletLedgerRecord,
  WithdrawOrder
} from '@/types/api'

export interface RechargeQuery extends PageQuery {
  orderNo?: string
  userId?: string
  account?: string
  status?: number | ''
}

export interface WithdrawQuery extends PageQuery {
  orderNo?: string
  userId?: string
  account?: string
  status?: number | ''
}

export interface LedgerQuery extends PageQuery {
  userId?: string
  bizType?: string
  bizOrderNo?: string
}

/**
 * 分页查询充值审核列表
 */
export function fetchRechargePage(params: RechargeQuery): Promise<PageResult<RechargeOrder>> {
  return http.get<PageResult<RechargeOrder>>('/admin/finance/recharge/page', { params })
}

/**
 * 审核通过充值订单
 */
export function approveRechargeOrder(id: string | number, data?: AuditActionParams): Promise<void> {
  return http.post<void, AuditActionParams>(`/admin/finance/recharge/${id}/approve`, data ?? {}, {
    noMutationReplay: true
  })
}

/**
 * 驳回充值订单
 */
export function rejectRechargeOrder(id: string | number, data: AuditActionParams): Promise<void> {
  return http.post<void, AuditActionParams>(`/admin/finance/recharge/${id}/reject`, data, {
    noMutationReplay: true
  })
}

/**
 * 分页查询提现审核列表
 */
export function fetchWithdrawPage(params: WithdrawQuery): Promise<PageResult<WithdrawOrder>> {
  return http.get<PageResult<WithdrawOrder>>('/admin/finance/withdraw/page', { params })
}

/**
 * 审核通过提现订单
 */
export function approveWithdrawOrder(id: string | number, data?: AuditActionParams): Promise<void> {
  return http.post<void, AuditActionParams>(`/admin/finance/withdraw/${id}/approve`, data ?? {}, {
    noMutationReplay: true
  })
}

/**
 * 驳回提现订单
 */
export function rejectWithdrawOrder(id: string | number, data: AuditActionParams): Promise<void> {
  return http.post<void, AuditActionParams>(`/admin/finance/withdraw/${id}/reject`, data, {
    noMutationReplay: true
  })
}

/**
 * 锁定提现订单（防止多人并发审核）
 */
export function lockWithdrawOrder(id: string | number): Promise<void> {
  return http.post<void, Record<string, never>>(
    `/admin/finance/withdraws/${id}/lock`,
    {},
    { noMutationReplay: true }
  )
}

/**
 * 解锁提现订单
 */
export function unlockWithdrawOrder(id: string | number): Promise<void> {
  return http.post<void, Record<string, never>>(
    `/admin/finance/withdraws/${id}/unlock`,
    {},
    { noMutationReplay: true }
  )
}

/**
 * 查询自动出款规则配置
 */
export function fetchAutoWithdrawConfig(): Promise<AutoWithdrawConfig> {
  return http.get<AutoWithdrawConfig>('/admin/finance/withdraws/auto-config')
}

/**
 * 更新自动出款规则配置
 */
export function updateAutoWithdrawConfig(data: AutoWithdrawConfig): Promise<void> {
  return http.put<void, AutoWithdrawConfig>('/admin/finance/withdraws/auto-config', data, {
    noMutationReplay: true
  })
}

/**
 * 分页查询钱包账变流水
 */
export function fetchLedgerPage(params: LedgerQuery): Promise<PageResult<WalletLedgerRecord>> {
  return http.get<PageResult<WalletLedgerRecord>>('/admin/finance/ledger/page', { params })
}

export interface FinanceChannelQuery {
  keyword?: string
  channelType?: string
  status?: number | ''
}

/**
 * 查询支付通道列表
 */
export function fetchFinanceChannels(
  params?: FinanceChannelQuery
): Promise<FinancePayChannelRecord[] | PageResult<FinancePayChannelRecord>> {
  return http.get<FinancePayChannelRecord[] | PageResult<FinancePayChannelRecord>>(
    '/admin/finance/channels',
    { params }
  )
}

/**
 * 查询 28 家预置三方支付商协议模板列表（Spec 40）
 */
export function fetchPaymentProfiles(): Promise<
  PaymentProfileRecord[] | PageResult<PaymentProfileRecord>
> {
  return http.get<PaymentProfileRecord[] | PageResult<PaymentProfileRecord>>(
    '/admin/finance/payment-profiles'
  )
}

/**
 * 新增支付通道
 */
export function createFinanceChannel(
  data: SaveFinancePayChannelParams
): Promise<FinancePayChannelRecord | void> {
  return http.post<FinancePayChannelRecord | void, SaveFinancePayChannelParams>(
    '/admin/finance/channels',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 更新支付通道
 */
export function updateFinanceChannel(
  id: string | number,
  data: SaveFinancePayChannelParams
): Promise<FinancePayChannelRecord | void> {
  return http.put<FinancePayChannelRecord | void, SaveFinancePayChannelParams>(
    `/admin/finance/channels/${id}`,
    data,
    { noMutationReplay: true }
  )
}

/**
 * 手动重置支付通道熔断状态
 */
export function resetFinanceChannelCircuit(id: string | number): Promise<void> {
  return http.post<void, Record<string, never>>(
    `/admin/finance/channels/${id}/reset-circuit`,
    {},
    { noMutationReplay: true }
  )
}

/**
 * 调整或清零会员打码量
 */
export function adjustMemberTurnover(data: AdjustMemberTurnoverParams): Promise<void> {
  return http.post<void, AdjustMemberTurnoverParams>('/admin/finance/turnover/adjust', data, {
    noMutationReplay: true
  })
}

export interface FinanceNotifyLogQuery extends PageQuery {
  bizType?: string
  channelCode?: string
  orderNo?: string
  thirdPartyOrderNo?: string
  verifyStatus?: number | ''
}

/**
 * 分页查询支付三方回调日志
 */
export function fetchFinanceNotifyLogs(
  params: FinanceNotifyLogQuery
): Promise<PageResult<FinanceGatewayNotifyLogRecord> | FinanceGatewayNotifyLogRecord[]> {
  return http.get<PageResult<FinanceGatewayNotifyLogRecord> | FinanceGatewayNotifyLogRecord[]>(
    '/admin/finance/notify-logs',
    { params }
  )
}

export interface DiscountRecordQuery extends PageQuery {
  batchNo?: string
  account?: string
  discountType?: string
}

/**
 * 分页查询批量优惠发放与赠送台账
 */
export function fetchDiscountRecords(
  params: DiscountRecordQuery
): Promise<PageResult<DiscountGiftRecord> | DiscountGiftRecord[]> {
  return http.get<PageResult<DiscountGiftRecord> | DiscountGiftRecord[]>(
    '/admin/finance/discounts',
    { params }
  )
}

/**
 * 批量发放优惠彩金
 */
export function batchGrantDiscounts(data: BatchGrantDiscountParams): Promise<void> {
  return http.post<void, BatchGrantDiscountParams>('/admin/finance/discounts/batch-grant', data, {
    noMutationReplay: true
  })
}

export interface BatchRechargeActionParams {
  ids: Array<string | number>
  action: 'APPROVE' | 'REJECT'
  remark?: string
}

/**
 * 充值订单批量审核（确认入账 / 驳回）
 */
export function batchRechargeAction(
  data: BatchRechargeActionParams
): Promise<BatchActionResultVO> {
  return http.post<BatchActionResultVO, BatchRechargeActionParams>(
    '/admin/finance/recharge/batch-action',
    data,
    { noMutationReplay: true }
  )
}

export interface BatchWithdrawActionParams {
  ids: Array<string | number>
  /** 安全红线：严禁批量通过/批量打款 */
  action: 'WATCH' | 'UNWATCH' | 'REJECT'
  remark?: string
}

/**
 * 提现订单批量操作（仅支持标记观察 / 取消观察 / 驳回，严禁批量通过或打款）
 */
export function batchWithdrawAction(
  data: BatchWithdrawActionParams
): Promise<BatchActionResultVO> {
  return http.post<BatchActionResultVO, BatchWithdrawActionParams>(
    '/admin/finance/withdraw/batch-action',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 获取支付通道 1h 自动熔断与 TG 告警配置
 */
export function fetchPayChannelCircuitConfig(): Promise<PayChannelCircuitConfig> {
  return http.get<PayChannelCircuitConfig>('/admin/finance/channels/circuit-config')
}

/**
 * 更新支付通道 1h 自动熔断与 TG 告警配置
 */
export function updatePayChannelCircuitConfig(
  data: PayChannelCircuitConfig
): Promise<PayChannelCircuitConfig | void> {
  return http.put<PayChannelCircuitConfig | void, PayChannelCircuitConfig>(
    '/admin/finance/channels/circuit-config',
    data,
    { noMutationReplay: true }
  )
}
