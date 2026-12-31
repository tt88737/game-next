import { ref } from 'vue'

const DEFAULT_TIMEZONE = 'Asia/Shanghai'

const TIMEZONE_BADGE_MAP: Record<string, string> = {
  'Asia/Shanghai': 'UTC+8',
  'Asia/Manila': 'UTC+8',
  'Asia/Singapore': 'UTC+8',
  'Asia/Kolkata': 'IST (UTC+5:30)',
  'Asia/Ho_Chi_Minh': 'UTC+7',
  'Asia/Bangkok': 'UTC+7',
  'America/Sao_Paulo': 'BRT (UTC-3)',
  UTC: 'UTC'
}

const siteTimezoneRef = ref<string>(DEFAULT_TIMEZONE)

/**
 * 校验 IANA 时区标识符是否被当前运行环境支持
 */
function normalizeTimezone(tz?: string | null): string {
  const candidate = (tz || '').trim()
  if (!candidate) return DEFAULT_TIMEZONE
  try {
    new Intl.DateTimeFormat('en-US', { timeZone: candidate })
    return candidate
  } catch {
    return DEFAULT_TIMEZONE
  }
}

/**
 * 设置当前站点展示时区（非法时区自动回退 Asia/Shanghai）
 */
export function setSiteTimezone(tz?: string | null): void {
  siteTimezoneRef.value = normalizeTimezone(tz)
}

/**
 * 获取当前站点展示时区
 */
export function getSiteTimezone(): string {
  return siteTimezoneRef.value
}

/**
 * 获取用于表头与配置展示的简短时区徽标（如 UTC+8、BRT (UTC-3)）
 */
export function getTimezoneBadge(tz?: string | null): string {
  const resolved = tz ? normalizeTimezone(tz) : siteTimezoneRef.value
  const mapped = TIMEZONE_BADGE_MAP[resolved]
  if (mapped) return mapped
  try {
    const parts = new Intl.DateTimeFormat('en-US', {
      timeZone: resolved,
      timeZoneName: 'shortOffset'
    }).formatToParts(new Date())
    const offset = parts.find((p) => p.type === 'timeZoneName')?.value
    if (offset) return offset.replace('GMT', 'UTC')
  } catch {
    // 忽略异常，回退原始 IANA 名称
  }
  return resolved
}

/**
 * 解析后端返回的时间值；无时区后缀的字符串统一按 UTC 解析（先补 'Z'）
 */
function parseUtcDate(value: string | number | Date | null | undefined): Date | null {
  if (value === null || value === undefined || value === '') return null
  if (value instanceof Date) {
    return Number.isNaN(value.getTime()) ? null : value
  }
  if (typeof value === 'number') {
    const d = new Date(value)
    return Number.isNaN(d.getTime()) ? null : d
  }

  const trimmed = String(value).trim()
  if (!trimmed) return null

  // 纯数字时间戳字符串
  if (/^\d{10,13}$/.test(trimmed)) {
    const num = Number(trimmed)
    const d = new Date(trimmed.length === 10 ? num * 1000 : num)
    return Number.isNaN(d.getTime()) ? null : d
  }

  // 仅日期 YYYY-MM-DD 按 UTC 零点解析
  if (/^\d{4}-\d{2}-\d{2}$/.test(trimmed)) {
    const d = new Date(`${trimmed}T00:00:00Z`)
    return Number.isNaN(d.getTime()) ? null : d
  }

  let iso = trimmed.includes('T') ? trimmed : trimmed.replace(' ', 'T')
  const hasZone = /[zZ]$|[+-]\d{2}:?\d{2}$/.test(iso)
  if (!hasZone) {
    iso = `${iso}Z`
  }

  const date = new Date(iso)
  return Number.isNaN(date.getTime()) ? null : date
}

function formatParts(
  value: string | number | Date | null | undefined,
  tz?: string | null
): Record<string, string> | null {
  const date = parseUtcDate(value)
  if (!date) return null
  const resolvedTz = tz ? normalizeTimezone(tz) : siteTimezoneRef.value
  const formatter = new Intl.DateTimeFormat('en-US', {
    timeZone: resolvedTz,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hourCycle: 'h23'
  })
  const result: Record<string, string> = {}
  for (const part of formatter.formatToParts(date)) {
    if (part.type !== 'literal') {
      result[part.type] = part.value
    }
  }
  if (result.hour === '24') {
    result.hour = '00'
  }
  return result
}

/**
 * 将后端 UTC 时间格式化为站点时区 YYYY-MM-DD HH:mm:ss
 */
export function formatDateTimeInSiteTz(
  value: string | number | Date | null | undefined,
  tz?: string | null
): string {
  if (value === null || value === undefined || value === '') return '-'
  const parts = formatParts(value, tz)
  if (!parts) {
    return typeof value === 'string' ? value.replace('T', ' ').slice(0, 19) : '-'
  }
  return `${parts.year}-${parts.month}-${parts.day} ${parts.hour}:${parts.minute}:${parts.second}`
}

/**
 * 将后端 UTC 时间格式化为站点时区 YYYY-MM-DD
 */
export function formatDateInSiteTz(
  value: string | number | Date | null | undefined,
  tz?: string | null
): string {
  if (value === null || value === undefined || value === '') return '-'
  const parts = formatParts(value, tz)
  if (!parts) {
    return typeof value === 'string' ? value.slice(0, 10) : '-'
  }
  return `${parts.year}-${parts.month}-${parts.day}`
}
