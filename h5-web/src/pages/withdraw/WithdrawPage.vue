<template>
  <div class="withdraw-page">
    <van-nav-bar
      title="提现中心"
      right-text="收款账户"
      fixed
      placeholder
      @click-right="router.push('/bank-cards')"
    />

    <van-pull-refresh v-model="refreshing" @refresh="onPullRefresh">
      <div class="page-body">
        <app-skeleton v-if="initialLoading" variant="finance" :rows="3" />
        <template v-else>
          <wallet-summary-card :wallet="wallet" :loading="loadingInit" @refresh="refreshAll" />

      <div class="gold-card turnover-card">
        <div class="turnover-head">
          <span class="turnover-title">提现打码量进度</span>
          <span
            class="turnover-badge"
            :class="hasTurnoverBlock ? 'is-pending' : 'is-ready'"
          >
            {{
              hasTurnoverBlock
                ? `剩余打码量 ${currencySymbol}${formatMoney(wallet?.requiredTurnover)} · 暂不可提现`
                : `剩余打码量 ${currencySymbol}0.00 · 已达提现要求`
            }}
          </span>
        </div>
        <van-progress
          :percentage="hasTurnoverBlock ? 35 : 100"
          :show-pivot="false"
          stroke-width="6"
          :color="hasTurnoverBlock ? '#eab308' : '#2ebd85'"
          track-color="rgba(255,255,255,0.08)"
          class="turnover-progress"
        />
        <div class="turnover-desc">
          {{
            hasTurnoverBlock
              ? '打码量即有效投注流水要求，完成剩余有效投注后即可申请提现。'
              : '您当前已完成全部打码量要求，可随时发起提现申请。'
          }}
        </div>
      </div>

      <div class="gold-card form-card">
        <div class="card-head">
          <span class="card-title">选择收款账户</span>
          <button type="button" class="link-btn" @click="router.push('/bank-cards')">
            管理账户 &gt;
          </button>
        </div>

        <div v-if="cards.length === 0" class="no-card-box">
          <span class="no-card-text">尚未绑定收款账户，无法发起提现</span>
          <van-button size="small" round type="primary" @click="router.push('/bank-cards')">
            去绑定账户
          </van-button>
        </div>

        <div v-else class="card-select-list">
          <div
            v-for="card in cards"
            :key="card.id"
            class="card-option tap-press"
            :class="{ active: selectedCardId === card.id }"
            @click="selectCard(card.id)"
          >
            <div class="card-option__main">
              <div class="card-option__title-row">
                <van-tag :type="getWithdrawAccountMeta(card.accountType).tagType" round>
                  {{ getWithdrawAccountMeta(card.accountType).label }}
                </van-tag>
                <span class="bank-title">{{ card.bankName }}</span>
                <van-tag v-if="card.network" plain type="primary" round>
                  {{ card.network }}
                </van-tag>
              </div>
              <span class="card-no mono-num">{{ maskCardNo(card.cardNo) }}</span>
            </div>
            <van-icon
              :name="selectedCardId === card.id ? 'checked' : 'circle'"
              class="check-icon"
            />
          </div>
        </div>

        <van-cell-group inset class="input-group">
          <van-field
            v-model.trim="amountInput"
            type="number"
            label="提现金额"
            :placeholder="`最低提现 ${currencySymbol} ${formatMoney(minWithdrawAmount)}`"
            clearable
          >
            <template #button>
              <van-button size="mini" plain type="primary" @click="fillAllBalance">
                全部
              </van-button>
            </template>
          </van-field>
          <van-field
            v-model.trim="remarkInput"
            label="提现备注"
            placeholder="选填"
            maxlength="60"
            clearable
          />
        </van-cell-group>

        <div v-if="showFeePreview" class="fee-preview-box">
          <div v-if="hasWithdrawFee" class="fee-preview-row">
            <span>手续费</span>
            <span class="mono-num fee-val">
              手续费 {{ currencySymbol }}{{ formatMoney(feePreview.feeAmount) }}（{{ feePreview.feePercentText }}%）
            </span>
          </div>
          <div class="fee-preview-row fee-preview-row--actual">
            <span>预计实际到账</span>
            <strong class="mono-num actual-val">{{ currencySymbol }}{{ formatMoney(feePreview.actualAmount) }}</strong>
          </div>
        </div>

        <div class="withdraw-meta-grid">
          <div class="withdraw-meta-item">
            <span class="meta-label">手续费率</span>
            <span class="meta-val mono-num">{{ withdrawFeeRateText }}</span>
          </div>
          <div class="withdraw-meta-item">
            <span class="meta-label">最低提现</span>
            <span class="meta-val mono-num">{{ currencySymbol }} {{ formatMoney(minWithdrawAmount) }}</span>
          </div>
          <div class="withdraw-meta-item">
            <span class="meta-label">预计到账</span>
            <span class="meta-val">5~15 分钟</span>
          </div>
        </div>

        <van-button
          v-if="cards.length === 0"
          round
          block
          type="primary"
          class="submit-btn"
          @click="router.push('/bank-cards')"
        >
          去绑定收款账户
        </van-button>
        <van-button
          v-else
          round
          block
          type="primary"
          class="submit-btn"
          :loading="submitting"
          :disabled="submitting"
          loading-text="正在提交提现..."
          @click="handleSubmit"
        >
          发起提现申请
        </van-button>
      </div>

      <div class="records-section">
        <div class="records-head">
          <h3 class="records-title">提现记录</h3>
          <button type="button" class="mini-refresh" :disabled="loadingList" @click="refreshAll">
            刷新
          </button>
        </div>

        <van-empty
          v-if="!loadingList && orders.length === 0"
          description="暂无提现记录"
        />

        <div v-else class="order-list">
          <div v-for="item in orders" :key="item.id" class="order-card gold-card">
            <div class="order-card__top">
              <span class="order-amount mono-num">-{{ currencySymbol }} {{ formatMoney(item.amount) }}</span>
              <order-status-tag :status="item.status" kind="withdraw" />
            </div>
            <div class="order-card__meta">
              <span>{{ parseBankSnapshot(item.bankSnapshotJson) }}</span>
              <span>{{ formatDateTime(item.createTime) }}</span>
            </div>
            <div class="order-card__no mono-num">单号：{{ item.orderNo }}</div>
            <div v-if="item.remark" class="order-card__remark">备注：{{ item.remark }}</div>
          </div>

          <div v-if="hasMore" class="load-more-wrap">
            <van-button
              size="small"
              plain
              type="primary"
              round
              :loading="loadingList"
              @click="loadMore"
            >
              加载更多
            </van-button>
          </div>
        </div>
      </div>
        </template>
      </div>
    </van-pull-refresh>
  </div>
</template>

<script setup lang="ts">
import { currencySymbol } from '@/shared/utils/currency';
import { computed, onMounted, ref } from 'vue';
import Decimal from 'decimal.js';
import { useRouter } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { financeApi } from '@/api/finance';
import type { BankCardItem, WalletInfo, WithdrawOrderItem } from '@/api/types';
import { usePublicConfig } from '@/shared/config/publicConfig';
import { hapticLight, hapticSuccess } from '@/shared/native/capacitorBridge';
import AppSkeleton from '@/shared/ui/AppSkeleton.vue';
import OrderStatusTag from '@/shared/ui/OrderStatusTag.vue';
import WalletSummaryCard from '@/shared/ui/WalletSummaryCard.vue';
import {
  compareMoney,
  formatMoney,
  isPositiveMoney,
  normalizeSubmitAmount,
  toDecimal,
} from '@/shared/utils/decimal';
import { formatDateTime, getWithdrawAccountMeta, maskCardNo } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

const router = useRouter();
const authStore = useAuthStore();
const { minWithdrawAmount, withdrawFeeRate, refreshPublicConfig } = usePublicConfig();

const wallet = ref<WalletInfo | null>(null);
const cards = ref<BankCardItem[]>([]);
const selectedCardId = ref<string>('');
const amountInput = ref('');
const remarkInput = ref('');

const loadingInit = ref(false);
const submitting = ref(false);

const orders = ref<WithdrawOrderItem[]>([]);
const pageNo = ref(1);
const pageSize = 10;
const total = ref(0);
const loadingList = ref(false);
const initialLoading = ref(true);
const refreshing = ref(false);

const hasTurnoverBlock = computed(() => isPositiveMoney(wallet.value?.requiredTurnover));
const hasMore = computed(() => orders.value.length < total.value);
const showFeePreview = computed(() => isPositiveMoney(amountInput.value));
const hasWithdrawFee = computed(() => toDecimal(withdrawFeeRate.value).gt(0));
const withdrawFeeRateText = computed(() => {
  const rateDec = toDecimal(withdrawFeeRate.value);
  return rateDec.gt(0) ? `${rateDec.mul(100).toDecimalPlaces(2).toString()}%` : '0% (免手续费)';
});

const feePreview = computed(() => {
  const amountDec = toDecimal(amountInput.value);
  const rateDec = toDecimal(withdrawFeeRate.value);
  const feeDec = rateDec.gt(0)
    ? amountDec.mul(rateDec).toDecimalPlaces(2, Decimal.ROUND_HALF_UP)
    : new Decimal(0);
  const actualDec = Decimal.max(new Decimal(0), amountDec.minus(feeDec));
  const feePercentText = rateDec.mul(100).toDecimalPlaces(2).toString();
  return {
    feeAmount: feeDec.toFixed(2),
    actualAmount: actualDec.toFixed(2),
    feePercentText,
  };
});

function parseBankSnapshot(snapshotJson?: string): string {
  if (!snapshotJson) return '提现账户';
  try {
    const parsed = JSON.parse(snapshotJson) as {
      accountType?: string;
      network?: string;
      bankName?: string;
      cardNo?: string;
    };
    const typeLabel = getWithdrawAccountMeta(parsed.accountType).label;
    const name = parsed.bankName || typeLabel;
    const net = parsed.network ? ` [${parsed.network}]` : '';
    const card = parsed.cardNo ? maskCardNo(parsed.cardNo) : '';
    return card ? `${typeLabel} · ${name}${net} (${card})` : `${typeLabel} · ${name}${net}`;
  } catch {
    return '提现账户';
  }
}

function selectCard(cardId: string): void {
  void hapticLight();
  selectedCardId.value = cardId;
}

function fillAllBalance(): void {
  if (!wallet.value) return;
  void hapticLight();
  amountInput.value = normalizeSubmitAmount(wallet.value.balance);
}

async function fetchOrders(targetPage: number, append: boolean): Promise<void> {
  if (loadingList.value) return;
  loadingList.value = true;
  const epochSnapshot = authStore.sessionEpoch;

  try {
    const res = await financeApi.getWithdrawPage({
      pageNo: targetPage,
      pageSize,
    });
    if (epochSnapshot !== authStore.sessionEpoch) return;
    pageNo.value = res.pageNo;
    total.value = res.total;
    orders.value = append ? [...orders.value, ...res.records] : res.records;
  } catch (error) {
    const message = error instanceof ApiError ? error.message : '加载提现记录失败';
    showToast(message);
  } finally {
    loadingList.value = false;
  }
}

async function refreshAll(): Promise<void> {
  if (loadingInit.value) return;
  loadingInit.value = true;
  const epochSnapshot = authStore.sessionEpoch;

  try {
    const [walletData, cardList] = await Promise.all([
      financeApi.getWallet(),
      financeApi.getBankCards(),
      fetchOrders(1, false),
      refreshPublicConfig(true),
    ]);
    if (epochSnapshot !== authStore.sessionEpoch) return;
    wallet.value = walletData;
    cards.value = cardList;
    if (cardList.length > 0 && !cardList.some((c) => c.id === selectedCardId.value)) {
      const defaultCard = cardList.find((c) => c.isDefault === 1 || c.isDefault === true);
      selectedCardId.value = (defaultCard ?? cardList[0]).id;
    }
  } catch (error) {
    const message = error instanceof ApiError ? error.message : '加载提现信息失败';
    showToast(message);
  } finally {
    loadingInit.value = false;
  }
}

async function loadMore(): Promise<void> {
  if (!hasMore.value || loadingList.value) return;
  await fetchOrders(pageNo.value + 1, true);
}

async function handleSubmit(): Promise<void> {
  if (submitting.value) return;

  if (!selectedCardId.value) {
    showToast('请先选择收款账户');
    return;
  }
  if (!isPositiveMoney(amountInput.value)) {
    showToast('请输入大于 0 的提现金额');
    return;
  }
  if (compareMoney(amountInput.value, minWithdrawAmount.value) < 0) {
    showToast(`最低提现金额为 ${currencySymbol.value} ${formatMoney(minWithdrawAmount.value)}`);
    return;
  }
  if (wallet.value && compareMoney(amountInput.value, wallet.value.balance) > 0) {
    showToast('提现金额不能超过当前可用余额');
    return;
  }

  submitting.value = true;
  try {
    await financeApi.createWithdraw({
      bankCardId: selectedCardId.value,
      amount: normalizeSubmitAmount(amountInput.value),
      remark: remarkInput.value || undefined,
    });
    showSuccessToast('提现申请已提交，资金已冻结等待审核');
    void hapticSuccess();
    amountInput.value = '';
    remarkInput.value = '';
    await refreshAll();
  } catch (error) {
    const message = error instanceof ApiError ? error.message : '提现申请失败';
    showToast(message);
  } finally {
    submitting.value = false;
  }
}

async function onPullRefresh(): Promise<void> {
  void hapticLight();
  try {
    await refreshAll();
  } finally {
    refreshing.value = false;
  }
}

onMounted(async () => {
  try {
    await refreshAll();
  } finally {
    initialLoading.value = false;
  }
});
</script>

<style scoped>
.page-body {
  padding: 14px 16px calc(var(--tabbar-height) + 24px);
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.turnover-card {
  padding: 12px 14px;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.turnover-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  flex-wrap: wrap;
}

.turnover-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--gold-light);
}

.turnover-badge {
  font-size: 11px;
  font-weight: 600;
  padding: 2px 8px;
  border-radius: 999px;
}

.turnover-badge.is-ready {
  background: rgba(46, 189, 133, 0.16);
  color: #2ebd85;
}

.turnover-badge.is-pending {
  background: rgba(234, 179, 8, 0.16);
  color: var(--status-warning);
}

.turnover-desc {
  font-size: 11px;
  color: var(--text-muted);
  line-height: 1.45;
}

.withdraw-meta-grid {
  margin-top: 10px;
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
  padding: 10px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.withdraw-meta-item {
  display: flex;
  flex-direction: column;
  gap: 3px;
  text-align: center;
}

.meta-label {
  font-size: 11px;
  color: var(--text-muted);
}

.meta-val {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-primary);
}

.form-card {
  padding: 16px;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.card-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--gold-light);
}

.link-btn {
  border: none;
  background: transparent;
  color: var(--gold-primary);
  font-size: 12px;
  cursor: pointer;
}

.no-card-box {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  margin-bottom: 12px;
}

.no-card-text {
  font-size: 12px;
  color: var(--text-secondary);
}

.card-select-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
}

.card-option {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  cursor: pointer;
}

.card-option.active {
  border-color: var(--gold-primary);
  background: rgba(212, 175, 55, 0.12);
}

.card-option__main {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.card-option__title-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.fee-preview-box {
  margin-top: 10px;
  padding: 10px 12px;
  border-radius: 10px;
  background: rgba(212, 175, 55, 0.08);
  border: 1px solid var(--border-gold);
  display: flex;
  flex-direction: column;
  gap: 6px;
  font-size: 12px;
  color: var(--text-secondary);
}

.fee-preview-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.fee-val {
  color: var(--status-warning);
}

.fee-preview-row--actual {
  color: var(--text-primary);
}

.actual-val {
  font-size: 14px;
  color: var(--gold-light);
}

.bank-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.card-no {
  font-size: 12px;
  color: var(--text-secondary);
}

.check-icon {
  font-size: 18px;
  color: var(--gold-primary);
}

.input-group {
  margin: 0 !important;
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid var(--border-subtle);
}

.withdraw-limit-tip {
  margin-top: 8px;
  font-size: 11px;
  color: var(--text-muted);
}

.submit-btn {
  margin-top: 16px;
}

.records-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.records-title {
  margin: 0;
  font-size: 15px;
  color: var(--gold-light);
}

.mini-refresh {
  border: 1px solid var(--border-gold);
  background: transparent;
  color: var(--gold-light);
  border-radius: 999px;
  padding: 3px 10px;
  font-size: 12px;
  cursor: pointer;
}

.order-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.order-card {
  padding: 12px 14px;
}

.order-card__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.order-amount {
  font-size: 17px;
  font-weight: 700;
  color: var(--text-primary);
}

.order-card__meta {
  display: flex;
  justify-content: space-between;
  font-size: 12px;
  color: var(--text-secondary);
  margin-bottom: 4px;
}

.order-card__no,
.order-card__remark {
  font-size: 11px;
  color: var(--text-muted);
  word-break: break-all;
}

.load-more-wrap {
  display: flex;
  justify-content: center;
  padding-top: 6px;
}
</style>
