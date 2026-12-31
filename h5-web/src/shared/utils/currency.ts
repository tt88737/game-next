import { computed, ref } from 'vue';

export type CurrencyPosition = 'PREFIX' | 'SUFFIX';

export interface SiteCurrencyConfig {
  code: string;
  symbol: string;
  decimals: number;
  position: CurrencyPosition;
  quickRechargeAmounts: number[];
  quickBetAmounts: number[];
  usdtExchangeRate: string;
  usdtRateUpdatedAt: string;
}

export const DEFAULT_CURRENCY_CONFIG: SiteCurrencyConfig = {
  code: 'CNY',
  symbol: '¥',
  decimals: 2,
  position: 'PREFIX',
  quickRechargeAmounts: [100, 500, 1000, 5000, 10000],
  quickBetAmounts: [1, 10, 100, 1000],
  usdtExchangeRate: '7.25',
  usdtRateUpdatedAt: '',
};

const currencyState = ref<SiteCurrencyConfig>({ ...DEFAULT_CURRENCY_CONFIG });

export const currencyCode = computed(() => currencyState.value.code);
export const currencySymbol = computed(() => currencyState.value.symbol);
export const currencyDecimals = computed(() => currencyState.value.decimals);
export const currencyPosition = computed(() => currencyState.value.position);
export const quickRechargeAmounts = computed(() => currencyState.value.quickRechargeAmounts);
export const quickBetAmounts = computed(() => currencyState.value.quickBetAmounts);
export const usdtExchangeRate = computed(() => currencyState.value.usdtExchangeRate || '7.25');
export const usdtRateUpdatedAt = computed(() => currencyState.value.usdtRateUpdatedAt || '');

export function getCurrencySymbol(): string {
  return currencyState.value.symbol || '¥';
}

export function updateSiteCurrency(next?: Partial<SiteCurrencyConfig> | null): void {
  if (!next || typeof next !== 'object') return;
  const code =
    typeof next.code === 'string' && next.code.trim()
      ? next.code.trim().toUpperCase()
      : DEFAULT_CURRENCY_CONFIG.code;
  const symbol =
    typeof next.symbol === 'string' && next.symbol.trim()
      ? next.symbol.trim()
      : DEFAULT_CURRENCY_CONFIG.symbol;
  const decimals =
    typeof next.decimals === 'number' && Number.isFinite(next.decimals)
      ? Math.max(0, Math.min(2, Math.round(next.decimals)))
      : DEFAULT_CURRENCY_CONFIG.decimals;
  const position: CurrencyPosition = next.position === 'SUFFIX' ? 'SUFFIX' : 'PREFIX';
  const quickRecharge =
    Array.isArray(next.quickRechargeAmounts) && next.quickRechargeAmounts.length > 0
      ? next.quickRechargeAmounts.map(Number).filter((n) => Number.isFinite(n) && n > 0)
      : [...DEFAULT_CURRENCY_CONFIG.quickRechargeAmounts];
  const quickBet =
    Array.isArray(next.quickBetAmounts) && next.quickBetAmounts.length > 0
      ? next.quickBetAmounts.map(Number).filter((n) => Number.isFinite(n) && n > 0)
      : [...DEFAULT_CURRENCY_CONFIG.quickBetAmounts];
  const rawRate = next.usdtExchangeRate;
  const parsedRate = rawRate !== undefined && rawRate !== null ? Number(rawRate) : Number.NaN;
  const rateText =
    Number.isFinite(parsedRate) && parsedRate > 0
      ? String(rawRate).trim()
      : DEFAULT_CURRENCY_CONFIG.usdtExchangeRate;
  const rateUpdatedAt =
    typeof next.usdtRateUpdatedAt === 'string' ? next.usdtRateUpdatedAt.trim() : '';

  currencyState.value = {
    code,
    symbol,
    decimals,
    position,
    quickRechargeAmounts: quickRecharge.length > 0 ? quickRecharge : [...DEFAULT_CURRENCY_CONFIG.quickRechargeAmounts],
    quickBetAmounts: quickBet.length > 0 ? quickBet : [...DEFAULT_CURRENCY_CONFIG.quickBetAmounts],
    usdtExchangeRate: rateText,
    usdtRateUpdatedAt: rateUpdatedAt,
  };
}

/**
 * 按当前站点币种配置格式化金额（如 ₹100.00、100,000 ₫、R$ 50.00）
 */
export function formatMoney(
  value: number | string | null | undefined,
  opts?: { decimals?: number; signed?: boolean },
): string {
  const num = Number(value ?? 0);
  if (!Number.isFinite(num)) {
    return `${currencyState.value.symbol}0`;
  }
  const decimals = opts?.decimals ?? currencyState.value.decimals;
  const absFormatted = Math.abs(num).toFixed(Math.max(0, Math.min(4, decimals)));
  const sym = currencyState.value.symbol;
  const body = currencyState.value.position === 'SUFFIX' ? `${absFormatted} ${sym}` : `${sym}${absFormatted}`;
  if (num < 0) return `-${body}`;
  if (opts?.signed && num > 0) return `+${body}`;
  return body;
}

export function useCurrency() {
  return {
    currency: currencyState,
    currencyCode,
    currencySymbol,
    currencyDecimals,
    currencyPosition,
    quickRechargeAmounts,
    quickBetAmounts,
    usdtExchangeRate,
    usdtRateUpdatedAt,
    formatMoney,
  };
}
