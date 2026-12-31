import Decimal from 'decimal.js'
import type { PageResult } from '@/types/api'
import { formatDateTimeInSiteTz } from '@/utils/datetime'

/**
 * 使用 decimal.js 精确格式化金额，避免浮点精度偏差
 */
export function formatAmount(value: string | number | null | undefined, decimals = 2): string {
  if (value === null || value === undefined || value === '') {
    return '0.00'
  }
  try {
    return new Decimal(value).toFixed(decimals)
  } catch {
    return String(value)
  }
}

/**
 * 校验输入金额是否为合法正数（支持最多 4 位小数）
 */
export function isValidPositiveAmount(value: string): boolean {
  if (!value || !/^\d+(\.\d{1,4})?$/.test(value.trim())) {
    return false
  }
  try {
    return new Decimal(value.trim()).gt(0)
  } catch {
    return false
  }
}

/**
 * 格式化时间展示（统一按站点时区转换）
 */
export function formatDateTime(value: string | null | undefined): string {
  return formatDateTimeInSiteTz(value)
}

/**
 * 解析提现单收款账户快照 JSON
 */
export interface BankSnapshot {
  accountType?: string
  network?: string
  bankName?: string
  accountName?: string
  cardNo?: string
  ifscCode?: string
  pixKeyType?: string
  taxId?: string
  walletAccount?: string
}

export function parseBankSnapshot(raw?: string): BankSnapshot | null {
  if (!raw) return null
  try {
    return JSON.parse(raw) as BankSnapshot
  } catch {
    return null
  }
}

/**
 * 兼容解析分页列表字段（list / records）
 */
export function extractPageList<T>(page?: PageResult<T> | null): T[] {
  if (!page) return []
  return page.list ?? page.records ?? []
}
