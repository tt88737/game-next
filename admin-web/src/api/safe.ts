import { http } from '@/utils/http'
import type { PageQuery, PageResult, SafeRecord, SafeSettleResult } from '@/types/api'

export interface SafeRecordQuery extends PageQuery {
  userId?: string
  memberAccount?: string
  bizNo?: string
  recordType?: string
}

/**
 * 分页查询保险箱流水记录
 */
export function fetchSafeRecords(params: SafeRecordQuery): Promise<PageResult<SafeRecord>> {
  return http.get<PageResult<SafeRecord>>('/admin/safe/records', { params })
}

/**
 * 手动触发今日保险箱结息
 */
export function settleSafeInterest(): Promise<SafeSettleResult | void> {
  return http.post<SafeSettleResult | void>('/admin/safe/settle-interest', {}, {
    noMutationReplay: true
  })
}
