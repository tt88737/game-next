<template>
  <div class="bank-cards-page">
    <van-nav-bar
      :title="t('bankCards.navTitle')"
      left-arrow
      :right-text="t('bankCards.addBtn')"
      fixed
      placeholder
      @click-left="router.back()"
      @click-right="openPopup"
    />

    <div class="page-body">
      <div class="tips-banner">
        <van-icon name="shield-o" />
        <span>{{ t('bankCards.tipsBanner') }}</span>
      </div>

      <van-empty
        v-if="!loading && cards.length === 0"
        :description="t('bankCards.emptyDesc')"
      >
        <van-button round type="primary" size="small" @click="openPopup">
          {{ t('bankCards.bindNowBtn') }}
        </van-button>
      </van-empty>

      <div v-else class="card-list">
        <div v-for="card in cards" :key="card.id" class="bank-card">
          <div class="bank-card__top">
            <div class="bank-card__title-wrap">
              <van-tag :type="resolveCardTagType(card)" round>
                {{ resolveCardTypeLabel(card) }}
              </van-tag>
              <span class="bank-name">{{ card.bankName }}</span>
              <van-tag v-if="card.network" plain type="primary" round>
                {{ card.network }}
              </van-tag>
              <van-tag v-if="card.pixKeyType" plain type="success" round>
                {{ card.pixKeyType }}
              </van-tag>
            </div>
            <van-tag v-if="isDefaultCard(card)" type="warning" round>{{ t('bankCards.defaultTag') }}</van-tag>
          </div>

          <div class="bank-card__no mono-num">
            {{ maskCardNo(card.walletAccount || card.cardNo) }}
          </div>

          <div class="bank-card__bottom">
            <span v-if="isUsdtCard(card)">
              {{ t('bankCards.networkPrefix') }}{{ card.network || '--' }}
            </span>
            <span v-else>
              {{ t('bankCards.holderPrefix') }}{{ card.accountName }}
            </span>
            <span v-if="card.ifscCode" class="mono-num">{{ t('bankCards.branchOrIfscPrefix') }}{{ card.ifscCode }}</span>
          </div>

          <div v-if="card.taxId || (card.walletAccount && card.walletAccount !== card.cardNo)" class="bank-card__extra">
            <span v-if="card.taxId" class="mono-num">CPF: {{ card.taxId }}</span>
            <span v-if="card.walletAccount && card.walletAccount !== card.cardNo" class="mono-num">
              {{ t('bankCards.walletAccountPrefix') }}{{ card.walletAccount }}
            </span>
          </div>
        </div>

        <van-button round block plain type="primary" class="add-btn" @click="openPopup">
          + {{ t('bankCards.addNewBtn') }}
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
        <h3 class="popup-title gold-text">{{ t('bankCards.popupTitle') }}</h3>

        <div class="account-type-tabs" role="tablist" :aria-label="t('bankCards.accountTypeLabel')">
          <button
            v-for="tab in accountTypeOptions"
            :key="tab.value"
            type="button"
            class="type-tab-btn"
            :class="{ active: form.channelType === tab.value }"
            @click="switchChannelType(tab.value)"
          >
            {{ tab.label }}
          </button>
        </div>

        <van-form :key="form.channelType" @submit="handleCreateCard">
          <van-cell-group inset class="popup-form-group">
            <!-- BANK_CARD -->
            <template v-if="form.channelType === 'BANK_CARD'">
              <div class="quick-banks-wrap">
                <span class="quick-banks-label">{{ t('bankCards.quickBanksLabel') }}</span>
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
                :label="t('bankCards.bankNameLabel')"
                :placeholder="t('bankCards.bankNamePlaceholder')"
                clearable
                :rules="[{ required: true, message: t('bankCards.bankNamePlaceholder') }]"
              />
              <van-field
                v-model.trim="form.accountName"
                :label="t('bankCards.accountNameLabel')"
                :placeholder="t('bankCards.accountNamePlaceholder')"
                clearable
                :rules="[{ required: true, message: t('bankCards.accountNamePlaceholder') }]"
              />
              <van-field
                v-model.trim="form.cardNo"
                :label="t('bankCards.cardNoLabel')"
                :placeholder="t('bankCards.cardNoPlaceholder')"
                clearable
                :rules="[{ required: true, message: t('bankCards.errInvalidBankCard') }]"
              />
              <van-field
                v-model.trim="form.ifscCode"
                :label="t('bankCards.branchLabel')"
                :placeholder="t('bankCards.branchPlaceholder')"
                clearable
              />
            </template>

            <!-- PIX -->
            <template v-else-if="form.channelType === 'PIX'">
              <van-cell :title="t('bankCards.pixKeyTypeLabel')" center>
                <template #right-icon>
                  <div class="network-switch">
                    <button
                      v-for="kt in PIX_KEY_TYPES"
                      :key="kt"
                      type="button"
                      class="net-btn"
                      :class="{ active: form.pixKeyType === kt }"
                      @click="form.pixKeyType = kt"
                    >
                      {{ kt }}
                    </button>
                  </div>
                </template>
              </van-cell>
              <van-field
                v-model.trim="form.accountName"
                :label="t('bankCards.holderNameLabel')"
                :placeholder="t('bankCards.holderNamePlaceholder')"
                clearable
                :rules="[{ required: true, message: t('bankCards.holderNamePlaceholder') }]"
              />
              <van-field
                v-model.trim="form.taxId"
                :label="t('bankCards.cpfLabel')"
                :placeholder="t('bankCards.cpfPlaceholder')"
                maxlength="14"
                clearable
                :rules="[{ required: true, message: t('bankCards.errInvalidCpf') }]"
              />
              <van-field
                v-model.trim="form.walletAccount"
                :label="t('bankCards.pixKeyValueLabel')"
                :placeholder="pixKeyPlaceholder"
                clearable
                :rules="[{ required: true, message: t('bankCards.errWalletAccountRequired') }]"
              />
            </template>

            <!-- UPI -->
            <template v-else-if="form.channelType === 'UPI'">
              <van-field
                v-model.trim="form.accountName"
                :label="t('bankCards.holderNameLabel')"
                :placeholder="t('bankCards.holderNamePlaceholder')"
                clearable
                :rules="[{ required: true, message: t('bankCards.holderNamePlaceholder') }]"
              />
              <van-field
                v-model.trim="form.walletAccount"
                :label="t('bankCards.upiVpaLabel')"
                :placeholder="t('bankCards.upiVpaPlaceholder')"
                clearable
                :rules="[{ required: true, message: t('bankCards.errInvalidUpi') }]"
              />
              <van-field
                v-model.trim="form.ifscCode"
                :label="t('bankCards.ifscLabel')"
                :placeholder="t('bankCards.ifscPlaceholder')"
                maxlength="11"
                clearable
              />
            </template>

            <!-- GCASH / PAYMAYA -->
            <template v-else-if="form.channelType === 'GCASH' || form.channelType === 'PAYMAYA'">
              <van-field
                v-model.trim="form.accountName"
                :label="t('bankCards.holderNameLabel')"
                :placeholder="t('bankCards.holderNamePlaceholder')"
                clearable
                :rules="[{ required: true, message: t('bankCards.holderNamePlaceholder') }]"
              />
              <van-field
                v-model.trim="form.walletAccount"
                :label="t('bankCards.phMobileLabel')"
                :placeholder="t('bankCards.phMobilePlaceholder')"
                clearable
                :rules="[{ required: true, message: t('bankCards.errInvalidPhMobile') }]"
              />
            </template>

            <!-- USDT_TRC20 -->
            <template v-else>
              <van-cell :title="t('bankCards.chainNetworkLabel')" center>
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
                :label="t('bankCards.walletAliasLabel')"
                :placeholder="t('bankCards.walletAliasPlaceholder')"
                clearable
                :rules="[{ required: true, message: t('bankCards.walletAliasPlaceholder') }]"
              />
              <van-field
                v-model.trim="form.walletAccount"
                :label="t('bankCards.usdtAddressLabel')"
                :placeholder="form.network === 'ERC20' ? t('bankCards.erc20Placeholder') : t('bankCards.trc20Placeholder')"
                clearable
                :rules="[{ required: true, message: form.network === 'ERC20' ? t('bankCards.errInvalidErc20') : t('bankCards.errInvalidTrc20') }]"
              />
            </template>

            <van-cell :title="t('bankCards.setDefaultLabel')">
              <template #right-icon>
                <van-switch v-model="form.isDefault" size="20" />
              </template>
            </van-cell>
          </van-cell-group>

          <div v-if="inlineErrorText" class="inline-error-tip">{{ inlineErrorText }}</div>

          <div class="popup-actions">
            <van-button
              round
              block
              type="primary"
              native-type="submit"
              :loading="submitting"
              :disabled="submitting"
              :loading-text="t('bankCards.binding')"
            >
              {{ t('bankCards.confirmBindBtn') }}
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
import type { BankCardItem, CreateBankCardReq } from '@/api/types';
import { usePublicConfig } from '@/shared/config/publicConfig';
import { useI18n } from '@/shared/i18n';
import { maskCardNo } from '@/shared/utils/format';
import {
  type PixKeyType,
  validateLocalPayAccount,
} from '@/shared/utils/localPayValidator';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

type ChannelKey = 'BANK_CARD' | 'PIX' | 'UPI' | 'GCASH' | 'PAYMAYA' | 'USDT_TRC20';

const { features } = usePublicConfig();
const { t } = useI18n();

const ALL_CHANNEL_OPTIONS: Array<{ value: ChannelKey; label: string }> = [
  { value: 'BANK_CARD', label: 'Bank Card' },
  { value: 'PIX', label: 'PIX' },
  { value: 'UPI', label: 'UPI' },
  { value: 'GCASH', label: 'GCash' },
  { value: 'PAYMAYA', label: 'PayMaya' },
  { value: 'USDT_TRC20', label: 'USDT' },
];

const accountTypeOptions = computed(() => {
  const enabled = features.value.enabledWithdrawTypes;
  const list = ALL_CHANNEL_OPTIONS.map((opt) => ({
    value: opt.value,
    label: opt.value === 'BANK_CARD' ? t('bankCards.typeBank') : opt.value === 'USDT_TRC20' ? t('bankCards.typeUsdt') : opt.label,
  }));
  if (!Array.isArray(enabled) || enabled.length === 0) return list;
  const filtered = list.filter((opt) => enabled.includes(opt.value));
  return filtered.length > 0 ? filtered : list;
});

const PIX_KEY_TYPES: PixKeyType[] = ['CPF', 'EMAIL', 'PHONE', 'RANDOM'];
const USDT_NETWORKS = ['TRC20', 'ERC20'] as const;
const COMMON_BANKS = [
  'ICBC',
  'CCB',
  'ABC',
  'CMB',
  'BOC',
  'Bocom',
] as const;

const router = useRouter();
const authStore = useAuthStore();

const cards = ref<BankCardItem[]>([]);
const loading = ref(false);
const showPopup = ref(false);
const submitting = ref(false);
const inlineErrorText = ref('');

const form = reactive({
  channelType: 'BANK_CARD' as ChannelKey,
  pixKeyType: 'CPF' as PixKeyType,
  taxId: '',
  walletAccount: '',
  network: 'TRC20',
  bankName: '',
  accountName: '',
  cardNo: '',
  ifscCode: '',
  isDefault: true,
});

const pixKeyPlaceholder = computed(() => {
  if (form.pixKeyType === 'CPF') return t('bankCards.cpfPlaceholder');
  if (form.pixKeyType === 'EMAIL') return 'example@email.com';
  if (form.pixKeyType === 'PHONE') return '+5511999999999';
  return 'UUID (xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx)';
});

function isDefaultCard(card: BankCardItem): boolean {
  return card.isDefault === 1 || card.isDefault === true;
}

function isUsdtCard(card: BankCardItem): boolean {
  const type = (card.accountType || '').toUpperCase();
  return type === 'USDT' || type === 'USDT_TRC20';
}

function resolveCardTagType(card: BankCardItem): 'primary' | 'success' | 'warning' {
  const type = (card.accountType || 'BANK').toUpperCase();
  if (type === 'USDT' || type === 'USDT_TRC20') return 'success';
  if (['EWALLET', 'PIX', 'UPI', 'GCASH', 'PAYMAYA'].includes(type)) return 'warning';
  return 'primary';
}

function resolveCardTypeLabel(card: BankCardItem): string {
  const type = (card.accountType || 'BANK').toUpperCase();
  if (type === 'USDT' || type === 'USDT_TRC20') return 'USDT';
  if (type === 'PIX') return 'PIX';
  if (type === 'UPI') return 'UPI';
  if (type === 'GCASH') return 'GCash';
  if (type === 'PAYMAYA') return 'PayMaya';
  if (type === 'EWALLET') return t('bankCards.typeEwallet');
  return t('bankCards.typeBank');
}

function resetFormFields(channelType: ChannelKey): void {
  form.channelType = channelType;
  form.pixKeyType = 'CPF';
  form.taxId = '';
  form.walletAccount = '';
  form.network = channelType === 'USDT_TRC20' ? 'TRC20' : '';
  form.bankName = '';
  form.accountName = '';
  form.cardNo = '';
  form.ifscCode = '';
  inlineErrorText.value = '';
}

function switchChannelType(channelType: ChannelKey): void {
  if (form.channelType === channelType) return;
  resetFormFields(channelType);
}

function openPopup(): void {
  const allowed = accountTypeOptions.value;
  if (allowed.length > 0 && !allowed.some((opt) => opt.value === form.channelType)) {
    resetFormFields(allowed[0].value);
  }
  inlineErrorText.value = '';
  showPopup.value = true;
}

function buildCreatePayload(): CreateBankCardReq {
  const isDefault = form.isDefault ? 1 : 0;
  if (form.channelType === 'USDT_TRC20') {
    const network = form.network || 'TRC20';
    const addr = form.walletAccount.trim();
    return {
      accountType: 'USDT_TRC20',
      network,
      bankName: form.bankName.trim(),
      accountName: form.bankName.trim(),
      cardNo: addr,
      walletAccount: addr,
      isDefault,
    };
  }
  if (form.channelType === 'PIX') {
    const account = form.walletAccount.trim();
    return {
      accountType: 'PIX',
      network: 'PIX',
      bankName: 'PIX',
      accountName: form.accountName.trim(),
      cardNo: account,
      walletAccount: account,
      pixKeyType: form.pixKeyType,
      taxId: form.taxId.replace(/\D/g, ''),
      isDefault,
    };
  }
  if (form.channelType === 'UPI') {
    const vpa = form.walletAccount.trim();
    return {
      accountType: 'UPI',
      network: 'UPI',
      bankName: 'UPI',
      accountName: form.accountName.trim(),
      cardNo: vpa,
      walletAccount: vpa,
      ifscCode: form.ifscCode.trim().toUpperCase() || undefined,
      isDefault,
    };
  }
  if (form.channelType === 'GCASH' || form.channelType === 'PAYMAYA') {
    const mobile = form.walletAccount.trim();
    const label = form.channelType === 'GCASH' ? 'GCash' : 'PayMaya';
    return {
      accountType: form.channelType,
      network: form.channelType,
      bankName: label,
      accountName: form.accountName.trim(),
      cardNo: mobile,
      walletAccount: mobile,
      isDefault,
    };
  }
  const cardNo = form.cardNo.replace(/\s+/g, '');
  return {
    accountType: 'BANK_CARD',
    bankName: form.bankName.trim(),
    accountName: form.accountName.trim(),
    cardNo,
    walletAccount: cardNo,
    ifscCode: form.ifscCode.trim() || undefined,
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
    const message = error instanceof ApiError ? error.message : t('bankCards.loadFailed');
    showToast(message);
  } finally {
    loading.value = false;
  }
}

async function handleCreateCard(): Promise<void> {
  if (submitting.value) return;
  inlineErrorText.value = '';

  const validation = validateLocalPayAccount({
    channelType: form.channelType,
    cardNo: form.cardNo,
    walletAccount: form.walletAccount,
    pixKeyType: form.pixKeyType,
    taxId: form.taxId,
    ifscCode: form.ifscCode,
    network: form.network,
  });
  if (!validation.valid) {
    inlineErrorText.value = validation.errorKey ? t(validation.errorKey) : t('bankCards.bindFailed');
    showToast(inlineErrorText.value);
    return;
  }

  submitting.value = true;
  try {
    await financeApi.createBankCard(buildCreatePayload());
    showSuccessToast(t('bankCards.bindSuccess'));
    showPopup.value = false;
    resetFormFields(accountTypeOptions.value[0]?.value || 'BANK_CARD');
    await fetchCards();
  } catch (error) {
    const message = error instanceof ApiError ? error.message : t('bankCards.bindFailed');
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
  background: var(--surface-accent-soft);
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
  font-size: 12px;
  font-weight: 500;
  cursor: pointer;
  transition: all 0.2s ease;
}

.type-tab-btn.active {
  border-color: var(--gold-primary);
  background: var(--surface-accent-soft);
  color: var(--gold-light);
  font-weight: 600;
}

.network-switch {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 6px;
}

.net-btn {
  padding: 4px 10px;
  border-radius: 999px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-elevated);
  color: var(--text-secondary);
  font-size: 11px;
  cursor: pointer;
}

.net-btn.active {
  border-color: var(--gold-primary);
  background: var(--surface-accent-strong);
  color: var(--gold-light);
  font-weight: 600;
}

.bank-card__no {
  font-size: 17px;
  font-weight: 600;
  letter-spacing: 0.8px;
  color: var(--text-primary);
  margin-bottom: 10px;
  word-break: break-all;
}

.bank-card__bottom {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 6px;
  font-size: 12px;
  color: var(--text-secondary);
}

.bank-card__extra {
  margin-top: 6px;
  padding-top: 6px;
  border-top: 1px dashed var(--border-subtle);
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
  font-size: 11px;
  color: var(--text-muted);
}

.add-btn {
  margin-top: 6px;
  color: var(--gold-light);
  border-color: var(--border-gold);
  background: var(--surface-accent-soft);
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
  background: var(--surface-accent-strong);
  color: var(--gold-light);
  font-weight: 600;
}

.inline-error-tip {
  margin-top: 10px;
  padding: 8px 12px;
  border-radius: 8px;
  background: rgba(229, 83, 83, 0.12);
  border: 1px solid rgba(229, 83, 83, 0.35);
  color: var(--status-danger);
  font-size: 12px;
}

.popup-actions :deep(.van-button--primary) {
  color: var(--text-on-primary);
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
