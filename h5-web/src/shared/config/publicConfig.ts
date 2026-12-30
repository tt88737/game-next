import { computed, ref } from 'vue';
import { http } from '@/utils/http';
import { applyI18nOverrides, type I18nOverrides } from '@/shared/i18n';
import {
  DEFAULT_CURRENCY_CONFIG,
  updateSiteCurrency,
  type SiteCurrencyConfig,
} from '@/shared/utils/currency';
import { applySiteTheme, type SiteThemeConfig } from '@/shared/theme/themeEngine';

export interface AreaCodeItem {
  id: string | number;
  countryName: string;
  dialCode: string;
  langCode?: string;
}

export interface SiteBrandConfig {
  siteName: string;
  brandTagline: string;
  siteLogoUrl: string;
  siteFaviconUrl: string;
  copyright: string;
  pwaAppName: string;
  pwaShortName: string;
  pwaThemeColor: string;
  pwaBgColor: string;
  pwaIcon192Url: string;
  pwaIcon512Url: string;
}

export interface SiteFeatureFlagsConfig {
  enableLottery: boolean;
  enableThirdGames: boolean;
  enableSafe: boolean;
  enableMall: boolean;
  enableChampionship: boolean;
  enableAgentApply: boolean;
  enablePwaBanner: boolean;
  enableLiveChat: boolean;
  registerMode: 'ALL' | 'PHONE_ONLY' | 'EMAIL_ONLY' | 'USERNAME_ONLY';
  requireInviteCode: boolean;
  enabledWithdrawTypes: string[];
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
  brand: SiteBrandConfig;
  currency: SiteCurrencyConfig;
  theme: SiteThemeConfig;
  features: SiteFeatureFlagsConfig;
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
  brand?: Partial<SiteBrandConfig> | null;
  currency?: Partial<SiteCurrencyConfig> | null;
  theme?: Partial<SiteThemeConfig> | null;
  features?: Partial<SiteFeatureFlagsConfig> | null;
}

export const DEFAULT_AREA_CODES: AreaCodeItem[] = [
  { id: 'default-86', countryName: '中国', dialCode: '+86', langCode: 'zh-CN' },
];

export const DEFAULT_BRAND_CONFIG: SiteBrandConfig = {
  siteName: '皇冠黑金',
  brandTagline: '尊享娱乐平台',
  siteLogoUrl: '',
  siteFaviconUrl: '/icons/icon-192.png',
  copyright: '© 2026 Game Next. All Rights Reserved.',
  pwaAppName: 'Game Next',
  pwaShortName: 'GameNext',
  pwaThemeColor: '#08090c',
  pwaBgColor: '#08090c',
  pwaIcon192Url: '/icons/icon-192.png',
  pwaIcon512Url: '/icons/icon-512.png',
};

export const DEFAULT_FEATURE_FLAGS: SiteFeatureFlagsConfig = {
  enableLottery: true,
  enableThirdGames: true,
  enableSafe: true,
  enableMall: true,
  enableChampionship: true,
  enableAgentApply: true,
  enablePwaBanner: true,
  enableLiveChat: true,
  registerMode: 'ALL',
  requireInviteCode: false,
  enabledWithdrawTypes: ['BANK_CARD', 'UPI', 'PIX', 'USDT_TRC20'],
};

export const DEFAULT_THEME_CONFIG: SiteThemeConfig = {
  preset: 'black-gold',
  tokens: {},
};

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
  brand: { ...DEFAULT_BRAND_CONFIG },
  currency: { ...DEFAULT_CURRENCY_CONFIG },
  theme: { ...DEFAULT_THEME_CONFIG },
  features: { ...DEFAULT_FEATURE_FLAGS },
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

function normalizeOptionalString(value: string | null | undefined, fallback: string): string {
  if (typeof value !== 'string') return fallback;
  return value.trim();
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

function normalizeBrand(raw: RawPublicConfig['brand'], siteName: string): SiteBrandConfig {
  return {
    siteName,
    brandTagline: normalizeString(raw?.brandTagline, DEFAULT_BRAND_CONFIG.brandTagline),
    siteLogoUrl: normalizeOptionalString(raw?.siteLogoUrl, ''),
    siteFaviconUrl: normalizeString(raw?.siteFaviconUrl, DEFAULT_BRAND_CONFIG.siteFaviconUrl),
    copyright: normalizeString(raw?.copyright, `© 2026 ${siteName}. All Rights Reserved.`),
    pwaAppName: normalizeString(raw?.pwaAppName, siteName),
    pwaShortName: normalizeString(raw?.pwaShortName, siteName.replace(/\s+/g, '').slice(0, 12) || 'App'),
    pwaThemeColor: normalizeString(raw?.pwaThemeColor, DEFAULT_BRAND_CONFIG.pwaThemeColor),
    pwaBgColor: normalizeString(raw?.pwaBgColor, DEFAULT_BRAND_CONFIG.pwaBgColor),
    pwaIcon192Url: normalizeString(raw?.pwaIcon192Url, DEFAULT_BRAND_CONFIG.pwaIcon192Url),
    pwaIcon512Url: normalizeString(raw?.pwaIcon512Url, DEFAULT_BRAND_CONFIG.pwaIcon512Url),
  };
}

function normalizeFeatures(raw: RawPublicConfig['features']): SiteFeatureFlagsConfig {
  if (!raw || typeof raw !== 'object') {
    return { ...DEFAULT_FEATURE_FLAGS };
  }
  const withdrawTypes =
    Array.isArray(raw.enabledWithdrawTypes) && raw.enabledWithdrawTypes.length > 0
      ? raw.enabledWithdrawTypes.map((s) => String(s).trim().toUpperCase()).filter(Boolean)
      : [...DEFAULT_FEATURE_FLAGS.enabledWithdrawTypes];
  return {
    enableLottery: raw.enableLottery !== false,
    enableThirdGames: raw.enableThirdGames !== false,
    enableSafe: raw.enableSafe !== false,
    enableMall: raw.enableMall !== false,
    enableChampionship: raw.enableChampionship !== false,
    enableAgentApply: raw.enableAgentApply !== false,
    enablePwaBanner: raw.enablePwaBanner !== false,
    enableLiveChat: raw.enableLiveChat !== false,
    registerMode:
      raw.registerMode === 'PHONE_ONLY' ||
      raw.registerMode === 'EMAIL_ONLY' ||
      raw.registerMode === 'USERNAME_ONLY'
        ? raw.registerMode
        : 'ALL',
    requireInviteCode: Boolean(raw.requireInviteCode),
    enabledWithdrawTypes: withdrawTypes,
  };
}

function normalizeConfig(raw?: RawPublicConfig | null): PublicConfig {
  if (!raw) return { ...DEFAULT_PUBLIC_CONFIG, areaCodes: [...DEFAULT_AREA_CODES] };
  const siteName = normalizeString(raw.siteName, DEFAULT_PUBLIC_CONFIG.siteName);
  return {
    siteName,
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
    brand: normalizeBrand(raw.brand, siteName),
    currency: {
      code: normalizeString(raw.currency?.code, DEFAULT_CURRENCY_CONFIG.code).toUpperCase(),
      symbol: normalizeString(raw.currency?.symbol, DEFAULT_CURRENCY_CONFIG.symbol),
      decimals:
        typeof raw.currency?.decimals === 'number' && Number.isFinite(raw.currency.decimals)
          ? Math.max(0, Math.min(2, Math.round(raw.currency.decimals)))
          : DEFAULT_CURRENCY_CONFIG.decimals,
      position: raw.currency?.position === 'SUFFIX' ? 'SUFFIX' : 'PREFIX',
      quickRechargeAmounts:
        Array.isArray(raw.currency?.quickRechargeAmounts) && raw.currency!.quickRechargeAmounts.length > 0
          ? raw.currency!.quickRechargeAmounts.map(Number).filter((n) => Number.isFinite(n) && n > 0)
          : [...DEFAULT_CURRENCY_CONFIG.quickRechargeAmounts],
      quickBetAmounts:
        Array.isArray(raw.currency?.quickBetAmounts) && raw.currency!.quickBetAmounts.length > 0
          ? raw.currency!.quickBetAmounts.map(Number).filter((n) => Number.isFinite(n) && n > 0)
          : [...DEFAULT_CURRENCY_CONFIG.quickBetAmounts],
    },
    theme: {
      preset: raw.theme?.preset || 'black-gold',
      tokens: raw.theme?.tokens || {},
    },
    features: normalizeFeatures(raw.features),
  };
}

function setMetaContent(name: string, content: string): void {
  if (typeof document === 'undefined' || !content) return;
  let el = document.querySelector<HTMLMetaElement>(`meta[name="${name}"]`);
  if (!el) {
    el = document.createElement('meta');
    el.name = name;
    document.head.appendChild(el);
  }
  el.content = content;
}

function setLinkHref(rel: string, href: string): void {
  if (typeof document === 'undefined' || !href) return;
  let el = document.querySelector<HTMLLinkElement>(`link[rel="${rel}"]`);
  if (!el) {
    el = document.createElement('link');
    el.rel = rel;
    document.head.appendChild(el);
  }
  el.href = href;
}

export function applyBrandIdentity(config: PublicConfig): void {
  if (typeof document === 'undefined') return;
  setMetaContent('theme-color', config.brand.pwaThemeColor);
  setMetaContent('apple-mobile-web-app-title', config.brand.pwaAppName || config.siteName);
  setLinkHref('icon', config.brand.siteFaviconUrl || '/icons/icon-192.png');
  setLinkHref('apple-touch-icon', config.brand.pwaIcon192Url || '/icons/apple-touch-icon.png');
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
      updateSiteCurrency(normalized.currency);
      applySiteTheme(normalized.theme);
      applyBrandIdentity(normalized);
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
    brand: computed(() => publicConfig.value.brand),
    currency: computed(() => publicConfig.value.currency),
    theme: computed(() => publicConfig.value.theme),
    features: computed(() => publicConfig.value.features),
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
