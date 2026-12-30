import { computed, ref } from 'vue';

export type ThemePreset = 'black-gold' | 'emerald-light' | 'royal-blue' | 'crimson-vip';

export interface SiteThemeTokens {
  primaryColor?: string | null;
  accentColor?: string | null;
  cardRadius?: number | null;
}

export interface SiteThemeConfig {
  preset: ThemePreset;
  tokens?: SiteThemeTokens | null;
}

export interface ThemePresetDefinition {
  code: ThemePreset;
  isLight: boolean;
  defaultThemeColor: string;
}

export const THEME_PRESETS: Record<ThemePreset, ThemePresetDefinition> = {
  'black-gold': { code: 'black-gold', isLight: false, defaultThemeColor: '#08090c' },
  'emerald-light': { code: 'emerald-light', isLight: true, defaultThemeColor: '#ffffff' },
  'royal-blue': { code: 'royal-blue', isLight: false, defaultThemeColor: '#070d1f' },
  'crimson-vip': { code: 'crimson-vip', isLight: false, defaultThemeColor: '#14070a' },
};

const STORAGE_KEY = 'game_next_site_theme';
const HEX_COLOR_RE = /^#[0-9a-fA-F]{6}$/;

const currentPreset = ref<ThemePreset>('black-gold');
const currentTokens = ref<SiteThemeTokens>({});

export const vanTheme = computed<'dark' | 'light'>(() => {
  return THEME_PRESETS[currentPreset.value]?.isLight ? 'light' : 'dark';
});

export function getActiveThemePreset(): ThemePreset {
  return currentPreset.value;
}

function normalizePreset(raw?: string | null): ThemePreset {
  if (raw && raw in THEME_PRESETS) {
    return raw as ThemePreset;
  }
  return 'black-gold';
}

function sanitizeHex(raw?: string | null): string | null {
  if (typeof raw !== 'string') return null;
  const t = raw.trim().toLowerCase();
  return HEX_COLOR_RE.test(t) ? t : null;
}

function applyToDom(preset: ThemePreset, tokens: SiteThemeTokens): void {
  if (typeof document === 'undefined') return;
  const root = document.documentElement;
  root.setAttribute('data-theme', preset);

  const primary = sanitizeHex(tokens.primaryColor);
  const accent = sanitizeHex(tokens.accentColor);
  const radius =
    typeof tokens.cardRadius === 'number' && tokens.cardRadius >= 0 && tokens.cardRadius <= 32
      ? tokens.cardRadius
      : null;

  if (primary) {
    root.style.setProperty('--gold-primary', primary);
    root.style.setProperty('--van-primary-color', primary);
    root.style.setProperty('--van-tabbar-item-active-color', primary);
    root.style.setProperty('--van-tabs-bottom-bar-color', primary);
    root.style.setProperty('--van-nav-bar-icon-color', primary);
    root.style.setProperty('--van-nav-bar-text-color', primary);
    root.style.setProperty('--van-button-primary-border-color', primary);
    root.style.setProperty(
      '--gold-gradient',
      `linear-gradient(135deg, ${accent || primary} 0%, ${primary} 100%)`,
    );
    root.style.setProperty(
      '--van-button-primary-background',
      `linear-gradient(135deg, ${accent || primary} 0%, ${primary} 100%)`,
    );
  } else {
    root.style.removeProperty('--gold-primary');
    root.style.removeProperty('--van-primary-color');
    root.style.removeProperty('--van-tabbar-item-active-color');
    root.style.removeProperty('--van-tabs-bottom-bar-color');
    root.style.removeProperty('--van-nav-bar-icon-color');
    root.style.removeProperty('--van-nav-bar-text-color');
    root.style.removeProperty('--van-button-primary-border-color');
    root.style.removeProperty('--gold-gradient');
    root.style.removeProperty('--van-button-primary-background');
  }

  if (accent) {
    root.style.setProperty('--gold-light', accent);
    root.style.setProperty('--brand-accent', accent);
    root.style.setProperty('--van-tab-active-text-color', accent);
  } else {
    root.style.removeProperty('--gold-light');
    root.style.removeProperty('--brand-accent');
    root.style.removeProperty('--van-tab-active-text-color');
  }

  if (radius !== null) {
    root.style.setProperty('--card-radius', `${radius}px`);
  } else {
    root.style.removeProperty('--card-radius');
  }
}

export function applySiteTheme(theme?: Partial<SiteThemeConfig> | null): void {
  const preset = normalizePreset(theme?.preset);
  const tokens: SiteThemeTokens = {
    primaryColor: sanitizeHex(theme?.tokens?.primaryColor),
    accentColor: sanitizeHex(theme?.tokens?.accentColor),
    cardRadius:
      typeof theme?.tokens?.cardRadius === 'number' &&
      theme.tokens.cardRadius >= 0 &&
      theme.tokens.cardRadius <= 32
        ? theme.tokens.cardRadius
        : null,
  };
  currentPreset.value = preset;
  currentTokens.value = tokens;
  applyToDom(preset, tokens);

  try {
    window.localStorage.setItem(STORAGE_KEY, JSON.stringify({ preset, tokens }));
  } catch {
    // 忽略隐私模式存储错误
  }
}

export function hydrateCachedTheme(): void {
  try {
    const raw = window.localStorage.getItem(STORAGE_KEY);
    if (!raw) {
      applyToDom('black-gold', {});
      return;
    }
    const parsed = JSON.parse(raw) as Partial<SiteThemeConfig>;
    const preset = normalizePreset(parsed?.preset);
    const tokens: SiteThemeTokens = {
      primaryColor: sanitizeHex(parsed?.tokens?.primaryColor),
      accentColor: sanitizeHex(parsed?.tokens?.accentColor),
      cardRadius:
        typeof parsed?.tokens?.cardRadius === 'number' ? parsed.tokens.cardRadius : null,
    };
    currentPreset.value = preset;
    currentTokens.value = tokens;
    applyToDom(preset, tokens);
  } catch {
    applyToDom('black-gold', {});
  }
}

export function useSiteTheme() {
  return {
    themePreset: currentPreset,
    themeTokens: currentTokens,
    vanTheme,
    isLightTheme: computed(() => vanTheme.value === 'light'),
    applySiteTheme,
  };
}
