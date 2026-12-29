import { computed, ref } from 'vue';
import { http } from '@/utils/http';
import { applyI18nOverrides, type I18nOverrides } from '@/shared/i18n';

export interface AreaCodeItem {
  id: string | number;
  countryName: string;
  dialCode: string;
  langCode?: string;
}

export interface PublicConfig {
  siteName: string;
  minWithdrawAmount: string;
  withdrawFeeRate: string;
  safeDailyRate: string;
  checkinMinRecharge: string;
  lotteryFeeRate: string;
  serviceUrl: string;
  apkDownloadUrl: string;
  areaCodes: AreaCodeItem[];
  i18nOverrides?: I18nOverrides;
}

interface RawAreaCodeItem {
  id?: string | number | null;
  countryName?: string | null;
  dialCode?: string | null;
  langCode?: string | null;
}

interface RawPublicConfig {
  siteName?: string | null;
  minWithdrawAmount?: string | number | null;
  withdrawFeeRate?: string | number | null;
  safeDailyRate?: string | number | null;
  checkinMinRecharge?: string | number | null;
  lotteryFeeRate?: string | number | null;
  serviceUrl?: string | null;
  apkDownloadUrl?: string | null;
  areaCodes?: RawAreaCodeItem[] | null;
  i18nOverrides?: {
    zhCn?: Record<string, string> | null;
    enUs?: Record<string, string> | null;
  } | null;
}

export const DEFAULT_AREA_CODES: AreaCodeItem[] = [
  { id: 'default-86', countryName: '中国', dialCode: '+86', langCode: 'zh-CN' },
];

export const DEFAULT_PUBLIC_CONFIG: PublicConfig = {
  siteName: '皇冠黑金',
  minWithdrawAmount: '100.00',
  withdrawFeeRate: '0',
  safeDailyRate: '0.001',
  checkinMinRecharge: '100.00',
  lotteryFeeRate: '0.02',
  serviceUrl: '',
  apkDownloadUrl: '',
  areaCodes: [...DEFAULT_AREA_CODES],
};

const CACHE_TTL_MS = 1_000;
const REQUEST_TIMEOUT_MS = 4_000;

const publicConfig = ref<PublicConfig>({ ...DEFAULT_PUBLIC_CONFIG });
const loaded = ref(false);
let lastFetchedAt = 0;
let inFlightPromise: Promise<PublicConfig> | null = null;

function normalizeString(value: string | null | undefined, fallback: string): string {
  if (typeof value !== 'string') return fallback;
  const trimmed = value.trim();
  return trimmed ? trimmed : fallback;
}

function normalizeDecimalText(value: string | number | null | undefined, fallback: string): string {
  if (value === null || value === undefined) return fallback;
  const text = String(value).trim();
  if (!text) return fallback;
  const parsed = Number(text);
  return Number.isFinite(parsed) ? text : fallback;
}

function normalizeAreaCodes(rawList?: RawAreaCodeItem[] | null): AreaCodeItem[] {
  if (!Array.isArray(rawList) || rawList.length === 0) {
    return [...DEFAULT_AREA_CODES];
  }
  const normalized = rawList
    .filter((item): item is RawAreaCodeItem => Boolean(item && typeof item.dialCode === 'string' && item.dialCode.trim()))
    .map((item, index) => ({
      id: item.id ?? index + 1,
      countryName: normalizeString(item.countryName, item.dialCode!.trim()),
      dialCode: item.dialCode!.trim(),
      langCode: typeof item.langCode === 'string' && item.langCode.trim() ? item.langCode.trim() : undefined,
    }));
  return normalized.length > 0 ? normalized : [...DEFAULT_AREA_CODES];
}

function normalizeI18nOverrides(
  raw?: RawPublicConfig['i18nOverrides'],
): I18nOverrides | undefined {
  if (!raw || typeof raw !== 'object') return undefined;
  return {
    zhCn: raw.zhCn && typeof raw.zhCn === 'object' ? raw.zhCn : undefined,
    enUs: raw.enUs && typeof raw.enUs === 'object' ? raw.enUs : undefined,
  };
}

function normalizeConfig(raw?: RawPublicConfig | null): PublicConfig {
  if (!raw) return { ...DEFAULT_PUBLIC_CONFIG, areaCodes: [...DEFAULT_AREA_CODES] };
  return {
    siteName: normalizeString(raw.siteName, DEFAULT_PUBLIC_CONFIG.siteName),
    minWithdrawAmount: normalizeDecimalText(
      raw.minWithdrawAmount,
      DEFAULT_PUBLIC_CONFIG.minWithdrawAmount,
    ),
    withdrawFeeRate: normalizeDecimalText(
      raw.withdrawFeeRate,
      DEFAULT_PUBLIC_CONFIG.withdrawFeeRate,
    ),
    safeDailyRate: normalizeDecimalText(raw.safeDailyRate, DEFAULT_PUBLIC_CONFIG.safeDailyRate),
    checkinMinRecharge: normalizeDecimalText(
      raw.checkinMinRecharge,
      DEFAULT_PUBLIC_CONFIG.checkinMinRecharge,
    ),
    lotteryFeeRate: normalizeDecimalText(raw.lotteryFeeRate, DEFAULT_PUBLIC_CONFIG.lotteryFeeRate),
    serviceUrl: normalizeString(raw.serviceUrl, DEFAULT_PUBLIC_CONFIG.serviceUrl),
    apkDownloadUrl: normalizeString(raw.apkDownloadUrl, DEFAULT_PUBLIC_CONFIG.apkDownloadUrl),
    areaCodes: normalizeAreaCodes(raw.areaCodes),
    i18nOverrides: normalizeI18nOverrides(raw.i18nOverrides),
  };
}

/**
 * 拉取 C 端公开配置（带短时缓存与并发去重，失败时安全降级默认值）
 */
export async function refreshPublicConfig(force = false): Promise<PublicConfig> {
  const now = Date.now();
  if (!force && loaded.value && now - lastFetchedAt < CACHE_TTL_MS) {
    return publicConfig.value;
  }

  if (inFlightPromise) {
    return inFlightPromise;
  }

  inFlightPromise = http
    .get<RawPublicConfig>('/h5/public/config', {
      skipAuth: true,
      timeoutMs: REQUEST_TIMEOUT_MS,
    })
    .then((data) => {
      const normalized = normalizeConfig(data);
      publicConfig.value = normalized;
      if (normalized.i18nOverrides) {
        applyI18nOverrides(normalized.i18nOverrides);
      }
      loaded.value = true;
      lastFetchedAt = Date.now();
      return normalized;
    })
    .catch(() => {
      return publicConfig.value;
    })
    .finally(() => {
      inFlightPromise = null;
    });

  return inFlightPromise;
}

export function usePublicConfig() {
  return {
    publicConfig,
    siteName: computed(() => publicConfig.value.siteName),
    minWithdrawAmount: computed(() => publicConfig.value.minWithdrawAmount),
    withdrawFeeRate: computed(() => publicConfig.value.withdrawFeeRate),
    safeDailyRate: computed(() => publicConfig.value.safeDailyRate),
    checkinMinRecharge: computed(() => publicConfig.value.checkinMinRecharge),
    lotteryFeeRate: computed(() => publicConfig.value.lotteryFeeRate),
    serviceUrl: computed(() => publicConfig.value.serviceUrl),
    apkDownloadUrl: computed(() => publicConfig.value.apkDownloadUrl),
    areaCodes: computed(() => publicConfig.value.areaCodes),
    refreshPublicConfig,
  };
}
