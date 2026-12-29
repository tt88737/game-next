import Decimal from 'decimal.js';

export type MoneyInput = string | number | Decimal | null | undefined;

/**
 * 安全解析金额为 Decimal，非法或空值回退 0
 */
export function toDecimal(value: MoneyInput): Decimal {
  if (value === null || value === undefined || value === '') {
    return new Decimal(0);
  }
  try {
    const dec = new Decimal(value);
    return dec.isFinite() ? dec : new Decimal(0);
  } catch {
    return new Decimal(0);
  }
}

/**
 * 格式化金额为两位小数字符串（如 1,234.50）
 */
export function formatMoney(value: MoneyInput, decimals = 2): string {
  const dec = toDecimal(value);
  const fixed = dec.toFixed(decimals, Decimal.ROUND_DOWN);
  const [intPart, fracPart] = fixed.split('.');
  const formattedInt = intPart.replace(/\B(?=(\d{3})+(?!\d))/g, ',');
  return fracPart !== undefined ? `${formattedInt}.${fracPart}` : formattedInt;
}

/**
 * 格式化带正负号的账变金额（如 +100.00 / -30.00）
 */
export function formatSignedMoney(value: MoneyInput, decimals = 2): string {
  const dec = toDecimal(value);
  const absFormatted = formatMoney(dec.abs(), decimals);
  if (dec.gt(0)) return `+${absFormatted}`;
  if (dec.lt(0)) return `-${absFormatted}`;
  return absFormatted;
}

/**
 * 比较两个金额大小：a > b 返回 1，a < b 返回 -1，相等返回 0
 */
export function compareMoney(a: MoneyInput, b: MoneyInput): number {
  return toDecimal(a).comparedTo(toDecimal(b));
}

/**
 * 判断金额是否严格大于 0
 */
export function isPositiveMoney(value: MoneyInput): boolean {
  try {
    if (value === null || value === undefined || String(value).trim() === '') {
      return false;
    }
    const dec = new Decimal(value);
    return dec.isFinite() && dec.gt(0);
  } catch {
    return false;
  }
}

/**
 * 规范化提交给后端的金额字符串（保留两位小数，严禁浮点运算）
 */
export function normalizeSubmitAmount(value: MoneyInput): string {
  return toDecimal(value).toFixed(2, Decimal.ROUND_DOWN);
}
