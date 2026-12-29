import type { WithdrawAccountType } from '@/api/types';

export interface WithdrawAccountMeta {
  type: WithdrawAccountType;
  label: string;
  tagType: 'primary' | 'success' | 'warning';
}

/**
 * 提现账户类型中文标签与样式映射（缺省按 BANK 处理）
 */
export function getWithdrawAccountMeta(accountType?: string | null): WithdrawAccountMeta {
  const normalized = (accountType || 'BANK').toUpperCase();
  if (normalized === 'USDT') {
    return { type: 'USDT', label: 'USDT', tagType: 'success' };
  }
  if (normalized === 'EWALLET') {
    return { type: 'EWALLET', label: '电子钱包', tagType: 'warning' };
  }
  return { type: 'BANK', label: '银行卡', tagType: 'primary' };
}

/**
 * 格式化后端时间字符串为中文可读格式
 */
export function formatDateTime(value?: string | null): string {
  if (!value) return '--';
  const normalized = value.includes('T') ? value : value.replace(' ', 'T');
  const date = new Date(normalized);
  if (Number.isNaN(date.getTime())) {
    return value;
  }
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} ${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
}

/**
 * 银行卡号脱敏展示（保留前 4 后 4）
 */
export function maskCardNo(cardNo?: string | null): string {
  if (!cardNo) return '--';
  const trimmed = cardNo.replace(/\s+/g, '');
  if (trimmed.length <= 8) return trimmed;
  return `${trimmed.slice(0, 4)} **** **** ${trimmed.slice(-4)}`;
}

/**
 * 账变业务类型中文映射
 */
export function formatBizType(bizType?: string): string {
  const map: Record<string, string> = {
    RECHARGE: '充值入账',
    RECHARGE_APPROVE: '充值入账',
    WITHDRAW_FREEZE: '提现冻结',
    WITHDRAW_APPLY: '提现冻结',
    WITHDRAW_APPROVE: '提现核销',
    WITHDRAW_SUCCESS: '提现成功',
    WITHDRAW_REJECT: '提现驳回退回',
    WITHDRAW_REFUND: '提现驳回退回',
    MANUAL_ADD: '后台人工加款',
    MANUAL_SUB: '后台人工扣款',
    MANUAL_ADJUST: '人工调账',
    REBATE_CLAIM: '代理返佣领取',
    VIP_REWARD: 'VIP 礼金领取',
    WASH_CLAIM: '会员洗码返水',
    SAFE_TRANSFER_IN: '转入保险箱',
    SAFE_TRANSFER_OUT: '保险箱转出',
    SAFE_INTEREST: '保险箱日结利息',
    TRANSFER_IN: '转入保险箱',
    TRANSFER_OUT: '保险箱转出',
    INTEREST: '日结利息',
    ACT_CHECK_IN: '每日签到奖励',
    ACT_FIRST_RECHARGE: '首充礼包奖励',
    ACT_TURNTABLE: '大转盘抽奖奖励',
    ACT_NEW_USER: '新会员礼包奖励',
    MALL_RAFFLE_PRIZE: '夺宝开奖派奖',
  };
  if (!bizType) return '账户变动';
  return map[bizType.toUpperCase()] ?? bizType;
}
