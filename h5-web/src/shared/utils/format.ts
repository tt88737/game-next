import type { WithdrawAccountType } from '@/api/types';
import { t } from '@/shared/i18n';
import { formatDateTimeInSiteTz } from '@/shared/utils/datetime';

export interface WithdrawAccountMeta {
  type: WithdrawAccountType;
  label: string;
  tagType: 'primary' | 'success' | 'warning';
}

export function getWithdrawAccountMeta(accountType?: string | null): WithdrawAccountMeta {
  const normalized = (accountType || 'BANK').toUpperCase();
  if (normalized === 'USDT' || normalized === 'USDT_TRC20') {
    return { type: normalized as WithdrawAccountType, label: 'USDT', tagType: 'success' };
  }
  if (normalized === 'PIX') {
    return { type: 'PIX', label: 'PIX', tagType: 'warning' };
  }
  if (normalized === 'UPI') {
    return { type: 'UPI', label: 'UPI', tagType: 'warning' };
  }
  if (normalized === 'GCASH') {
    return { type: 'GCASH', label: 'GCash', tagType: 'warning' };
  }
  if (normalized === 'PAYMAYA') {
    return { type: 'PAYMAYA', label: 'PayMaya', tagType: 'warning' };
  }
  if (normalized === 'EWALLET') {
    return { type: 'EWALLET', label: t('bankCards.typeEwallet'), tagType: 'warning' };
  }
  if (normalized === 'BANK_CARD') {
    return { type: 'BANK_CARD', label: t('bankCards.typeBank'), tagType: 'primary' };
  }
  return { type: 'BANK', label: t('bankCards.typeBank'), tagType: 'primary' };
}

export function formatDateTime(value?: string | null): string {
  return formatDateTimeInSiteTz(value);
}

export function maskCardNo(cardNo?: string | null): string {
  if (!cardNo) return '--';
  const trimmed = cardNo.replace(/\s+/g, '');
  if (trimmed.length <= 8) return trimmed;
  return `${trimmed.slice(0, 4)} **** **** ${trimmed.slice(-4)}`;
}

const BIZ_TYPE_KEYS: Record<string, string> = {
  RECHARGE: 'bizType.recharge',
  RECHARGE_APPROVE: 'bizType.recharge',
  WITHDRAW_FREEZE: 'bizType.withdrawFreeze',
  WITHDRAW_APPLY: 'bizType.withdrawFreeze',
  WITHDRAW_APPROVE: 'bizType.withdrawApprove',
  WITHDRAW_SUCCESS: 'bizType.withdrawSuccess',
  WITHDRAW_REJECT: 'bizType.withdrawReject',
  WITHDRAW_REFUND: 'bizType.withdrawReject',
  MANUAL_ADD: 'bizType.manualAdd',
  MANUAL_SUB: 'bizType.manualSub',
  MANUAL_ADJUST: 'bizType.manualAdjust',
  REBATE_CLAIM: 'bizType.rebateClaim',
  VIP_REWARD: 'bizType.vipReward',
  WASH_CLAIM: 'bizType.washClaim',
  SAFE_TRANSFER_IN: 'bizType.safeTransferIn',
  SAFE_TRANSFER_OUT: 'bizType.safeTransferOut',
  SAFE_INTEREST: 'bizType.safeInterest',
  TRANSFER_IN: 'bizType.safeTransferIn',
  TRANSFER_OUT: 'bizType.safeTransferOut',
  INTEREST: 'bizType.interest',
  ACT_CHECK_IN: 'bizType.actCheckIn',
  ACT_FIRST_RECHARGE: 'bizType.actFirstRecharge',
  ACT_TURNTABLE: 'bizType.actTurntable',
  ACT_NEW_USER: 'bizType.actNewUser',
  MALL_RAFFLE_PRIZE: 'bizType.mallRafflePrize',
};

export function formatBizType(bizType?: string): string {
  if (!bizType) return t('bizType.default');
  const key = BIZ_TYPE_KEYS[bizType.toUpperCase()];
  return key ? t(key) : bizType;
}
