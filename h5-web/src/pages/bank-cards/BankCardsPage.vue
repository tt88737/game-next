<template>
  <div class="bank-cards-page">
    <van-nav-bar
      title="提现账户管理"
      left-arrow
      right-text="添加"
      fixed
      placeholder
      @click-left="router.back()"
      @click-right="openPopup"
    />

    <div class="page-body">
      <div class="tips-banner">
        <van-icon name="shield-o" />
        <span>支持绑定本人银行卡、USDT 钱包与电子钱包，提交后将锁定收款信息用于本次出款</span>
      </div>

      <van-empty
        v-if="!loading && cards.length === 0"
        description="暂未绑定提现账户，点击右上角或下方按钮添加"
      >
        <van-button round type="primary" size="small" @click="openPopup">
          立即绑定提现账户
        </van-button>
      </van-empty>

      <div v-else class="card-list">
        <div v-for="card in cards" :key="card.id" class="bank-card">
          <div class="bank-card__top">
            <div class="bank-card__title-wrap">
              <van-tag :type="getWithdrawAccountMeta(card.accountType).tagType" round>
                {{ getWithdrawAccountMeta(card.accountType).label }}
              </van-tag>
              <span class="bank-name">{{ card.bankName }}</span>
              <van-tag v-if="card.network" plain type="primary" round>
                {{ card.network }}
              </van-tag>
            </div>
            <van-tag v-if="isDefaultCard(card)" type="warning" round>默认</van-tag>
          </div>
          <div class="bank-card__no mono-num">{{ maskCardNo(card.cardNo) }}</div>
          <div class="bank-card__bottom">
            <span v-if="getWithdrawAccountMeta(card.accountType).type === 'USDT'">
              链网络：{{ card.network || '--' }}
            </span>
            <span v-else>
              {{ getWithdrawAccountMeta(card.accountType).type === 'EWALLET' ? '持有人' : '开户人' }}：{{ card.accountName }}
            </span>
            <span v-if="card.ifscCode" class="mono-num">支行：{{ card.ifscCode }}</span>
          </div>
        </div>

        <van-button round block plain type="primary" class="add-btn" @click="openPopup">
          + 绑定新提现账户
        </van-button>
      </div>
    </div>

    <van-popup
      v-model:show="showPopup"
      position="bottom"
      round
      closeable
      class="bind-popup"
    >
      <div class="popup-inner">
        <h3 class="popup-title gold-text">绑定提现账户</h3>

        <div class="account-type-tabs" role="tablist" aria-label="账户类型">
          <button
            v-for="tab in ACCOUNT_TYPE_OPTIONS"
            :key="tab.value"
            type="button"
            class="type-tab-btn"
            :class="{ active: form.accountType === tab.value }"
            @click="switchAccountType(tab.value)"
          >
            {{ tab.label }}
          </button>
        </div>

        <van-form :key="form.accountType" @submit="handleCreateCard">
          <van-cell-group inset class="popup-form-group">
            <template v-if="form.accountType === 'BANK'">
              <div class="quick-banks-wrap">
                <span class="quick-banks-label">常用银行快捷选择</span>
                <div class="quick-banks-tags">
                  <button
                    v-for="bank in COMMON_BANKS"
                    :key="bank"
                    type="button"
                    class="quick-bank-tag tap-press"
                    :class="{ active: form.bankName === bank }"
                    @click="form.bankName = bank"
                  >
                    {{ bank }}
                  </button>
                </div>
              </div>
              <van-field
                v-model.trim="form.bankName"
                label="银行名称"
                placeholder="如：中国工商银行 / 招商银行"
                clearable
                :rules="[{ required: true, message: '请输入银行名称' }]"
              />
              <van-field
                v-model.trim="form.accountName"
                label="开户人姓名"
                placeholder="请输入开户人真实姓名"
                clearable
                :rules="[{ required: true, message: '请输入开户人姓名' }]"
              />
              <van-field
                v-model.trim="form.cardNo"
                label="银行卡号"
                placeholder="请输入 10-24 位银行卡号"
                clearable
                :rules="[
                  { required: true, message: '请输入银行卡号' },
                  { pattern: /^[0-9]{10,24}$/, message: '银行卡号需为 10-24 位数字' },
                ]"
              />
              <van-field
                v-model.trim="form.ifscCode"
                label="开户支行"
                placeholder="选填：如北京朝阳支行"
                clearable
              />
            </template>

            <template v-else-if="form.accountType === 'USDT'">
              <van-cell title="链网络" center>
                <template #right-icon>
                  <div class="network-switch">
                    <button
                      v-for="net in USDT_NETWORKS"
                      :key="net"
                      type="button"
                      class="net-btn"
                      :class="{ active: form.network === net }"
                      @click="form.network = net"
                    >
                      {{ net }}
                    </button>
                  </div>
                </template>
              </van-cell>
              <van-field
                v-model.trim="form.bankName"
                label="钱包备注名"
                placeholder="如：币安钱包 / OKX"
                clearable
                :rules="[{ required: true, message: '请输入钱包备注名' }]"
              />
              <van-field
                v-model.trim="form.cardNo"
                label="USDT 地址"
                placeholder="请输入 USDT 收款钱包地址"
                clearable
                :rules="[
                  { required: true, message: '请输入 USDT 钱包地址' },
                  { pattern: /^[A-Za-z0-9]{16,64}$/, message: '请输入有效的钱包地址' },
                ]"
              />
            </template>

            <template v-else>
              <van-field
                v-model.trim="form.network"
                label="钱包平台"
                placeholder="如：支付宝 / 微信支付"
                clearable
                :rules="[{ required: true, message: '请输入钱包平台名称' }]"
              />
              <van-field
                v-model.trim="form.accountName"
                label="持有人姓名"
                placeholder="请输入钱包持有人姓名"
                clearable
                :rules="[{ required: true, message: '请输入持有人姓名' }]"
              />
              <van-field
                v-model.trim="form.cardNo"
                label="钱包账号"
                placeholder="请输入电子钱包收款账号"
                clearable
                :rules="[{ required: true, message: '请输入钱包账号' }]"
              />
            </template>

            <van-cell title="设为默认提现账户">
              <template #right-icon>
                <van-switch v-model="form.isDefault" size="20" />
              </template>
            </van-cell>
          </van-cell-group>

          <div class="popup-actions">
            <van-button
              round
              block
              type="primary"
              native-type="submit"
              :loading="submitting"
              :disabled="submitting"
              loading-text="正在绑定..."
            >
              确认绑定
            </van-button>
          </div>
        </van-form>
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { financeApi } from '@/api/finance';
import type { BankCardItem, CreateBankCardReq, WithdrawAccountType } from '@/api/types';
import { usePublicConfig } from '@/shared/config/publicConfig';
import { getWithdrawAccountMeta, maskCardNo } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

const { features } = usePublicConfig();

const ALL_ACCOUNT_TYPE_OPTIONS: Array<{ value: WithdrawAccountType; label: string }> = [
  { value: 'BANK', label: '银行卡' },
  { value: 'USDT', label: 'USDT 钱包' },
  { value: 'EWALLET', label: '电子钱包' },
];

const ACCOUNT_TYPE_OPTIONS = computed(() => {
  const enabled = features.value.enabledWithdrawTypes;
  if (!Array.isArray(enabled) || enabled.length === 0) return ALL_ACCOUNT_TYPE_OPTIONS;
  const allowBank = enabled.includes('BANK_CARD');
  const allowUsdt = enabled.includes('USDT_TRC20');
  const allowEwallet = enabled.includes('UPI') || enabled.includes('PIX');
  const filtered = ALL_ACCOUNT_TYPE_OPTIONS.filter((opt) => {
    if (opt.value === 'BANK') return allowBank;
    if (opt.value === 'USDT') return allowUsdt;
    if (opt.value === 'EWALLET') return allowEwallet;
    return true;
  });
  return filtered.length > 0 ? filtered : ALL_ACCOUNT_TYPE_OPTIONS;
});
const USDT_NETWORKS = ['TRC20', 'ERC20'] as const;
const COMMON_BANKS = [
  '中国工商银行',
  '中国建设银行',
  '中国农业银行',
  '招商银行',
  '中国银行',
  '交通银行',
] as const;

const router = useRouter();
const authStore = useAuthStore();

const cards = ref<BankCardItem[]>([]);
const loading = ref(false);
const showPopup = ref(false);
const submitting = ref(false);

const form = reactive({
  accountType: 'BANK' as WithdrawAccountType,
  network: '',
  bankName: '',
  accountName: '',
  cardNo: '',
  ifscCode: '',
  isDefault: true,
});

function isDefaultCard(card: BankCardItem): boolean {
  return card.isDefault === 1 || card.isDefault === true;
}

function resetFormFields(accountType: WithdrawAccountType): void {
  form.accountType = accountType;
  form.network = accountType === 'USDT' ? 'TRC20' : '';
  form.bankName = '';
  form.accountName = '';
  form.cardNo = '';
  form.ifscCode = '';
}

function switchAccountType(accountType: WithdrawAccountType): void {
  if (form.accountType === accountType) return;
  resetFormFields(accountType);
}

function openPopup(): void {
  const allowed = ACCOUNT_TYPE_OPTIONS.value;
  if (allowed.length > 0 && !allowed.some((opt) => opt.value === form.accountType)) {
    resetFormFields(allowed[0].value);
  }
  showPopup.value = true;
}

function buildCreatePayload(): CreateBankCardReq {
  const isDefault = form.isDefault ? 1 : 0;
  if (form.accountType === 'USDT') {
    const network = form.network || 'TRC20';
    return {
      accountType: 'USDT',
      network,
      bankName: form.bankName,
      accountName: form.bankName,
      cardNo: form.cardNo,
      isDefault,
    };
  }
  if (form.accountType === 'EWALLET') {
    return {
      accountType: 'EWALLET',
      network: form.network,
      bankName: form.network,
      accountName: form.accountName,
      cardNo: form.cardNo,
      isDefault,
    };
  }
  return {
    accountType: 'BANK',
    bankName: form.bankName,
    accountName: form.accountName,
    cardNo: form.cardNo,
    ifscCode: form.ifscCode || undefined,
    isDefault,
  };
}

async function fetchCards(): Promise<void> {
  if (loading.value) return;
  loading.value = true;
  const epochSnapshot = authStore.sessionEpoch;

  try {
    const data = await financeApi.getBankCards();
    if (epochSnapshot !== authStore.sessionEpoch) return;
    cards.value = data;
  } catch (error) {
    const message = error instanceof ApiError ? error.message : '加载提现账户失败';
    showToast(message);
  } finally {
    loading.value = false;
  }
}

async function handleCreateCard(): Promise<void> {
  if (submitting.value) return;
  submitting.value = true;

  try {
    await financeApi.createBankCard(buildCreatePayload());
    showSuccessToast('提现账户绑定成功');
    showPopup.value = false;
    resetFormFields('BANK');
    await fetchCards();
  } catch (error) {
    const message = error instanceof ApiError ? error.message : '绑定失败';
    showToast(message);
  } finally {
    submitting.value = false;
  }
}

onMounted(() => {
  void fetchCards();
});
</script>

<style scoped>
.page-body {
  padding: 14px 16px 28px;
}

.tips-banner {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 12px;
  margin-bottom: 14px;
  border-radius: 10px;
  background: rgba(212, 175, 55, 0.1);
  border: 1px solid var(--border-gold);
  color: var(--gold-light);
  font-size: 12px;
}

.card-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.bank-card {
  padding: 16px;
  border-radius: 14px;
  background: var(--gold-card-gradient);
  border: 1px solid var(--border-gold);
}

.bank-card__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 12px;
}

.bank-card__title-wrap {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.bank-name {
  font-size: 15px;
  font-weight: 700;
  color: var(--gold-light);
}

.account-type-tabs {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  margin-bottom: 14px;
}

.type-tab-btn {
  height: 34px;
  border-radius: 8px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-elevated);
  color: var(--text-secondary);
  font-size: 13px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
}

.type-tab-btn.active {
  border-color: var(--gold-primary);
  background: rgba(212, 175, 55, 0.16);
  color: var(--gold-light);
  font-weight: 600;
}

.network-switch {
  display: inline-flex;
  gap: 6px;
}

.net-btn {
  padding: 4px 10px;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-elevated);
  color: var(--text-secondary);
  font-size: 12px;
  cursor: pointer;
}

.net-btn.active {
  border-color: var(--gold-primary);
  background: rgba(212, 175, 55, 0.18);
  color: var(--gold-light);
  font-weight: 600;
}

.bank-card__no {
  font-size: 18px;
  font-weight: 600;
  letter-spacing: 1px;
  color: var(--text-primary);
  margin-bottom: 12px;
}

.bank-card__bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: var(--text-secondary);
}

.add-btn {
  margin-top: 6px;
  color: #f4dc8f !important;
  border-color: rgba(212, 175, 55, 0.72) !important;
  background: rgba(212, 175, 55, 0.1) !important;
  font-weight: 600;
}

.quick-banks-wrap {
  padding: 10px 12px 6px;
  border-bottom: 1px solid var(--border-subtle);
}

.quick-banks-label {
  display: block;
  font-size: 11px;
  color: var(--text-muted);
  margin-bottom: 8px;
}

.quick-banks-tags {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.quick-bank-tag {
  padding: 4px 10px;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-elevated);
  color: var(--text-secondary);
  font-size: 11px;
  cursor: pointer;
}

.quick-bank-tag.active {
  border-color: var(--gold-primary);
  background: rgba(212, 175, 55, 0.2);
  color: #f8e7b0;
  font-weight: 600;
}

.popup-actions :deep(.van-button--primary) {
  color: #140f05 !important;
  font-weight: 700;
}

.popup-inner {
  padding: 18px 16px 24px;
}

.popup-title {
  margin: 0 0 14px;
  text-align: center;
  font-size: 17px;
  font-weight: 700;
}

.popup-form-group {
  margin: 0 !important;
  border: 1px solid var(--border-subtle);
  border-radius: 10px;
  overflow: hidden;
}

.popup-actions {
  margin-top: 16px;
}
</style>
