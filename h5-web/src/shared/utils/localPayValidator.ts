export type LocalPayChannelType =
  | 'BANK'
  | 'BANK_CARD'
  | 'PIX'
  | 'UPI'
  | 'GCASH'
  | 'PAYMAYA'
  | 'USDT'
  | 'USDT_TRC20';

export type PixKeyType = 'CPF' | 'EMAIL' | 'PHONE' | 'RANDOM';

export interface LocalPayValidationResult {
  valid: boolean;
  errorKey?: string;
}

/**
 * 巴西 CPF 11 位 mod-11 校验（拒绝全同数字）
 */
export function isValidBrazilCpf(raw?: string | null): boolean {
  if (!raw) return false;
  const digits = raw.replace(/\D/g, '');
  if (digits.length !== 11) return false;
  if (/^(\d)\1{10}$/.test(digits)) return false;

  let sum1 = 0;
  for (let i = 0; i < 9; i += 1) {
    sum1 += Number(digits[i]) * (10 - i);
  }
  const rem1 = (sum1 * 10) % 11;
  const d1 = rem1 === 10 ? 0 : rem1;
  if (d1 !== Number(digits[9])) return false;

  let sum2 = 0;
  for (let i = 0; i < 10; i += 1) {
    sum2 += Number(digits[i]) * (11 - i);
  }
  const rem2 = (sum2 * 10) % 11;
  const d2 = rem2 === 10 ? 0 : rem2;
  return d2 === Number(digits[10]);
}

const EMAIL_RE = /^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}$/;
const PIX_PHONE_RE = /^(?:\+?55\d{10,11}|\d{10,11})$/;
const UUID_RE = /^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$/;
const UPI_VPA_RE = /^[a-zA-Z0-9._-]{2,64}@[a-zA-Z0-9.-]{2,64}$/;
const IFSC_RE = /^[A-Z]{4}0[A-Z0-9]{6}$/;
const PH_MOBILE_RE = /^(09|\+?639)\d{9}$/;
const TRC20_RE = /^T[1-9A-HJ-NP-Za-km-z]{33}$/;
const ERC20_RE = /^0x[0-9a-fA-F]{40}$/;
const BANK_CARD_RE = /^\d{10,24}$/;

export function normalizeDigits(value?: string | null): string {
  return (value || '').replace(/\D/g, '');
}

export function isValidPixKey(keyType: PixKeyType, walletAccount?: string | null, taxId?: string | null): LocalPayValidationResult {
  const value = (walletAccount || '').trim();
  if (!value) {
    return { valid: false, errorKey: 'bankCards.errWalletAccountRequired' };
  }
  if (keyType === 'CPF') {
    if (!isValidBrazilCpf(value)) {
      return { valid: false, errorKey: 'bankCards.errInvalidCpf' };
    }
    if (taxId && normalizeDigits(taxId) !== normalizeDigits(value)) {
      return { valid: false, errorKey: 'bankCards.errPixCpfMismatch' };
    }
    return { valid: true };
  }
  if (keyType === 'EMAIL') {
    return value.length <= 128 && EMAIL_RE.test(value)
      ? { valid: true }
      : { valid: false, errorKey: 'bankCards.errInvalidEmail' };
  }
  if (keyType === 'PHONE') {
    const cleaned = value.replace(/[\s()-]/g, '');
    return PIX_PHONE_RE.test(cleaned)
      ? { valid: true }
      : { valid: false, errorKey: 'bankCards.errInvalidPixPhone' };
  }
  if (keyType === 'RANDOM') {
    return UUID_RE.test(value)
      ? { valid: true }
      : { valid: false, errorKey: 'bankCards.errInvalidPixRandom' };
  }
  return { valid: false, errorKey: 'bankCards.errInvalidPixKeyType' };
}

export function isValidUpiVpa(value?: string | null): boolean {
  const trimmed = (value || '').trim();
  return trimmed.length <= 128 && UPI_VPA_RE.test(trimmed);
}

export function isValidIfsc(value?: string | null): boolean {
  const trimmed = (value || '').trim().toUpperCase();
  if (!trimmed) return true;
  return IFSC_RE.test(trimmed);
}

export function isValidPhMobile(value?: string | null): boolean {
  const cleaned = (value || '').replace(/[\s-]/g, '');
  return PH_MOBILE_RE.test(cleaned);
}

export function isValidUsdtAddress(address?: string | null, network = 'TRC20'): boolean {
  const trimmed = (address || '').trim();
  if (!trimmed) return false;
  if (network.toUpperCase() === 'ERC20') {
    return ERC20_RE.test(trimmed);
  }
  return TRC20_RE.test(trimmed);
}

export function isValidBankCardNo(cardNo?: string | null): boolean {
  const cleaned = (cardNo || '').replace(/\s+/g, '');
  return BANK_CARD_RE.test(cleaned);
}

export interface ValidateWithdrawFormInput {
  channelType: string;
  cardNo?: string;
  walletAccount?: string;
  pixKeyType?: string;
  taxId?: string;
  ifscCode?: string;
  network?: string;
}

/**
 * 与后端 LocalPayValidator.java 同构的统一校验函数
 */
export function validateLocalPayAccount(input: ValidateWithdrawFormInput): LocalPayValidationResult {
  const type = (input.channelType || 'BANK_CARD').toUpperCase();

  if (type === 'BANK' || type === 'BANK_CARD') {
    return isValidBankCardNo(input.cardNo)
      ? { valid: true }
      : { valid: false, errorKey: 'bankCards.errInvalidBankCard' };
  }

  if (type === 'PIX') {
    const keyType = ((input.pixKeyType || '').toUpperCase() || 'CPF') as PixKeyType;
    if (!['CPF', 'EMAIL', 'PHONE', 'RANDOM'].includes(keyType)) {
      return { valid: false, errorKey: 'bankCards.errInvalidPixKeyType' };
    }
    if (!isValidBrazilCpf(input.taxId)) {
      return { valid: false, errorKey: 'bankCards.errInvalidCpf' };
    }
    return isValidPixKey(keyType, input.walletAccount || input.cardNo, input.taxId);
  }

  if (type === 'UPI') {
    const vpa = (input.walletAccount || input.cardNo || '').trim();
    if (!isValidUpiVpa(vpa)) {
      return { valid: false, errorKey: 'bankCards.errInvalidUpi' };
    }
    if (input.ifscCode && !isValidIfsc(input.ifscCode)) {
      return { valid: false, errorKey: 'bankCards.errInvalidIfsc' };
    }
    return { valid: true };
  }

  if (type === 'GCASH' || type === 'PAYMAYA') {
    const mobile = (input.walletAccount || input.cardNo || '').trim();
    return isValidPhMobile(mobile)
      ? { valid: true }
      : { valid: false, errorKey: 'bankCards.errInvalidPhMobile' };
  }

  if (type === 'USDT' || type === 'USDT_TRC20') {
    const addr = (input.walletAccount || input.cardNo || '').trim();
    const net = (input.network || 'TRC20').toUpperCase();
    return isValidUsdtAddress(addr, net)
      ? { valid: true }
      : {
          valid: false,
          errorKey: net === 'ERC20' ? 'bankCards.errInvalidErc20' : 'bankCards.errInvalidTrc20',
        };
  }

  return { valid: true };
}
