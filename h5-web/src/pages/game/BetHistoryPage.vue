<template>
  <div class="bet-history-page">
    <van-nav-bar
      :title="t('betHistory.navTitle')"
      left-arrow
      :right-text="t('common.refresh')"
      fixed
      placeholder
      @click-left="router.back()"
      @click-right="refreshList"
    />

    <van-tabs
      v-model:active="activeType"
      sticky
      offset-top="46"
      background="var(--bg-card)"
      title-active-color="var(--gold-light)"
      title-inactive-color="var(--text-muted)"
      color="var(--gold-primary)"
      @change="onTabChange"
    >
      <van-tab :title="t('betHistory.tabAll')" name="ALL" />
      <van-tab :title="t('betHistory.tabLottery')" name="LOTTERY" />
      <van-tab :title="t('betHistory.tabThird')" name="THIRD" />
    </van-tabs>

    <van-pull-refresh v-model="refreshing" @refresh="onPullRefresh">
      <div class="page-body">
        <app-skeleton v-if="loading && records.length === 0" variant="list" :rows="4" />

        <van-empty
          v-else-if="!loading && records.length === 0"
          :description="t('betHistory.empty')"
        />

        <div v-else class="bet-list">
          <div
            v-for="(item, idx) in records"
            :key="item.id || item.orderNo || item.roundOrderNo || idx"
            class="bet-card gold-card"
          >
            <div class="bet-card__top">
              <div class="bet-card__title-wrap">
                <span class="game-name">{{ resolveGameName(item) }}</span>
                <van-tag plain type="primary" class="type-tag">
                  {{ resolveBetTypeLabel(item) }}
                </van-tag>
              </div>
              <van-tag :type="resolveStatusTagType(item)" round>
                {{ resolveStatusLabel(item) }}
              </van-tag>
            </div>

            <div class="bet-card__amounts mono-num">
              <div class="amount-col">
                <span class="amount-label">{{ t('betHistory.betAmountLabel') }}</span>
                <span class="amount-val">{{ t('common.yuan') }} {{ formatMoney(item.betAmount) }}</span>
              </div>
              <div class="amount-col is-right">
                <span class="amount-label">{{ t('betHistory.winAmountLabel') }}</span>
                <span
                  class="amount-val"
                  :class="hasPayout(item) ? 'is-win' : ''"
                >
                  {{ t('common.yuan') }} {{ formatMoney(resolveWinAmount(item)) }}
                </span>
              </div>
            </div>

            <div class="bet-card__meta">
              <span class="mono-num">
                {{ t('betHistory.orderNoLabel') }}：{{ item.orderNo || item.roundOrderNo || '--' }}
              </span>
              <span>{{ formatDateTime(item.createTime || item.createdAt) }}</span>
            </div>
          </div>

          <div v-if="hasMore" class="load-more-wrap">
            <van-button
              size="small"
              plain
              type="primary"
              round
              :loading="loading"
              @click="loadMore"
            >
              {{ t('common.loadMore') }}
            </van-button>
          </div>
        </div>
      </div>
    </van-pull-refresh>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showToast } from 'vant';
import { gameApi } from '@/api/game';
import type { BetHistoryItem, BetHistoryType } from '@/api/types';
import { useI18n } from '@/shared/i18n';
import AppSkeleton from '@/shared/ui/AppSkeleton.vue';
import { formatMoney, toDecimal } from '@/shared/utils/decimal';
import { formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

const router = useRouter();
const authStore = useAuthStore();
const { t } = useI18n();

const activeType = ref<BetHistoryType>('ALL');
const records = ref<BetHistoryItem[]>([]);
const page = ref(1);
const pageSize = 15;
const total = ref(0);
const loading = ref(false);
const refreshing = ref(false);

const hasMore = computed(() => records.value.length < total.value);

function resolveGameName(item: BetHistoryItem): string {
  return item.gameName || item.gameCode || item.gameKind || '--';
}

function resolveBetTypeLabel(item: BetHistoryItem): string {
  const kind = (item.gameType || item.betType || item.type || '').toUpperCase();
  if (kind === 'LOTTERY') return t('betHistory.typeLottery');
  if (kind === 'THIRD') return t('betHistory.typeThird');
  return item.issueNo ? t('betHistory.typeLottery') : t('betHistory.typeThird');
}

function resolveWinAmount(item: BetHistoryItem): string | number {
  return item.winAmount ?? item.payoutAmount ?? 0;
}

function hasPayout(item: BetHistoryItem): boolean {
  return toDecimal(resolveWinAmount(item)).gt(0);
}

function resolveStatusLabel(item: BetHistoryItem): string {
  if (item.statusText) return item.statusText;
  const raw = item.status;
  const upper = String(raw ?? '').toUpperCase();
  if (raw === 0 || upper === 'PENDING' || upper === 'WAIT') {
    return t('betHistory.statusPending');
  }
  if (raw === 1 || upper === 'WON' || upper === 'WIN') {
    return hasPayout(item) ? t('betHistory.statusWon') : t('betHistory.statusSettled');
  }
  if (raw === 2 || upper === 'LOST' || upper === 'LOSE') {
    return t('betHistory.statusLost');
  }
  if (raw === 3 || upper === 'CANCELLED' || upper === 'CANCELED') {
    return t('betHistory.statusCancelled');
  }
  return String(raw ?? '--');
}

function resolveStatusTagType(item: BetHistoryItem): 'warning' | 'success' | 'default' | 'danger' {
  const raw = item.status;
  const upper = String(raw ?? '').toUpperCase();
  if (raw === 0 || upper === 'PENDING' || upper === 'WAIT') return 'warning';
  if (raw === 1 || upper === 'WON' || upper === 'WIN' || upper === 'SETTLED') {
    return hasPayout(item) ? 'success' : 'default';
  }
  if (raw === 3 || upper === 'CANCELLED' || upper === 'CANCELED') return 'danger';
  return 'default';
}

async function fetchPage(targetPage: number, append: boolean): Promise<void> {
  if (loading.value) return;
  loading.value = true;
  const epochSnapshot = authStore.sessionEpoch;
  const requestedType = activeType.value;

  try {
    const res = await gameApi.getBetHistory({
      type: requestedType,
      page: targetPage,
      size: pageSize,
    });
    if (epochSnapshot !== authStore.sessionEpoch || requestedType !== activeType.value) {
      return;
    }
    const list = Array.isArray(res?.records) ? res.records : [];
    page.value = res?.pageNo ?? targetPage;
    total.value = res?.total ?? list.length;
    records.value = append ? [...records.value, ...list] : list;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('betHistory.loadError'));
  } finally {
    loading.value = false;
  }
}

async function refreshList(): Promise<void> {
  await fetchPage(1, false);
}

async function onPullRefresh(): Promise<void> {
  try {
    await fetchPage(1, false);
  } finally {
    refreshing.value = false;
  }
}

function onTabChange(): void {
  records.value = [];
  total.value = 0;
  page.value = 1;
  void fetchPage(1, false);
}

async function loadMore(): Promise<void> {
  if (!hasMore.value || loading.value) return;
  await fetchPage(page.value + 1, true);
}

onMounted(() => {
  void fetchPage(1, false);
});
</script>

<style scoped>
.bet-history-page {
  min-height: 100vh;
  background: var(--bg-page);
}

.page-body {
  padding: 12px 14px 28px;
}

.bet-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.bet-card {
  padding: 14px;
  border-radius: 14px;
}

.bet-card__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.bet-card__title-wrap {
  display: flex;
  align-items: center;
  gap: 6px;
  min-width: 0;
}

.game-name {
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.type-tag {
  flex-shrink: 0;
}

.bet-card__amounts {
  margin-top: 10px;
  padding: 8px 10px;
  border-radius: 10px;
  background: rgba(255, 255, 255, 0.03);
  display: flex;
  justify-content: space-between;
  gap: 12px;
}

.amount-col {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.amount-col.is-right {
  text-align: right;
}

.amount-label {
  font-size: 11px;
  color: var(--text-muted);
}

.amount-val {
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
}

.amount-val.is-win {
  color: var(--success-green, #2ebd85);
}

.bet-card__meta {
  margin-top: 10px;
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 11px;
  color: var(--text-muted);
}

.load-more-wrap {
  margin-top: 8px;
  display: flex;
  justify-content: center;
}
</style>
