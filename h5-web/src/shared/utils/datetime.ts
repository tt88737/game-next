import { ref } from 'vue';

const DEFAULT_TIMEZONE = 'Asia/Shanghai';
const siteTimezoneRef = ref<string>(DEFAULT_TIMEZONE);

function isValidTimezone(tz: string): boolean {
  try {
    new Intl.DateTimeFormat('en-US', { timeZone: tz });
    return true;
  } catch {
    return false;
  }
}

export function setSiteTimezone(tz?: string | null): void {
  if (typeof tz !== 'string') return;
  const trimmed = tz.trim();
  if (!trimmed) return;
  if (isValidTimezone(trimmed)) {
    siteTimezoneRef.value = trimmed;
  }
}

export function getSiteTimezone(): string {
  return siteTimezoneRef.value || DEFAULT_TIMEZONE;
}

/**
 * 将后端时间字符串解析为 Date 对象。
 * 后端返回无时区后缀（如 "2026-12-31 12:00:00" 或 "2026-12-31T12:00:00"）的 UTC 时间时，
 * 自动补 'Z' 按 UTC 解析后再交由 Intl.DateTimeFormat 转站点时区。
 */
export function parseUtcDate(value?: string | number | Date | null): Date | null {
  if (value === null || value === undefined || value === '') return null;
  if (value instanceof Date) {
    return Number.isNaN(value.getTime()) ? null : value;
  }
  if (typeof value === 'number') {
    const d = new Date(value);
    return Number.isNaN(d.getTime()) ? null : d;
  }
  const trimmed = String(value).trim();
  if (!trimmed) return null;

  let normalized = trimmed;
  if (/^\d{4}-\d{2}-\d{2}$/.test(normalized)) {
    normalized = `${normalized}T00:00:00Z`;
  } else {
    normalized = normalized.includes('T') ? normalized : normalized.replace(' ', 'T');
    const hasTzSuffix = /(Z|[+-]\d{2}:?\d{2})$/i.test(normalized);
    if (!hasTzSuffix) {
      normalized = `${normalized}Z`;
    }
  }

  const parsed = new Date(normalized);
  return Number.isNaN(parsed.getTime()) ? null : parsed;
}

/**
 * 返回指定时刻在站点时区的 UTC 偏移徽标（如 "UTC+8"、"UTC-3"、"UTC+5:30"）
 */
export function getTimezoneBadge(tz?: string): string {
  const zone = tz && isValidTimezone(tz) ? tz : getSiteTimezone();
  try {
    const parts = new Intl.DateTimeFormat('en-US', {
      timeZone: zone,
      timeZoneName: 'shortOffset',
    }).formatToParts(new Date());
    const offsetPart = parts.find((p) => p.type === 'timeZoneName')?.value || '';
    if (offsetPart) {
      return offsetPart.replace('GMT', 'UTC');
    }
  } catch {
    // 忽略异常回退
  }
  return zone;
}

function extractParts(date: Date, zone: string): Record<string, string> {
  const formatter = new Intl.DateTimeFormat('en-GB', {
    timeZone: zone,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    second: '2-digit',
    hour12: false,
  });
  const map: Record<string, string> = {};
  for (const part of formatter.formatToParts(date)) {
    if (part.type !== 'literal') {
      map[part.type] = part.value;
    }
  }
  if (map.hour === '24') {
    map.hour = '00';
  }
  return map;
}

/**
 * 按站点时区格式化日期时间：YYYY-MM-DD HH:mm:ss
 */
export function formatDateTimeInSiteTz(
  value?: string | number | Date | null,
  tz?: string,
): string {
  if (value === null || value === undefined || value === '') return '--';
  const date = parseUtcDate(value);
  if (!date) return String(value);
  const zone = tz && isValidTimezone(tz) ? tz : getSiteTimezone();
  const p = extractParts(date, zone);
  return `${p.year}-${p.month}-${p.day} ${p.hour}:${p.minute}:${p.second}`;
}

/**
 * 按站点时区格式化日期：YYYY-MM-DD
 */
export function formatDateInSiteTz(
  value?: string | number | Date | null,
  tz?: string,
): string {
  if (value === null || value === undefined || value === '') return '--';
  const date = parseUtcDate(value);
  if (!date) return String(value);
  const zone = tz && isValidTimezone(tz) ? tz : getSiteTimezone();
  const p = extractParts(date, zone);
  return `${p.year}-${p.month}-${p.day}`;
}
