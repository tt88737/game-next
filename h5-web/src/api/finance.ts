import { http } from '@/utils/http';
import type { PageQuery, PageResult } from '@/shared/types/api';
import type {
  BankCardItem,
  CreateBankCardPayload,
  CreateRechargePayload,
  CreateWithdrawPayload,
  H5PayChannelItem,
  RechargeOrderItem,
  WalletInfo,
  WalletLedgerItem,
  WithdrawOrderItem,
} from './types';

export const financeApi = {
  /** 查询当前会员钱包余额 */
  getWallet(): Promise<WalletInfo> {
    return http.get<WalletInfo>('/h5/finance/wallet');
  },

  /** 分页查询账变流水 */
  getLedgerPage(query: PageQuery): Promise<PageResult<WalletLedgerItem>> {
    return http.get<PageResult<WalletLedgerItem>>('/h5/finance/ledger/page', {
      params: {
        pageNo: query.pageNo,
        pageSize: query.pageSize,
      },
    });
  },

  /** 获取已绑定银行卡列表 */
  getBankCards(): Promise<BankCardItem[]> {
    return http.get<BankCardItem[]>('/h5/finance/bank-cards');
  },

  /** 绑定新银行卡（非幂等写接口，禁止重放） */
  createBankCard(payload: CreateBankCardPayload): Promise<string | number> {
    return http.post<string | number>('/h5/finance/bank-cards', payload, {
      noMutationReplay: true,
    });
  },

  /** 获取可用充值支付通道列表 */
  fetchPayChannels(): Promise<H5PayChannelItem[]> {
    return http.get<H5PayChannelItem[]>('/h5/finance/channels');
  },

  /** 发起充值下单（非幂等写接口，禁止重放） */
  createRecharge(payload: CreateRechargePayload): Promise<RechargeOrderItem> {
    return http.post<RechargeOrderItem>('/h5/finance/recharge', payload, {
      noMutationReplay: true,
    });
  },

  /** 分页查询充值记录 */
  getRechargePage(query: PageQuery): Promise<PageResult<RechargeOrderItem>> {
    return http.get<PageResult<RechargeOrderItem>>('/h5/finance/recharge/page', {
      params: {
        pageNo: query.pageNo,
        pageSize: query.pageSize,
      },
    });
  },

  /** 发起提现申请（非幂等写接口，禁止重放） */
  createWithdraw(payload: CreateWithdrawPayload): Promise<WithdrawOrderItem> {
    return http.post<WithdrawOrderItem>('/h5/finance/withdraw', payload, {
      noMutationReplay: true,
    });
  },

  /** 分页查询提现记录 */
  getWithdrawPage(query: PageQuery): Promise<PageResult<WithdrawOrderItem>> {
    return http.get<PageResult<WithdrawOrderItem>>('/h5/finance/withdraw/page', {
      params: {
        pageNo: query.pageNo,
        pageSize: query.pageSize,
      },
    });
  },
};
