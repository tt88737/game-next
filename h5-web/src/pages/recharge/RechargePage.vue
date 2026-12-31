<template>
  <div class="recharge-page">
    <van-nav-bar :title="t('recharge.navTitle')" fixed placeholder />

    <van-pull-refresh v-model="refreshing" @refresh="onPullRefresh">
      <div class="page-body">
        <app-skeleton v-if="initialLoading" variant="finance" :rows="3" />
        <template v-else>
          <div class="balance-strip gold-card">
        <span class="balance-strip__label">{{ t('recharge.availableBalance') }}</span>
        <span class="balance-strip__value mono-num gold-text">
          {{ currencySymbol }} {{ formatMoney(wallet?.balance) }}
        </span>
      </div>

      <div class="gold-card form-card">
        <div v-if="showFirstLossBackBanner" class="first-loss-banner">
          <div class="first-loss-banner__head">
            <span class="first-loss-banner__pill">
              <van-icon name="shield-o" />
              {{ t('recharge.firstLossBackTag') }}
            </span>
            <span class="first-loss-banner__title">
              {{
                t('recharge.firstLossBackBadge', {
                  rate: firstLossRatePercent,
                  symbol: currencySymbol,
                  max: formatMoney(firstLossBack.maxAmount),
                })
              }}
            </span>
          </div>
          <div class="first-loss-banner__sub">
            {{
              t('recharge.firstLossBackSub', {
                symbol: currencySymbol,
                minRecharge: formatMoney(firstLossBack.minRecharge),
                minLoss: formatMoney(firstLossBack.minLoss),
                turnover: firstLossTurnoverText,
              })
            }}
          </div>
        </div>

        <div class="card-title">{{ t('recharge.selectChannel') }}</div>
        <div class="channel-grid">
          <button
            v-for="ch in channels"
            :key="ch.id"
            type="button"
            class="channel-btn tap-press"
            :class="{ active: selectedChannelCode === ch.channelCode }"
            @click="pickChannel(ch)"
          >
            <span class="channel-btn__name">{{ ch.channelName }}</span>
            <span v-if="getChannelBadgeText(ch)" class="channel-btn__bonus">
              {{ getChannelBadgeText(ch) }}
            </span>
          </button>
        </div>

        <div v-if="activeChannel" class="channel-info">
          <div v-if="activeChannel.accountName" class="channel-info__row">
            <span class="channel-info__label">{{ t('recharge.accountName') }}</span>
            <div class="channel-info__value-wrap">
              <span class="channel-info__value">{{ activeChannel.accountName }}</span>
              <button
                type="button"
                class="copy-btn tap-press"
                @click="copyText(activeChannel.accountName, t('recharge.accountName'))"
              >
                {{ t('common.copy') }}
              </button>
            </div>
          </div>
          <div v-if="activeChannel.accountNo" class="channel-info__row">
            <span class="channel-info__label">{{ t('recharge.accountNo') }}</span>
            <div class="channel-info__value-wrap">
              <span class="channel-info__value mono-num">{{ activeChannel.accountNo }}</span>
              <button
                type="button"
                class="copy-btn tap-press"
                @click="copyText(activeChannel.accountNo, t('recharge.accountNo'))"
              >
                {{ t('common.copy') }}
              </button>
            </div>
          </div>
          <div v-if="limitText" class="channel-info__row">
            <span class="channel-info__label">{{ t('recharge.singleLimit') }}</span>
            <span class="channel-info__value mono-num gold-text">{{ limitText }}</span>
          </div>
          <div v-if="hasBonus(activeChannel.bonusRate)" class="channel-info__row">
            <span class="channel-info__label">{{ t('recharge.baseBonus') }}</span>
            <span class="channel-info__value gold-text">
              {{ t('recharge.bonusTag', { rate: formatBonusRate(activeChannel.bonusRate) }) }}
            </span>
          </div>
          <div v-if="activeBonusTiers.length > 0" class="bonus-tiers-box">
            <div class="bonus-tiers-head">{{ t('recharge.bonusTiersHead') }}</div>
            <div class="bonus-tiers-list">
              <button
                v-for="tier in activeBonusTiers"
                :key="tier.minAmount"
                type="button"
                class="bonus-tier-pill tap-press"
                :class="{ 'is-hit': matchedBonusTier?.minAmount === tier.minAmount }"
                @click="pickPreset(String(tier.minAmount))"
              >
                {{ t('recharge.bonusTierPill', { symbol: currencySymbol, amount: tier.minAmount, rate: formatBonusRate(tier.bonusRate) }) }}
              </button>
            </div>
          </div>
          <div v-if="activeChannel.remark" class="channel-info__remark">
            {{ activeChannel.remark }}
          </div>
        </div>

        <div class="card-title" style="margin-top: 16px">{{ t('recharge.amountTitle', { code: currencyCode }) }}</div>
        <div class="preset-grid">
          <button
            v-for="preset in presetAmounts"
            :key="preset"
            type="button"
            class="preset-btn mono-num tap-press"
            :class="{ active: amountInput === preset }"
            @click="pickPreset(preset)"
          >
            {{ currencySymbol }}{{ preset }}
          </button>
        </div>

        <van-cell-group inset class="input-group">
          <van-field
            v-model.trim="amountInput"
            type="number"
            :label="t('recharge.amountLabel')"
            :placeholder="t('recharge.amountPlaceholder')"
            clearable
          />
          <van-field
            v-model.trim="remarkInput"
            :label="t('recharge.remarkLabel')"
            :placeholder="t('recharge.remarkPlaceholder')"
            maxlength="60"
            clearable
          />
        </van-cell-group>

        <div v-if="isPositiveMoney(amountInput) && effectiveBonusRate > 0" class="bonus-estimate-tip">
          <van-icon name="gift-o" />
          <span>
            {{ t('recharge.estimatedBonusPrefix') }}
            <strong class="mono-num gold-text">{{ currencySymbol }} {{ estimatedBonusAmount }}</strong>
            （{{ formatBonusRate(effectiveBonusRate) }}%）
            <template v-if="nextBonusTierHint"> · {{ nextBonusTierHint }}</template>
          </span>
        </div>
        <div v-else-if="nextBonusTierHint" class="bonus-estimate-tip is-hint">
          <van-icon name="info-o" />
          <span>{{ nextBonusTierHint }}</span>
        </div>

        <div v-if="isUsdtChannel && currencyCode !== 'USDT' && isPositiveMoney(amountInput)" class="usdt-estimate-tip">
          <van-icon name="exchange" />
          <div class="usdt-estimate-body">
            <span>
              {{ t('recharge.estimatedUsdtPrefix') }}
              <strong class="mono-num gold-text">{{ estimatedUsdtAmount }} USDT</strong>
            </span>
            <span class="usdt-rate-hint">
              {{ t('recharge.usdtRateHint', { symbol: currencySymbol, rate: activeUsdtRate }) }}
              <template v-if="formattedRateUpdatedAt">
                · {{ t('recharge.rateUpdatedAt', { time: formattedRateUpdatedAt, tz: siteTzBadge }) }}
              </template>
            </span>
          </div>
        </div>

        <van-button
          round
          block
          type="primary"
          class="submit-btn"
          :loading="submitting"
          :disabled="submitting"
          :loading-text="t('recharge.submitting')"
          @click="handleSubmit"
        >
          {{ t('recharge.submitBtn') }}
        </van-button>
      </div>

      <!-- 付款收银台卡片（提交后常驻展示，含 15 分钟倒计时与自助补单直达） -->
      <div
        v-if="activeCashierOrder"
        ref="cashierCardRef"
        class="gold-card cashier-inline-card"
      >
        <div class="cashier-inline__head">
          <div class="cashier-inline__title-wrap">
            <span class="cashier-badge">{{ t('recharge.pendingPay') }}</span>
            <span class="cashier-inline__title gold-text">{{ t('recharge.cashierTitle') }}</span>
          </div>
          <div class="cashier-countdown mono-num">
            <van-icon name="clock-o" />
            <span>{{ countdownText }}</span>
          </div>
        </div>

        <div class="cashier-inline__amount-box">
          <div class="cashier-amount-main">
            <span class="mono-num gold-text">{{ currencySymbol }} {{ formatMoney(activeCashierOrder.amount) }}</span>
            <button
              type="button"
              class="copy-btn tap-press"
              @click="copyText(normalizeSubmitAmount(activeCashierOrder.amount), t('recharge.amountLabel'))"
            >
              {{ t('recharge.copyAmount') }}
            </button>
          </div>
          <div v-if="isOrderUsdt(activeCashierOrder) && currencyCode !== 'USDT'" class="cashier-amount-usdt mono-num">
            ≈ {{ calcUsdtAmount(activeCashierOrder.amount) }} USDT（{{ t('recharge.exactTransferHint') }}）
          </div>
        </div>

        <div class="channel-info" style="margin-top: 10px">
          <div class="channel-info__row">
            <span class="channel-info__label">{{ t('recharge.orderNo') }}</span>
            <div class="channel-info__value-wrap">
              <span class="channel-info__value mono-num">{{ activeCashierOrder.orderNo }}</span>
              <button
                type="button"
                class="copy-btn tap-press"
                @click="copyText(activeCashierOrder.orderNo, t('recharge.orderNo'))"
              >
                {{ t('common.copy') }}
              </button>
            </div>
          </div>
          <div class="channel-info__row">
            <span class="channel-info__label">{{ t('recharge.payChannel') }}</span>
            <span class="channel-info__value">{{ activeCashierOrder.channelName }}</span>
          </div>
          <div v-if="activeChannel?.accountName" class="channel-info__row">
            <span class="channel-info__label">{{ t('recharge.accountName') }}</span>
            <div class="channel-info__value-wrap">
              <span class="channel-info__value">{{ activeChannel.accountName }}</span>
              <button
                type="button"
                class="copy-btn tap-press"
                @click="copyText(activeChannel.accountName, t('recharge.accountName'))"
              >
                {{ t('common.copy') }}
              </button>
            </div>
          </div>
          <div v-if="activeChannel?.accountNo" class="channel-info__row">
            <span class="channel-info__label">{{ t('recharge.accountNoAddr') }}</span>
            <div class="channel-info__value-wrap">
              <span class="channel-info__value mono-num">{{ activeChannel.accountNo }}</span>
              <button
                type="button"
                class="copy-btn tap-press"
                @click="copyText(activeChannel.accountNo, t('recharge.accountNo'))"
              >
                {{ t('common.copy') }}
              </button>
            </div>
          </div>
        </div>

        <div v-if="activeCashierOrder.payUrl" class="cashier-inline__pay-actions">
          <van-button round block size="small" type="primary" @click="openPayUrl(activeCashierOrder.payUrl)">
            {{ t('recharge.goThirdCashier') }}
          </van-button>
        </div>

        <button
          type="button"
          class="cashier-replenish-link tap-press"
          @click="goSelfService(activeCashierOrder)"
        >
          <span>{{ t('recharge.selfServiceLink') }}</span>
          <van-icon name="arrow" />
        </button>
      </div>

      <div class="records-section">
        <div class="records-head">
          <h3 class="records-title">{{ t('recharge.recordsTitle') }}</h3>
          <button type="button" class="mini-refresh" :disabled="loadingList" @click="refreshOrders">
            {{ t('common.refresh') }}
          </button>
        </div>

        <van-empty
          v-if="!loadingList && orders.length === 0"
          :description="t('recharge.emptyRecords')"
        />

        <div v-else class="order-list">
          <div v-for="item in orders" :key="item.id" class="order-card gold-card">
            <div class="order-card__top">
              <span class="order-amount mono-num gold-text">+{{ currencySymbol }} {{ formatMoney(item.amount) }}</span>
              <order-status-tag :status="item.status" kind="recharge" />
            </div>
            <div class="order-card__meta">
              <span>{{ t('recharge.channelPrefix') }}{{ item.channelName }}</span>
              <span>{{ formatDateTime(item.createTime) }}</span>
            </div>
            <div class="order-card__no mono-num">{{ t('recharge.orderNoPrefix') }}{{ item.orderNo }}</div>
            <div v-if="item.remark" class="order-card__remark">{{ t('recharge.remarkPrefix') }}{{ item.remark }}</div>
            <div v-if="item.status === 0" class="order-card__actions">
              <van-button
                v-if="item.payUrl"
                size="mini"
                type="primary"
                round
                @click="openCashierPopup(item)"
              >
                {{ t('recharge.goCashierBtn') }}
              </van-button>
              <van-button
                size="mini"
                plain
                type="warning"
                round
                @click="goSelfService(item)"
              >
                {{ t('recharge.selfServiceBtn') }}
              </van-button>
            </div>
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
              {{ t('common.loadMore') }}
            </van-button>
          </div>
        </div>
      </div>
        </template>
      </div>
    </van-pull-refresh>

    <!-- 在线收银台弹窗 -->
    <van-popup
      v-model:show="cashierVisible"
      position="bottom"
      round
      closeable
      :style="{ maxHeight: '75vh' }"
    >
      <div v-if="cashierOrder" class="cashier-popup">
        <div class="cashier-popup__title gold-text">{{ t('recharge.onlineCashier') }}</div>
        <div class="cashier-popup__amount mono-num gold-text">
          {{ currencySymbol }} {{ formatMoney(cashierOrder.amount) }}
        </div>
        <div class="cashier-popup__meta">
          <div class="cashier-row">
            <span>{{ t('recharge.orderNo') }}</span>
            <span class="mono-num">{{ cashierOrder.orderNo }}</span>
          </div>
          <div class="cashier-row">
            <span>{{ t('recharge.payChannel') }}</span>
            <span>{{ cashierOrder.channelName }}</span>
          </div>
          <div v-if="cashierOrder.expireTime" class="cashier-row">
            <span>{{ t('recharge.expireTime') }}</span>
            <span class="mono-num">{{ formatDateTime(cashierOrder.expireTime) }}</span>
          </div>
        </div>
        <div class="cashier-popup__tip">
          {{ t('recharge.cashierPopupTip') }}
        </div>
        <div class="cashier-popup__actions">
          <van-button round block type="primary" @click="openPayUrl(cashierOrder.payUrl)">
            {{ t('recharge.goCashierNow') }}
          </van-button>
          <van-button
            round
            block
            plain
            type="primary"
            @click="copyText(cashierOrder.payUrl || '', t('recharge.payLinkLabel'))"
          >
            {{ t('recharge.copyPayLink') }}
          </van-button>
          <van-button
            round
            block
            plain
            type="warning"
            @click="goSelfService(cashierOrder)"
          >
            {{ t('recharge.selfServiceLink') }}
          </van-button>
        </div>
      </div>
    </van-popup>
  </div>
</template>

<script setup lang="ts">
import {
  currencyCode,
  currencySymbol,
  quickRechargeAmounts,
  usdtExchangeRate,
  usdtRateUpdatedAt,
} from '@/shared/utils/currency';
import { computed, nextTick, onMounted, onUnmounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { activityApi } from '@/api/activity';
import { financeApi } from '@/api/finance';
import type { H5PayChannelItem, RechargeOrderItem, WalletInfo } from '@/api/types';
import { usePublicConfig } from '@/shared/config/publicConfig';
import { useI18n } from '@/shared/i18n';
import { hapticLight, hapticSuccess } from '@/shared/native/capacitorBridge';
import AppSkeleton from '@/shared/ui/AppSkeleton.vue';
import OrderStatusTag from '@/shared/ui/OrderStatusTag.vue';
import { formatDateTimeInSiteTz, getTimezoneBadge, parseUtcDate } from '@/shared/utils/datetime';
import {
  compareMoney,
  formatMoney,
  isPositiveMoney,
  normalizeSubmitAmount,
  toDecimal,
} from '@/shared/utils/decimal';
import { formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { openExternalUrl } from '@/utils/externalUrl';
import { ApiError } from '@/utils/http';

const { t } = useI18n();
const authStore = useAuthStore();
const router = useRouter();
const { firstLossBack, refreshPublicConfig } = usePublicConfig();
const firstRechargeAmount = ref<string | null>(null);
const hasApprovedOrder = computed(() => orders.value.some((item) => item.status === 1));
const hasFirstRecharged = computed(() => {
  if (firstRechargeAmount.value !== null && toDecimal(firstRechargeAmount.value).gt(0)) {
    return true;
  }
  return hasApprovedOrder.value;
});
const showFirstLossBackBanner = computed(
  () => firstLossBack.value.enabled && !hasFirstRecharged.value,
);
const firstLossRatePercent = computed(() => {
  const raw = toDecimal(firstLossBack.value.rate);
  if (raw.lte(0)) return '0';
  return raw.lte(1)
    ? raw.mul(100).toDecimalPlaces(2).toString()
    : raw.toDecimalPlaces(2).toString();
});
const firstLossTurnoverText = computed(() => {
  const raw = toDecimal(firstLossBack.value.turnoverMultiplier);
  return raw.gt(0) ? raw.toDecimalPlaces(2).toString() : '1';
});
const activeUsdtRate = computed(() => {
  const rate = toDecimal(usdtExchangeRate.value);
  return rate.gt(0) ? usdtExchangeRate.value : '7.25';
});
const formattedRateUpdatedAt = computed(() =>
  usdtRateUpdatedAt.value ? formatDateTimeInSiteTz(usdtRateUpdatedAt.value) : '',
);
const siteTzBadge = computed(() => getTimezoneBadge());

const DEFAULT_CHANNELS = computed<H5PayChannelItem[]>(() => [
  {
    id: 'default-bank',
    channelCode: 'BANK_TRANSFER',
    channelName: t('recharge.defaultBankChannel'),
    channelType: 'BANK',
    accountName: '',
    accountNo: '',
    minAmount: '10',
    maxAmount: '50000',
    bonusRate: '0',
    sortOrder: 1,
  },
  {
    id: 'default-usdt',
    channelCode: 'USDT_TRC20',
    channelName: 'USDT-TRC20',
    channelType: 'USDT',
    accountName: '',
    accountNo: '',
    minAmount: '10',
    maxAmount: '50000',
    bonusRate: '0',
    sortOrder: 2,
  },
  {
    id: 'default-fast',
    channelCode: 'ONLINE_FAST',
    channelName: t('recharge.defaultFastChannel'),
    channelType: 'FAST',
    accountName: '',
    accountNo: '',
    minAmount: '10',
    maxAmount: '50000',
    bonusRate: '0',
    sortOrder: 3,
  },
]);

const presetAmounts = computed(() => quickRechargeAmounts.value.map(String));

const channels = ref<H5PayChannelItem[]>(DEFAULT_CHANNELS.value);
const selectedChannelCode = ref(DEFAULT_CHANNELS.value[0].channelCode);
const amountInput = ref('100');
const remarkInput = ref('');
const submitting = ref(false);
const cashierVisible = ref(false);
const cashierOrder = ref<RechargeOrderItem | null>(null);

const wallet = ref<WalletInfo | null>(null);
const orders = ref<RechargeOrderItem[]>([]);
const pageNo = ref(1);
const pageSize = 10;
const total = ref(0);
const loadingList = ref(false);
const initialLoading = ref(true);
const refreshing = ref(false);

const activeChannel = computed(
  () =>
    channels.value.find((item) => item.channelCode === selectedChannelCode.value) ??
    channels.value[0] ??
    null,
);

const isUsdtChannel = computed(() => {
  const ch = activeChannel.value;
  if (!ch) return false;
  const hay = `${ch.channelType || ''} ${ch.channelCode || ''} ${ch.channelName || ''} ${ch.currency || ''}`.toUpperCase();
  return hay.includes('USDT');
});

function calcUsdtAmount(fiatAmount: string | number | undefined): string {
  const dec = toDecimal(fiatAmount);
  const rate = toDecimal(activeUsdtRate.value);
  if (dec.lte(0) || rate.lte(0)) return '0.00';
  return dec.div(rate).toDecimalPlaces(2).toFixed(2);
}

const estimatedUsdtAmount = computed(() => calcUsdtAmount(amountInput.value));

function isOrderUsdt(order: RechargeOrderItem): boolean {
  return (order.channelName || '').toUpperCase().includes('USDT');
}

const activeCashierOrder = ref<RechargeOrderItem | null>(null);
const cashierCardRef = ref<HTMLElement | null>(null);
const remainingSeconds = ref(0);
let countdownTimer: ReturnType<typeof setInterval> | null = null;

function stopCountdown(): void {
  if (countdownTimer !== null) {
    clearInterval(countdownTimer);
    countdownTimer = null;
  }
}

function startCashierCountdown(order: RechargeOrderItem): void {
  stopCountdown();
  const expireMs = order.expireTime ? (parseUtcDate(order.expireTime)?.getTime() ?? NaN) : NaN;
  const fallbackMs = Date.now() + 15 * 60 * 1000;
  const targetMs = Number.isFinite(expireMs) && expireMs > Date.now() ? expireMs : fallbackMs;
  const update = (): void => {
    const diff = Math.max(0, Math.floor((targetMs - Date.now()) / 1000));
    remainingSeconds.value = diff;
    if (diff <= 0) stopCountdown();
  };
  update();
  countdownTimer = setInterval(update, 1000);
}

const countdownText = computed(() => {
  const sec = remainingSeconds.value;
  if (sec <= 0) return t('recharge.expired');
  const mm = String(Math.floor(sec / 60)).padStart(2, '0');
  const ss = String(sec % 60).padStart(2, '0');
  return `${mm}:${ss}`;
});

function goSelfService(order: RechargeOrderItem): void {
  void hapticLight();
  cashierVisible.value = false;
  void router.push({
    path: '/self-service',
    query: {
      orderNo: order.orderNo,
      amount: normalizeSubmitAmount(order.amount),
      channel: order.channelName,
    },
  });
}

const limitText = computed(() => {
  const ch = activeChannel.value;
  if (!ch) return '';
  const hasMin = toDecimal(ch.minAmount).gt(0);
  const hasMax = toDecimal(ch.maxAmount).gt(0);
  if (hasMin && hasMax) {
    return `${currencySymbol.value} ${formatMoney(ch.minAmount)} ~ ${currencySymbol.value} ${formatMoney(ch.maxAmount)}`;
  }
  if (hasMin) {
    return t('recharge.minLimitText', { symbol: currencySymbol.value, amount: formatMoney(ch.minAmount) });
  }
  if (hasMax) {
    return t('recharge.maxLimitText', { symbol: currencySymbol.value, amount: formatMoney(ch.maxAmount) });
  }
  return '';
});

const hasMore = computed(() => orders.value.length < total.value);

function hasBonus(rate: string | number | undefined): boolean {
  return toDecimal(rate).gt(0);
}

function formatBonusRate(rate: string | number | undefined): string {
  return toDecimal(rate).mul(100).toDecimalPlaces(2).toString();
}

interface BonusTier {
  minAmount: number;
  bonusRate: number;
}

function parseBonusTiers(json?: string): BonusTier[] {
  if (!json || typeof json !== 'string') return [];
  try {
    const parsed = JSON.parse(json);
    if (!Array.isArray(parsed)) return [];
    return parsed
      .map((item) => ({
        minAmount: Number(item?.minAmount ?? 0),
        bonusRate: Number(item?.bonusRate ?? 0),
      }))
      .filter(
        (item) =>
          Number.isFinite(item.minAmount) &&
          item.minAmount > 0 &&
          Number.isFinite(item.bonusRate) &&
          item.bonusRate > 0,
      )
      .sort((a, b) => a.minAmount - b.minAmount);
  } catch {
    return [];
  }
}

function getChannelBadgeText(ch: H5PayChannelItem): string {
  const tiers = parseBonusTiers(ch.bonusTiersJson);
  if (tiers.length > 0) {
    const maxRate = Math.max(...tiers.map((item) => item.bonusRate));
    return t('recharge.maxBonusTag', { rate: formatBonusRate(maxRate) });
  }
  if (hasBonus(ch.bonusRate)) {
    return t('recharge.bonusTag', { rate: formatBonusRate(ch.bonusRate) });
  }
  return '';
}

const activeBonusTiers = computed<BonusTier[]>(() => {
  return parseBonusTiers(activeChannel.value?.bonusTiersJson);
});

const numericAmount = computed(() => {
  const n = Number(amountInput.value);
  return Number.isFinite(n) && n > 0 ? n : 0;
});

const matchedBonusTier = computed<BonusTier | null>(() => {
  if (numericAmount.value <= 0 || activeBonusTiers.value.length === 0) return null;
  let matched: BonusTier | null = null;
  for (const tier of activeBonusTiers.value) {
    if (numericAmount.value >= tier.minAmount) {
      matched = tier;
    }
  }
  return matched;
});

const effectiveBonusRate = computed(() => {
  if (matchedBonusTier.value) {
    return matchedBonusTier.value.bonusRate;
  }
  const base = Number(activeChannel.value?.bonusRate ?? 0);
  return Number.isFinite(base) && base > 0 ? base : 0;
});

const estimatedBonusAmount = computed(() => {
  if (numericAmount.value <= 0 || effectiveBonusRate.value <= 0) return '0.00';
  return toDecimal(numericAmount.value).mul(effectiveBonusRate.value).toFixed(2);
});

const nextBonusTierHint = computed(() => {
  if (activeBonusTiers.value.length === 0) return '';
  const next = activeBonusTiers.value.find((t) => numericAmount.value < t.minAmount);
  if (!next) return '';
  const gap = toDecimal(next.minAmount).minus(numericAmount.value).toFixed(2);
  return t('recharge.nextBonusTierHint', {
    symbol: currencySymbol.value,
    gap,
    rate: formatBonusRate(next.bonusRate),
  });
});

function pickChannel(channel: H5PayChannelItem): void {
  void hapticLight();
  selectedChannelCode.value = channel.channelCode;
}

function pickPreset(preset: string): void {
  void hapticLight();
  amountInput.value = preset;
}

async function copyText(value: string | undefined, label: string): Promise<void> {
  if (!value) return;
  void hapticLight();
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(value);
    } else {
      const textarea = document.createElement('textarea');
      textarea.value = value;
      textarea.style.position = 'fixed';
      textarea.style.opacity = '0';
      document.body.appendChild(textarea);
      textarea.select();
      document.execCommand('copy');
      document.body.removeChild(textarea);
    }
    showToast(t('recharge.copiedLabel', { label }));
  } catch {
    showToast(t('recharge.manualCopyLabel', { label, value }));
  }
}

async function fetchPayChannels(): Promise<void> {
  const epochSnapshot = authStore.sessionEpoch;
  try {
    const list = await financeApi.fetchPayChannels();
    if (epochSnapshot !== authStore.sessionEpoch) return;
    const resolved =
      Array.isArray(list) && list.length > 0
        ? [...list].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))
        : DEFAULT_CHANNELS.value;
    channels.value = resolved;
    const exists = resolved.some((item) => item.channelCode === selectedChannelCode.value);
    if (!exists) {
      selectedChannelCode.value = resolved[0].channelCode;
    }
  } catch {
    if (epochSnapshot !== authStore.sessionEpoch) return;
    if (channels.value.length === 0) {
      channels.value = DEFAULT_CHANNELS.value;
      selectedChannelCode.value = DEFAULT_CHANNELS.value[0].channelCode;
    }
  }
}

async function fetchWallet(): Promise<void> {
  const epochSnapshot = authStore.sessionEpoch;
  const data = await financeApi.getWallet();
  if (epochSnapshot !== authStore.sessionEpoch) return;
  wallet.value = data;
}

async function fetchOrders(targetPage: number, append: boolean): Promise<void> {
  if (loadingList.value) return;
  loadingList.value = true;
  const epochSnapshot = authStore.sessionEpoch;

  try {
    const res = await financeApi.getRechargePage({
      pageNo: targetPage,
      pageSize,
    });
    if (epochSnapshot !== authStore.sessionEpoch) return;
    pageNo.value = res.pageNo;
    total.value = res.total;
    orders.value = append ? [...orders.value, ...res.records] : res.records;
  } catch (error) {
    const message = error instanceof ApiError ? error.message : t('recharge.loadRecordsFail');
    showToast(message);
  } finally {
    loadingList.value = false;
  }
}

async function refreshOrders(): Promise<void> {
  await Promise.all([fetchWallet(), fetchOrders(1, false)]);
}

async function fetchFirstRechargeStatus(): Promise<void> {
  const epochSnapshot = authStore.sessionEpoch;
  try {
    const info = await activityApi.getFirstRechargeInfo();
    if (epochSnapshot !== authStore.sessionEpoch) return;
    firstRechargeAmount.value = String(info?.firstRechargeAmount ?? '0');
  } catch {
    // 接口异常时回退为根据当前订单列表判断是否已首充
  }
}

async function refreshPageData(): Promise<void> {
  await Promise.all([
    refreshPublicConfig(),
    fetchWallet(),
    fetchPayChannels(),
    fetchOrders(1, false),
    fetchFirstRechargeStatus(),
  ]);
}

async function loadMore(): Promise<void> {
  if (!hasMore.value || loadingList.value) return;
  await fetchOrders(pageNo.value + 1, true);
}

function openCashierPopup(order: RechargeOrderItem): void {
  if (!order.payUrl) return;
  void hapticLight();
  cashierOrder.value = order;
  cashierVisible.value = true;
}

async function openPayUrl(url?: string | null): Promise<void> {
  const target = (url || '').trim();
  if (!target) return;
  void hapticLight();
  await openExternalUrl(target);
}

async function handleSubmit(): Promise<void> {
  if (submitting.value) return;

  if (!isPositiveMoney(amountInput.value)) {
    showToast(t('recharge.invalidAmount'));
    return;
  }

  const channel = activeChannel.value;
  if (!channel) {
    showToast(t('recharge.selectChannelFirst'));
    return;
  }

  if (toDecimal(channel.minAmount).gt(0) && compareMoney(amountInput.value, channel.minAmount) < 0) {
    showToast(t('recharge.belowMinError', { symbol: currencySymbol.value, amount: formatMoney(channel.minAmount) }));
    return;
  }
  if (toDecimal(channel.maxAmount).gt(0) && compareMoney(amountInput.value, channel.maxAmount) > 0) {
    showToast(t('recharge.aboveMaxError', { symbol: currencySymbol.value, amount: formatMoney(channel.maxAmount) }));
    return;
  }

  submitting.value = true;
  try {
    const rawId = String(channel.id ?? '');
    const validChannelId = rawId && !rawId.startsWith('default-') ? channel.id : undefined;
    const createdOrder = await financeApi.createRecharge({
      amount: normalizeSubmitAmount(amountInput.value),
      channelId: validChannelId,
      channelCode: channel.channelCode,
      channelName: channel.channelName,
      remark: remarkInput.value || undefined,
    });
    void hapticSuccess();
    remarkInput.value = '';
    if (createdOrder) {
      activeCashierOrder.value = createdOrder;
      startCashierCountdown(createdOrder);
      await nextTick();
      cashierCardRef.value?.scrollIntoView({ behavior: 'smooth', block: 'center' });
    }
    if (createdOrder?.payUrl) {
      showSuccessToast(t('recharge.orderCreatedPayUrl'));
      openCashierPopup(createdOrder);
    } else {
      showSuccessToast(t('recharge.orderCreatedTransfer'));
    }
    await refreshOrders();
  } catch (error) {
    const message = error instanceof ApiError ? error.message : t('recharge.orderCreateFail');
    showToast(message);
  } finally {
    submitting.value = false;
  }
}

async function onPullRefresh(): Promise<void> {
  void hapticLight();
  try {
    await refreshPageData();
  } finally {
    refreshing.value = false;
  }
}

onMounted(async () => {
  try {
    await refreshPageData();
  } finally {
    initialLoading.value = false;
  }
});

onUnmounted(() => {
  stopCountdown();
});
</script>

<style scoped>
.page-body {
  padding: 14px 16px calc(var(--tabbar-height) + 24px);
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.usdt-estimate-tip {
  margin-top: 10px;
  padding: 8px 12px;
  border-radius: 8px;
  background: rgba(46, 189, 133, 0.1);
  border: 1px solid rgba(46, 189, 133, 0.28);
  color: var(--status-success);
  font-size: 12px;
  display: flex;
  align-items: flex-start;
  gap: 6px;
}

.usdt-estimate-body {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.usdt-rate-hint {
  font-size: 11px;
  color: var(--text-secondary);
}

.cashier-inline-card {
  border-color: var(--border-gold);
  background: var(--gold-card-gradient);
}

.cashier-inline__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.cashier-inline__title-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
}

.cashier-badge {
  padding: 2px 8px;
  border-radius: 999px;
  background: rgba(234, 179, 8, 0.18);
  border: 1px solid rgba(234, 179, 8, 0.45);
  color: var(--status-warning);
  font-size: 11px;
  font-weight: 600;
}

.cashier-inline__title {
  font-size: 15px;
  font-weight: 700;
}

.cashier-countdown {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 9px;
  border-radius: 999px;
  background: rgba(229, 83, 83, 0.16);
  color: var(--status-danger);
  font-size: 12px;
  font-weight: 600;
}

.cashier-inline__amount-box {
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-gold);
}

.cashier-amount-main {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 22px;
  font-weight: 700;
}

.cashier-amount-usdt {
  margin-top: 4px;
  font-size: 12px;
  color: var(--status-success);
}

.cashier-inline__pay-actions {
  margin-top: 12px;
}

.cashier-replenish-link {
  margin-top: 12px;
  width: 100%;
  padding: 10px 12px;
  border-radius: 10px;
  border: 1px dashed rgba(212, 175, 55, 0.45);
  background: rgba(212, 175, 55, 0.08);
  color: var(--gold-light);
  font-size: 12px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: space-between;
  cursor: pointer;
}

.balance-strip {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 16px;
}

.balance-strip__label {
  font-size: 13px;
  color: var(--text-secondary);
}

.balance-strip__value {
  font-size: 18px;
  font-weight: 700;
}

.form-card {
  padding: 16px;
}

.first-loss-banner {
  margin-bottom: 14px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--surface-accent-soft);
  border: 1px solid var(--border-gold);
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.first-loss-banner__head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}

.first-loss-banner__pill {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 2px 7px;
  border-radius: 999px;
  background: var(--gold-gradient);
  color: var(--text-on-primary);
  font-size: 11px;
  font-weight: 700;
  flex-shrink: 0;
}

.first-loss-banner__title {
  font-size: 12px;
  font-weight: 700;
  color: var(--gold-light);
  line-height: 1.35;
}

.first-loss-banner__sub {
  font-size: 11px;
  color: var(--text-secondary);
  line-height: 1.4;
}

.card-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--gold-light);
  margin-bottom: 10px;
}

.channel-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}

.channel-btn,
.preset-btn {
  padding: 8px 6px;
  border-radius: 8px;
  border: 1px solid var(--border-subtle);
  background: var(--bg-elevated);
  color: var(--text-secondary);
  font-size: 12px;
  cursor: pointer;
}

.channel-btn {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  min-height: 44px;
}

.channel-btn__name {
  line-height: 1.25;
  word-break: break-word;
}

.channel-btn__bonus {
  display: inline-block;
  padding: 1px 6px;
  border-radius: 999px;
  font-size: 10px;
  line-height: 1.3;
  color: var(--gold-light);
  background: rgba(212, 175, 55, 0.18);
  border: 1px solid rgba(212, 175, 55, 0.4);
}

.channel-btn.active,
.preset-btn.active {
  border-color: var(--gold-primary);
  background: rgba(212, 175, 55, 0.16);
  color: var(--gold-light);
  font-weight: 600;
}

.channel-info {
  margin-top: 12px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.channel-info__row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 12px;
}

.channel-info__label {
  color: var(--text-secondary);
  flex-shrink: 0;
}

.channel-info__value-wrap {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.channel-info__value {
  color: var(--text-primary);
  font-weight: 500;
  word-break: break-all;
  text-align: right;
}

.copy-btn {
  flex-shrink: 0;
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid var(--border-gold);
  background: rgba(212, 175, 55, 0.12);
  color: var(--gold-light);
  font-size: 11px;
  cursor: pointer;
}

.channel-info__remark {
  padding-top: 4px;
  border-top: 1px dashed var(--border-subtle);
  font-size: 11px;
  line-height: 1.45;
  color: var(--text-muted);
  word-break: break-word;
}

.preset-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
  margin-bottom: 12px;
}

.input-group {
  margin: 0 !important;
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid var(--border-subtle);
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

.order-card__actions {
  margin-top: 8px;
  display: flex;
  justify-content: flex-end;
}

.cashier-popup {
  padding: 20px 18px 26px;
}

.cashier-popup__title {
  font-size: 16px;
  font-weight: 700;
  text-align: center;
  margin-bottom: 10px;
}

.cashier-popup__amount {
  font-size: 26px;
  font-weight: 700;
  text-align: center;
  margin-bottom: 14px;
}

.cashier-popup__meta {
  padding: 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  display: flex;
  flex-direction: column;
  gap: 8px;
  margin-bottom: 12px;
}

.cashier-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: var(--text-secondary);
}

.cashier-popup__tip {
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-muted);
  margin-bottom: 16px;
}

.cashier-popup__actions {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.bonus-tiers-box {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px dashed rgba(212, 175, 55, 0.22);
}

.bonus-tiers-head {
  font-size: 11px;
  color: var(--text-muted);
  margin-bottom: 6px;
}

.bonus-tiers-list {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}

.bonus-tier-pill {
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  color: var(--gold-light);
  background: var(--surface-accent-soft);
  border: 1px solid var(--border-gold);
  cursor: pointer;
}

.bonus-tier-pill.is-hit {
  background: var(--gold-gradient);
  color: var(--text-on-primary);
  border-color: var(--gold-primary);
}

.bonus-estimate-tip {
  margin-top: 10px;
  padding: 8px 12px;
  border-radius: 8px;
  background: var(--surface-accent-soft);
  border: 1px solid var(--border-gold);
  color: var(--gold-light);
  font-size: 12px;
  display: flex;
  align-items: center;
  gap: 6px;
}

.bonus-estimate-tip.is-hint {
  background: var(--surface-tint);
  border-color: var(--border-subtle);
  color: var(--text-secondary);
}
</style>
