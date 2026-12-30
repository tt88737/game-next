<template>
  <div class="safe-page">
    <van-nav-bar
      title="黑金保险箱"
      left-arrow
      right-text="刷新"
      fixed
      placeholder
      @click-left="router.back()"
      @click-right="refreshAll"
    />

    <div class="page-body">
      <section class="safe-hero gold-card">
        <div class="hero-top">
          <div>
            <div class="hero-label">保险箱总资产</div>
            <div class="hero-amount mono-num gold-text">
              {{ currencySymbol }} {{ formatMoney(safeInfo?.safeBalance) }}
            </div>
          </div>
          <van-tag type="warning" plain round>
            日利率 {{ formatDailyRate(safeInfo?.dailyRate || safeDailyRate) }}
          </van-tag>
        </div>

        <div class="hero-metrics">
          <div class="metric-item">
            <div class="metric-label">主钱包可用余额</div>
            <div class="metric-value mono-num">
              {{ currencySymbol }} {{ formatMoney(safeInfo?.walletBalance) }}
            </div>
          </div>
          <div class="metric-divider" />
          <div class="metric-item">
            <div class="metric-label">最低转入门槛</div>
            <div class="metric-value mono-num">
              {{ currencySymbol }} {{ formatMoney(minTransferIn) }}
            </div>
          </div>
        </div>
      </section>

      <section class="transfer-card gold-card">
        <div class="mode-switch">
          <button
            type="button"
            class="mode-btn"
            :class="{ 'is-active': transferMode === 'in' }"
            @click="switchMode('in')"
          >
            转入保险箱
          </button>
          <button
            type="button"
            class="mode-btn"
            :class="{ 'is-active': transferMode === 'out' }"
            @click="switchMode('out')"
          >
            转出至主钱包
          </button>
        </div>

        <van-field
          v-model="amountInput"
          type="number"
          label="操作金额"
          :placeholder="transferMode === 'in' ? `最低转入 ${currencySymbol} ${formatMoney(minTransferIn)}` : '请输入转出金额'"
          clearable
          class="amount-field"
        >
          <template #button>
            <van-button size="mini" plain type="primary" @click="fillMaxAmount">
              全部
            </van-button>
          </template>
        </van-field>

        <div class="quick-amounts">
          <button
            v-for="preset in ['50', '100', '500', '1000']"
            :key="preset"
            type="button"
            class="preset-pill mono-num"
            @click="amountInput = preset"
          >
            {{ currencySymbol }}{{ preset }}
          </button>
        </div>

        <div class="submit-wrap">
          <van-button
            round
            block
            type="primary"
            :loading="submitting"
            :disabled="submitting"
            :loading-text="transferMode === 'in' ? '转入处理中...' : '转出处理中...'"
            @click="handleTransfer"
          >
            {{ transferMode === 'in' ? '确认转入保险箱' : '确认转出至主钱包' }}
          </van-button>
        </div>

        <div class="safe-rule-tip">
          转入资金每日按保险箱余额计息（向下取整保留 2 位），日结利息自动派发至主钱包并计 1x 打码。
        </div>
      </section>

      <section class="records-section">
        <div class="section-head">
          <span class="section-title">保险箱流水明细</span>
          <span class="section-sub">共 {{ totalRecords }} 笔</span>
        </div>

        <div v-if="loadingRecords && records.length === 0" class="loading-box">
          <van-loading size="22px" color="#d4af37">加载保险箱流水...</van-loading>
        </div>

        <van-empty
          v-else-if="records.length === 0"
          description="暂无保险箱转入转出或结息记录"
          image-size="64"
        />

        <div v-else class="record-list">
          <div v-for="item in records" :key="item.id || item.bizNo" class="record-card gold-card">
            <div class="record-top">
              <span class="record-type">{{ formatBizType(item.recordType) }}</span>
              <span
                class="record-amount mono-num"
                :class="isOutflow(item.recordType) ? 'is-out' : 'is-in'"
              >
                {{ isOutflow(item.recordType) ? '-' : '+' }}{{ currencySymbol }} {{ formatMoney(item.amount) }}
              </span>
            </div>
            <div class="record-mid mono-num">
              <span>单号：{{ item.bizNo }}</span>
              <span>余额：{{ currencySymbol }} {{ formatMoney(item.balanceAfter) }}</span>
            </div>
            <div class="record-time">{{ formatDateTime(item.createTime) }}</div>
          </div>

          <div v-if="hasMore" class="load-more-wrap">
            <van-button
              size="small"
              round
              plain
              type="primary"
              :loading="loadingRecords"
              @click="loadMoreRecords"
            >
              加载更多流水
            </van-button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { currencySymbol } from '@/shared/utils/currency';
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { safeApi } from '@/api/safe';
import type { SafeInfo, SafeRecordItem } from '@/api/types';
import { usePublicConfig } from '@/shared/config/publicConfig';
import {
  compareMoney,
  formatMoney,
  isPositiveMoney,
  normalizeSubmitAmount,
  toDecimal,
} from '@/shared/utils/decimal';
import { formatBizType, formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

const router = useRouter();
const authStore = useAuthStore();
const { safeDailyRate, refreshPublicConfig } = usePublicConfig();

const safeInfo = ref<SafeInfo | null>(null);
const loadingInfo = ref(false);

const transferMode = ref<'in' | 'out'>('in');
const amountInput = ref('');
const submitting = ref(false);

const records = ref<SafeRecordItem[]>([]);
const loadingRecords = ref(false);
const pageNo = ref(1);
const pageSize = 15;
const totalRecords = ref(0);

const minTransferIn = computed(() => '10.00');
const hasMore = computed(() => records.value.length < totalRecords.value);

function formatDailyRate(rate?: string | null): string {
  const dec = toDecimal(rate || safeDailyRate.value);
  return `${dec.mul(100).toFixed(2)}% / 日`;
}

function isOutflow(bizType: string): boolean {
  const upper = (bizType || '').toUpperCase();
  return upper.includes('OUT');
}

function switchMode(mode: 'in' | 'out'): void {
  transferMode.value = mode;
  amountInput.value = '';
}

function fillMaxAmount(): void {
  if (!safeInfo.value) return;
  const maxVal = transferMode.value === 'in' ? safeInfo.value.walletBalance : safeInfo.value.safeBalance;
  amountInput.value = toDecimal(maxVal).toFixed(2);
}

async function fetchInfo(): Promise<void> {
  if (loadingInfo.value) return;
  loadingInfo.value = true;
  const epoch = authStore.sessionEpoch;
  try {
    const data = await safeApi.getInfo();
    if (epoch !== authStore.sessionEpoch) return;
    safeInfo.value = data;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载保险箱信息失败');
  } finally {
    loadingInfo.value = false;
  }
}

async function fetchRecords(reset = true): Promise<void> {
  if (loadingRecords.value) return;
  loadingRecords.value = true;
  const targetPage = reset ? 1 : pageNo.value + 1;
  const epoch = authStore.sessionEpoch;
  try {
    const res = await safeApi.getRecords({ pageNo: targetPage, pageSize });
    if (epoch !== authStore.sessionEpoch) return;
    pageNo.value = targetPage;
    totalRecords.value = res.total ?? 0;
    records.value = reset ? (res.records ?? []) : [...records.value, ...(res.records ?? [])];
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载保险箱流水失败');
  } finally {
    loadingRecords.value = false;
  }
}

function loadMoreRecords(): void {
  void fetchRecords(false);
}

async function handleTransfer(): Promise<void> {
  if (submitting.value) return;
  if (!isPositiveMoney(amountInput.value)) {
    showToast('请输入有效的操作金额');
    return;
  }

  const normalized = normalizeSubmitAmount(amountInput.value);

  if (transferMode.value === 'in') {
    if (compareMoney(normalized, minTransferIn.value) < 0) {
      showToast(`转入金额不能低于 ${currencySymbol.value} ${formatMoney(minTransferIn.value)}`);
      return;
    }
    if (safeInfo.value && compareMoney(normalized, safeInfo.value.walletBalance) > 0) {
      showToast('主钱包可用余额不足');
      return;
    }
  } else {
    if (safeInfo.value && compareMoney(normalized, safeInfo.value.safeBalance) > 0) {
      showToast('保险箱余额不足');
      return;
    }
  }

  submitting.value = true;
  try {
    if (transferMode.value === 'in') {
      await safeApi.transferIn({ amount: normalized });
      showSuccessToast(`已转入保险箱 ${currencySymbol.value} ${formatMoney(normalized)}`);
    } else {
      await safeApi.transferOut({ amount: normalized });
      showSuccessToast(`已转出至主钱包 ${currencySymbol.value} ${formatMoney(normalized)}`);
    }
    amountInput.value = '';
    await Promise.all([fetchInfo(), fetchRecords(true)]);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '资金划转失败');
  } finally {
    submitting.value = false;
  }
}

function refreshAll(): void {
  void Promise.all([fetchInfo(), fetchRecords(true), refreshPublicConfig(true)]);
}

onMounted(() => {
  refreshAll();
});
</script>

<style scoped>
.page-body {
  padding: 14px 16px 28px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.safe-hero {
  background: var(--gold-card-gradient);
}

.hero-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 10px;
}

.hero-label {
  font-size: 12px;
  color: var(--text-secondary);
}

.hero-amount {
  margin-top: 6px;
  font-size: 28px;
  font-weight: 700;
}

.hero-metrics {
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid var(--border-subtle);
  display: flex;
  align-items: center;
}

.metric-item {
  flex: 1;
}

.metric-divider {
  width: 1px;
  height: 28px;
  background: var(--border-subtle);
  margin: 0 12px;
}

.metric-label {
  font-size: 11px;
  color: var(--text-muted);
}

.metric-value {
  margin-top: 3px;
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
}

.mode-switch {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 8px;
  padding: 4px;
  border-radius: 12px;
  background: var(--bg-elevated);
  margin-bottom: 12px;
}

.mode-btn {
  padding: 8px 10px;
  border-radius: 9px;
  border: none;
  background: transparent;
  color: var(--text-secondary);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.mode-btn.is-active {
  background: var(--gold-gradient);
  color: #161106;
}

.amount-field {
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  margin-bottom: 10px;
}

.quick-amounts {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
  margin-bottom: 14px;
}

.preset-pill {
  padding: 6px 0;
  border-radius: 8px;
  border: 1px solid var(--border-gold);
  background: rgba(212, 175, 55, 0.08);
  color: var(--gold-light);
  font-size: 12px;
  cursor: pointer;
}

.submit-wrap {
  margin-bottom: 10px;
}

.safe-rule-tip {
  font-size: 11px;
  color: var(--text-muted);
  line-height: 1.5;
}

.section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.section-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--gold-light);
}

.section-sub {
  font-size: 11px;
  color: var(--text-muted);
}

.loading-box {
  padding: 32px 0;
  display: flex;
  justify-content: center;
}

.record-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.record-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.record-type {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}

.record-amount {
  font-size: 14px;
  font-weight: 700;
}

.record-amount.is-in {
  color: var(--status-success);
}

.record-amount.is-out {
  color: var(--status-danger);
}

.record-mid {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 11px;
  color: var(--text-secondary);
}

.record-time {
  margin-top: 4px;
  font-size: 11px;
  color: var(--text-muted);
}

.load-more-wrap {
  padding-top: 4px;
  display: flex;
  justify-content: center;
}
</style>
