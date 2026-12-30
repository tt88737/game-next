import { computed, ref } from 'vue';
import { Locale as VantLocale } from 'vant';
import vantEnUS from 'vant/es/locale/lang/en-US';
import vantEsES from 'vant/es/locale/lang/es-ES';
import vantHiIN from 'vant/es/locale/lang/hi-IN';
import vantPtBR from 'vant/es/locale/lang/pt-BR';
import vantThTH from 'vant/es/locale/lang/th-TH';
import vantViVN from 'vant/es/locale/lang/vi-VN';
import vantZhCN from 'vant/es/locale/lang/zh-CN';
import { enUS } from './en-US';
import { hiIN } from './hi-IN';
import { ptBR } from './pt-BR';
import { viVN } from './vi-VN';
import { zhCN } from './zh-CN';
import { getCurrencySymbol } from '@/shared/utils/currency';

export type AppLocale = string;

export interface I18nOverrides {
  zhCn?: Record<string, string>;
  enUs?: Record<string, string>;
}

export interface LocaleMeta {
  code: string;
  label: string;
  shortLabel: string;
}

export const SUPPORTED_LOCALE_META: LocaleMeta[] = [
  { code: 'zh-CN', label: '简体中文', shortLabel: '中文' },
  { code: 'en-US', label: 'English', shortLabel: 'EN' },
  { code: 'pt-BR', label: 'Português (BR)', shortLabel: 'PT' },
  { code: 'vi-VN', label: 'Tiếng Việt', shortLabel: 'VI' },
  { code: 'hi-IN', label: 'हिन्दी (IN)', shortLabel: 'HI' },
  { code: 'th-TH', label: 'ไทย (TH)', shortLabel: 'TH' },
  { code: 'es-ES', label: 'Español', shortLabel: 'ES' },
];

const VANT_LOCALES: Record<string, Record<string, unknown>> = {
  'zh-CN': vantZhCN,
  'en-US': vantEnUS,
  'pt-BR': vantPtBR,
  'vi-VN': vantViVN,
  'hi-IN': vantHiIN,
  'th-TH': vantThTH,
  'es-ES': vantEsES,
};

export const LOCALE_STORAGE_KEY = 'game_next_locale';

const messagesMap: Record<string, Record<string, unknown>> = {
  'zh-CN': zhCN,
  'en-US': enUS,
  'pt-BR': ptBR,
  'vi-VN': viVN,
  'hi-IN': hiIN,
};

const overrideMap: Record<string, Record<string, string>> = {
  'zh-CN': {},
  'en-US': {},
};

const enabledLangCodes = ref<string[]>(['zh-CN', 'en-US']);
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

export function applyLocaleConfig(
  defaultLang?: string | null,
  enabledLangs?: string[] | null,
  bundles?: Record<string, Record<string, string>> | null,
): void {
  if (Array.isArray(enabledLangs) && enabledLangs.length > 0) {
    const clean = enabledLangs.map((s) => String(s).trim()).filter(Boolean);
    if (clean.length > 0) {
      enabledLangCodes.value = clean;
    }
  }

  if (bundles && typeof bundles === 'object') {
    for (const [lang, rec] of Object.entries(bundles)) {
      overrideMap[lang] = normalizeOverrideRecord(rec);
    }
    overrideVersion.value += 1;
  }

  const saved = readStoredLocaleRaw();
  if (!saved && defaultLang && enabledLangCodes.value.includes(defaultLang)) {
    setLocale(defaultLang, false);
  } else if (!enabledLangCodes.value.includes(currentLocale.value)) {
    const next = defaultLang && enabledLangCodes.value.includes(defaultLang)
      ? defaultLang
      : enabledLangCodes.value[0];
    setLocale(next, false);
  }
}

function readStoredLocaleRaw(): string | null {
  try {
    return window.localStorage.getItem(LOCALE_STORAGE_KEY);
  } catch {
    return null;
  }
}

function readStoredLocale(): AppLocale {
  const saved = readStoredLocaleRaw();
  if (saved && saved.trim()) {
    return saved.trim();
  }
  return 'zh-CN';
}

function applyVantLocale(next: AppLocale): void {
  const pack = VANT_LOCALES[next] || (next === 'zh-CN' ? vantZhCN : vantEnUS);
  VantLocale.use(next in VANT_LOCALES ? next : 'en-US', pack);
  if (typeof document !== 'undefined') {
    document.documentElement.lang = next;
  }
}

const currentLocale = ref<AppLocale>(readStoredLocale());
applyVantLocale(currentLocale.value);

function resolveMessage(source: Record<string, unknown> | undefined, key: string): string | undefined {
  if (!source) return undefined;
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

export function setLocale(next: AppLocale, persist = true): void {
  if (!next) return;
  currentLocale.value = next;
  applyVantLocale(next);
  if (persist) {
    try {
      window.localStorage.setItem(LOCALE_STORAGE_KEY, next);
    } catch {
      // 忽略存储异常
    }
  }
}

export function toggleLocale(): AppLocale {
  const list = enabledLangCodes.value;
  if (list.length <= 1) return currentLocale.value;
  const idx = list.indexOf(currentLocale.value);
  const next = list[(idx + 1) % list.length];
  setLocale(next);
  return next;
}

export function getLocaleMeta(code: string): LocaleMeta {
  return SUPPORTED_LOCALE_META.find((m) => m.code === code) || {
    code,
    label: code,
    shortLabel: code.slice(0, 2).toUpperCase(),
  };
}

export function t(key: string, params?: Record<string, string | number>): string {
  void overrideVersion.value;
  const activeLocale = currentLocale.value;
  const template =
    overrideMap[activeLocale]?.[key] ??
    resolveMessage(messagesMap[activeLocale], key) ??
    overrideMap['en-US']?.[key] ??
    resolveMessage(messagesMap['en-US'], key) ??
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

export const enabledLocales = computed<LocaleMeta[]>(() =>
  enabledLangCodes.value.map((code) => getLocaleMeta(code)),
);

export const currentLocaleShortLabel = computed(() => getLocaleMeta(currentLocale.value).shortLabel);

export function useI18n() {
  return {
    locale: currentLocale,
    enabledLocales,
    currentLocaleShortLabel,
    isZh: computed(() => currentLocale.value === 'zh-CN'),
    isEn: computed(() => currentLocale.value === 'en-US'),
    setLocale,
    toggleLocale,
    t,
  };
}
