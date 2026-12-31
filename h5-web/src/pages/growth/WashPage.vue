<template>
  <div class="wash-page">
    <van-nav-bar
      :title="t('wash.navTitle')"
      left-arrow
      :right-text="t('common.refresh')"
      fixed
      placeholder
      @click-left="router.back()"
      @click-right="fetchWashInfo"
    />

    <div class="page-body">
      <div v-if="loading && !washInfo" class="loading-box">
        <van-loading size="24px" color="var(--gold-primary)">{{ t('wash.loading') }}</van-loading>
      </div>

      <template v-else>
        <section class="wash-hero gold-card">
          <div class="hero-header">
            <span class="hero-label">{{ t('wash.estimatedTitle') }}</span>
            <van-tag type="warning" plain round>
              {{ t('wash.vipRateBadge', { level: washInfo?.vipLevel ?? 0, rate: formatRate(washInfo?.washRate) }) }}
            </van-tag>
          </div>

          <div class="hero-amount mono-num gold-text">
            {{ currencySymbol }} {{ formatMoney(washInfo?.estimatedWashAmount) }}
          </div>

          <div class="hero-metrics">
            <div class="metric-item">
              <div class="metric-label">{{ t('wash.pendingBetLabel') }}</div>
              <div class="metric-value mono-num">
                {{ currencySymbol }} {{ formatMoney(washInfo?.pendingBetAmount) }}
              </div>
            </div>
            <div class="metric-divider" />
            <div class="metric-item">
              <div class="metric-label">{{ t('wash.minThresholdLabel') }}</div>
              <div class="metric-value mono-num">
                {{ currencySymbol }} {{ formatMoney(minClaimThreshold) }}
              </div>
            </div>
          </div>

          <div class="claim-btn-wrap">
            <van-button
              round
              block
              type="primary"
              :loading="claiming"
              :disabled="claiming || loading || !isReachThreshold"
              :loading-text="t('wash.claimingText')"
              @click="handleClaimWash"
            >
              {{
                isReachThreshold
                  ? t('wash.claimNowBtn')
                  : t('wash.belowThresholdBtn', { symbol: currencySymbol, amount: formatMoney(minClaimThreshold) })
              }}
            </van-button>
          </div>

          <div v-if="!isReachThreshold" class="threshold-progress-box">
            <div class="threshold-progress-head">
              <span>{{ t('wash.progressLabel', { symbol: currencySymbol, amount: formatMoney(minClaimThreshold) }) }}</span>
              <span class="mono-num gold-text">
                {{ t('wash.progressGap', { pct: thresholdProgress, symbol: currencySymbol, gap: remainingToThreshold }) }}
              </span>
            </div>
            <van-progress
              :percentage="thresholdProgress"
              stroke-width="8"
              color="var(--gold-gradient)"
              track-color="var(--surface-tint)"
              :show-pivot="false"
            />
            <van-button
              size="small"
              round
              plain
              type="warning"
              block
              class="go-bet-btn"
              @click="router.push('/home')"
            >
              {{ t('wash.goBetBtn') }}
            </van-button>
          </div>

          <div class="threshold-tip" :class="{ 'is-ready': isReachThreshold }">
            <template v-if="isReachThreshold">
              {{ t('wash.readyTip', { amount: formatMoney(minClaimThreshold) }) }}
            </template>
            <template v-else>
              {{ t('wash.notReadyTip', { amount: formatMoney(minClaimThreshold) }) }}
            </template>
          </div>
        </section>

        <!-- VIP 0 ~ VIP 10 洗码率阶梯对比表 -->
        <section class="vip-tier-card gold-card">
          <div class="section-head">
            <span class="section-title">VIP 0 ~ VIP 10 洗码率阶梯对比</span>
            <span class="section-sub">当前等级：VIP {{ currentVipLevel }}</span>
          </div>
          <div class="vip-tier-table">
            <div class="vip-tier-row is-header">
              <span>VIP 等级</span>
              <span>洗码比例</span>
              <span>状态</span>
            </div>
            <div
              v-for="tier in vipWashTiers"
              :key="tier.level"
              class="vip-tier-row"
              :class="{ 'is-current': tier.level === currentVipLevel }"
            >
              <span class="mono-num">
                VIP {{ tier.level }}
                <van-tag v-if="tier.level === currentVipLevel" type="warning" round size="medium">
                  当前
                </van-tag>
              </span>
              <span class="mono-num gold-text">{{ tier.rateText }}</span>
              <span class="tier-status">
                {{ tier.level === currentVipLevel ? '生效中' : tier.level < currentVipLevel ? '已超越' : '待晋级' }}
              </span>
            </div>
          </div>
        </section>

        <section class="rules-card gold-card">
          <div class="rules-title">洗码返水规则说明</div>
          <ul class="rules-list">
            <li>自研彩票与三方游戏有效投注结算后，系统自动按当前 VIP 洗码率累计至会员洗码池。</li>
            <li>VIP 0 ~ VIP 10 对应洗码比例范围为 <span class="mono-num">0.10% ~ 1.00%</span>，等级越高返水越多。</li>
            <li>洗码池最低领取门槛为 <span class="mono-num">{{ currencySymbol }} 1.00</span>，手动点击「一键洗码」后清零洗码池。</li>
            <li>洗码返水实时入账主钱包，并同步增加 <span class="mono-num">1x</span> 有效打码量。</li>
          </ul>
        </section>

        <!-- 洗码记录 -->
        <section class="records-card gold-card">
          <div class="section-head">
            <span class="section-title">{{ t('wash.recordsTitle') }}</span>
            <span class="section-sub">{{ t('wash.recordsSub') }}</span>
          </div>

          <div v-if="loadingRecords && washRecords.length === 0" class="records-loading">
            <van-loading size="20px" color="#d4af37">{{ t('wash.recordsLoading') }}</van-loading>
          </div>

          <van-empty
            v-else-if="washRecords.length === 0"
            :description="t('wash.recordsEmpty')"
            image-size="56"
          />

          <div v-else class="record-list">
            <div
              v-for="(rec, idx) in washRecords"
              :key="String(rec.id ?? rec.orderNo ?? idx)"
              class="record-item"
            >
              <div class="record-item__top">
                <div class="record-title">
                  <van-tag type="warning" plain round>VIP{{ rec.vipLevel ?? 0 }}</van-tag>
                  <span class="mono-num">{{ rec.orderNo || `#${rec.id}` }}</span>
                </div>
                <span class="record-amount mono-num gold-text">
                  +{{ currencySymbol }} {{ formatMoney(rec.washAmount ?? rec.amount ?? 0) }}
                </span>
              </div>
              <div class="record-item__metrics mono-num">
                <span>{{ t('wash.betAmountLabel') }}: {{ currencySymbol }} {{ formatMoney(rec.betAmount) }}</span>
                <span>{{ t('wash.rateLabel') }}: {{ formatRate(rec.washRate) }}</span>
              </div>
              <div class="record-item__time">
                {{ formatDateTime(rec.createTime || rec.createdAt) }}
              </div>
            </div>

            <div v-if="hasMoreRecords" class="load-more-wrap">
              <van-button
                size="small"
                plain
                type="primary"
                round
                :loading="loadingRecords"
                @click="loadMoreRecords"
              >
                {{ t('common.loadMore') }}
              </van-button>
            </div>
          </div>
        </section>
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import { currencySymbol } from '@/shared/utils/currency';
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showSuccessToast, showToast } from 'vant';
import { growthApi } from '@/api/growth';
import type { WashInfo, WashRecordItem } from '@/api/types';
import { useI18n } from '@/shared/i18n';
import { compareMoney, formatMoney, toDecimal } from '@/shared/utils/decimal';
import { formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

const router = useRouter();
const authStore = useAuthStore();
const { t } = useI18n();

const washInfo = ref<WashInfo | null>(null);
const loading = ref(false);
const claiming = ref(false);

const washRecords = ref<WashRecordItem[]>([]);
const recordPage = ref(1);
const recordPageSize = 10;
const recordTotal = ref(0);
const loadingRecords = ref(false);
const hasMoreRecords = computed(() => washRecords.value.length < recordTotal.value);

const minClaimThreshold = computed(() => washInfo.value?.minClaimAmount || '1.00');
const currentVipLevel = computed(() => {
  const raw = Number(washInfo.value?.vipLevel ?? 0);
  return Number.isFinite(raw) ? raw : 0;
});

const DEFAULT_VIP_WASH_TIERS: Array<{ level: number; rateText: string }> = [
  { level: 0, rateText: '0.10%' },
  { level: 1, rateText: '0.20%' },
  { level: 2, rateText: '0.25%' },
  { level: 3, rateText: '0.30%' },
  { level: 4, rateText: '0.40%' },
  { level: 5, rateText: '0.50%' },
  { level: 6, rateText: '0.60%' },
  { level: 7, rateText: '0.70%' },
  { level: 8, rateText: '0.80%' },
  { level: 9, rateText: '0.90%' },
  { level: 10, rateText: '1.00%' },
];

const vipWashTiers = ref<Array<{ level: number; rateText: string }>>(DEFAULT_VIP_WASH_TIERS);

const isReachThreshold = computed(() => {
  if (!washInfo.value) return false;
  if (typeof washInfo.value.canClaim === 'boolean') {
    return washInfo.value.canClaim;
  }
  return compareMoney(washInfo.value.estimatedWashAmount, minClaimThreshold.value) >= 0;
});

const thresholdProgress = computed(() => {
  const est = toDecimal(washInfo.value?.estimatedWashAmount ?? 0);
  const min = toDecimal(minClaimThreshold.value);
  if (min.lte(0)) return 100;
  const pct = est.div(min).mul(100).toNumber();
  return Math.max(0, Math.min(100, Math.round(pct)));
});

const remainingToThreshold = computed(() => {
  const est = toDecimal(washInfo.value?.estimatedWashAmount ?? 0);
  const min = toDecimal(minClaimThreshold.value);
  const diff = min.minus(est);
  return diff.gt(0) ? diff.toFixed(2) : '0.00';
});

function formatRate(rate?: string | number): string {
  if (rate === undefined || rate === null || rate === '') return '0.00%';
  const raw = String(rate).trim();
  if (raw.endsWith('%')) return raw;
  const dec = toDecimal(raw);
  if (dec.gt(0) && dec.lt(0.05)) {
    return `${dec.mul(100).toFixed(2)}%`;
  }
  return `${dec.toFixed(2)}%`;
}

async function fetchWashInfo(): Promise<void> {
  if (loading.value) return;
  loading.value = true;
  const epochSnapshot = authStore.sessionEpoch;
  try {
    const data = await growthApi.getWashInfo();
    if (epochSnapshot !== authStore.sessionEpoch) return;
    washInfo.value = data;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '加载洗码池信息失败');
  } finally {
    loading.value = false;
  }
}

async function handleClaimWash(): Promise<void> {
  if (claiming.value) return;
  if (!isReachThreshold.value) {
    showToast(`未达到最低洗码门槛 ${currencySymbol.value} ${formatMoney(minClaimThreshold.value)}`);
    return;
  }

  claiming.value = true;
  try {
    const res = await growthApi.claimWash();
    showSuccessToast(`洗码成功，已入账 ${currencySymbol.value} ${formatMoney(res.amount)}`);
    await Promise.all([fetchWashInfo(), fetchWashRecords(1, false)]);
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '洗码领取失败');
  } finally {
    claiming.value = false;
  }
}

async function fetchWashRecords(targetPage: number, append: boolean): Promise<void> {
  if (loadingRecords.value) return;
  loadingRecords.value = true;
  const epochSnapshot = authStore.sessionEpoch;
  try {
    const res = await growthApi.getWashRecords({ page: targetPage, size: recordPageSize });
    if (epochSnapshot !== authStore.sessionEpoch) return;
    if (Array.isArray(res)) {
      washRecords.value = res;
      recordTotal.value = res.length;
      recordPage.value = 1;
    } else {
      const list = res.records ?? res.list ?? res.items ?? [];
      washRecords.value = append ? [...washRecords.value, ...list] : list;
      recordTotal.value = typeof res.total === 'number' ? res.total : list.length;
      recordPage.value = res.page ?? res.pageNo ?? targetPage;
    }
  } catch {
    // 洗码记录加载失败时保持页面主体可用
  } finally {
    loadingRecords.value = false;
  }
}

async function loadMoreRecords(): Promise<void> {
  if (!hasMoreRecords.value || loadingRecords.value) return;
  await fetchWashRecords(recordPage.value + 1, true);
}

async function fetchVipTiers(): Promise<void> {
  try {
    const overview = await growthApi.getVipOverview();
    const list = Array.isArray(overview?.levels) ? overview.levels : [];
    if (list.length > 0) {
      const tierMap = new Map<number, string>(
        DEFAULT_VIP_WASH_TIERS.map((tier) => [tier.level, tier.rateText]),
      );
      for (const item of list) {
        const rawItem = item as {
          levelId?: number | string;
          vipLevel?: number | string;
          level?: number | string;
          washRate?: string | number;
        };
        const lvl = Number(rawItem.levelId ?? rawItem.vipLevel ?? rawItem.level);
        if (Number.isInteger(lvl) && lvl >= 0 && lvl <= 10) {
          tierMap.set(lvl, formatRate(rawItem.washRate));
        }
      }
      vipWashTiers.value = Array.from(tierMap.entries())
        .sort((a, b) => a[0] - b[0])
        .map(([level, rateText]) => ({ level, rateText }));
    }
  } catch {
    // 接口不可用时使用默认 VIP 0~10 洗码率阶梯表
  }
}

onMounted(() => {
  void fetchWashInfo();
  void fetchWashRecords(1, false);
  void fetchVipTiers();
});
</script>

<style scoped>
.page-body {
  padding: 14px 16px 32px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.loading-box {
  display: flex;
  justify-content: center;
  padding: 48px 0;
}

.wash-hero {
  background: var(--gold-card-gradient);
}

.hero-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.hero-label {
  font-size: 13px;
  color: var(--text-secondary);
}

.hero-amount {
  margin: 12px 0 16px;
  font-size: 32px;
  font-weight: 800;
  letter-spacing: 0.5px;
}

.hero-metrics {
  display: flex;
  align-items: center;
  padding: 12px;
  border-radius: 12px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.metric-item {
  flex: 1;
}

.metric-divider {
  width: 1px;
  height: 30px;
  background: var(--border-subtle);
  margin: 0 12px;
}

.metric-label {
  font-size: 11px;
  color: var(--text-muted);
}

.metric-value {
  margin-top: 4px;
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary);
}

.claim-btn-wrap {
  margin-top: 16px;
}

.threshold-tip {
  margin-top: 10px;
  font-size: 11px;
  color: var(--text-muted);
  text-align: center;
  line-height: 1.5;
}

.threshold-tip.is-ready {
  color: var(--status-success);
}

.rules-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--gold-light);
  margin-bottom: 10px;
}

.rules-list {
  margin: 0;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 8px;
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.55;
}

.section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 10px;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--gold-light);
}

.section-sub {
  font-size: 11px;
  color: var(--text-muted);
}

.records-loading {
  display: flex;
  justify-content: center;
  padding: 24px 0;
}

.record-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.record-item {
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.record-item__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.record-title {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 12px;
  color: var(--text-secondary);
}

.record-amount {
  font-size: 15px;
  font-weight: 700;
}

.record-item__metrics {
  margin-top: 6px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  font-size: 11px;
  color: var(--text-secondary);
}

.record-item__time {
  margin-top: 4px;
  font-size: 11px;
  color: var(--text-muted);
}

.load-more-wrap {
  display: flex;
  justify-content: center;
  padding-top: 6px;
}

.threshold-progress-box {
  margin-top: 12px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid rgba(212, 175, 55, 0.22);
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.threshold-progress-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 12px;
  color: var(--text-secondary);
}

.go-bet-btn {
  margin-top: 2px;
}

.vip-tier-table {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.vip-tier-row {
  display: grid;
  grid-template-columns: 1.2fr 1fr 0.8fr;
  align-items: center;
  padding: 8px 10px;
  border-radius: 8px;
  font-size: 12px;
  color: var(--text-secondary);
  background: rgba(255, 255, 255, 0.02);
}

.vip-tier-row.is-header {
  background: transparent;
  color: var(--text-muted);
  font-size: 11px;
  padding: 4px 10px;
}

.vip-tier-row.is-current {
  background: rgba(212, 175, 55, 0.14);
  border: 1px solid rgba(212, 175, 55, 0.45);
  color: var(--text-primary);
  font-weight: 600;
}

.tier-status {
  text-align: right;
  font-size: 11px;
}
</style>
