import { computed, ref } from 'vue';
import { Locale as VantLocale } from 'vant';
import vantEnUS from 'vant/es/locale/lang/en-US';
import vantZhCN from 'vant/es/locale/lang/zh-CN';
import { enUS } from './en-US';
import { zhCN } from './zh-CN';
import { getCurrencySymbol } from '@/shared/utils/currency';

export type AppLocale = 'zh-CN' | 'en-US';

export interface I18nOverrides {
  zhCn?: Record<string, string>;
  enUs?: Record<string, string>;
}

export const LOCALE_STORAGE_KEY = 'game_next_locale';

const messagesMap: Record<AppLocale, Record<string, unknown>> = {
  'zh-CN': zhCN,
  'en-US': enUS,
};

const overrideMap: Record<AppLocale, Record<string, string>> = {
  'zh-CN': {},
  'en-US': {},
};

const overrideVersion = ref(0);

function normalizeOverrideRecord(source?: Record<string, string> | null): Record<string, string> {
  if (!source || typeof source !== 'object') return {};
  const result: Record<string, string> = {};
  for (const [k, v] of Object.entries(source)) {
    if (typeof k === 'string' && k.trim() && typeof v === 'string' && v.trim()) {
      result[k.trim()] = v;
    }
  }
  return result;
}

/**
 * 动态合并后台下发的多语言覆盖词条，并触发依赖 t() 的视图响应式刷新
 */
export function applyI18nOverrides(overrides?: I18nOverrides | null): void {
  if (!overrides || typeof overrides !== 'object') {
    overrideMap['zh-CN'] = {};
    overrideMap['en-US'] = {};
    overrideVersion.value += 1;
    return;
  }
  overrideMap['zh-CN'] = normalizeOverrideRecord(overrides.zhCn);
  overrideMap['en-US'] = normalizeOverrideRecord(overrides.enUs);
  overrideVersion.value += 1;
}

function readStoredLocale(): AppLocale {
  try {
    const saved = window.localStorage.getItem(LOCALE_STORAGE_KEY);
    if (saved === 'en-US' || saved === 'zh-CN') {
      return saved;
    }
  } catch {
    // 兼容 Capacitor WebView 或受限隐私模式
  }
  return 'zh-CN';
}

function applyVantLocale(next: AppLocale): void {
  if (next === 'en-US') {
    VantLocale.use('en-US', vantEnUS);
  } else {
    VantLocale.use('zh-CN', vantZhCN);
  }
  if (typeof document !== 'undefined') {
    document.documentElement.lang = next;
  }
}

const currentLocale = ref<AppLocale>(readStoredLocale());
applyVantLocale(currentLocale.value);

function resolveMessage(source: Record<string, unknown>, key: string): string | undefined {
  const segments = key.split('.');
  let cursor: unknown = source;
  for (const segment of segments) {
    if (!cursor || typeof cursor !== 'object') {
      return undefined;
    }
    cursor = (cursor as Record<string, unknown>)[segment];
  }
  return typeof cursor === 'string' ? cursor : undefined;
}

export function setLocale(next: AppLocale): void {
  if (currentLocale.value === next) return;
  currentLocale.value = next;
  applyVantLocale(next);
  try {
    window.localStorage.setItem(LOCALE_STORAGE_KEY, next);
  } catch {
    // 忽略存储异常
  }
}

export function toggleLocale(): AppLocale {
  const next: AppLocale = currentLocale.value === 'zh-CN' ? 'en-US' : 'zh-CN';
  setLocale(next);
  return next;
}

export function t(key: string, params?: Record<string, string | number>): string {
  void overrideVersion.value;
  const activeLocale = currentLocale.value;
  const activeDict = messagesMap[activeLocale] ?? messagesMap['zh-CN'];
  const template =
    overrideMap[activeLocale]?.[key] ??
    resolveMessage(activeDict, key) ??
    overrideMap['zh-CN']?.[key] ??
    resolveMessage(messagesMap['zh-CN'], key) ??
    key;

  const mergedParams: Record<string, string | number> = {
    symbol: getCurrencySymbol(),
    ...(params ?? {}),
  };

  return template.replace(/\{(\w+)\}/g, (_, paramKey: string) => {
    const val = mergedParams[paramKey];
    return val !== undefined && val !== null ? String(val) : `{${paramKey}}`;
  });
}

export function useI18n() {
  return {
    locale: currentLocale,
    isZh: computed(() => currentLocale.value === 'zh-CN'),
    isEn: computed(() => currentLocale.value === 'en-US'),
    setLocale,
    toggleLocale,
    t,
  };
}
