<template>
  <div class="ledger-page">
    <van-nav-bar
      :title="t('ledger.navTitle')"
      left-arrow
      :right-text="t('common.refresh')"
      fixed
      placeholder
      @click-left="router.back()"
      @click-right="refreshList"
    />

    <div class="page-body">
      <van-empty
        v-if="!loading && records.length === 0"
        :description="t('ledger.empty')"
      />

      <div v-else class="ledger-list">
        <div v-for="item in records" :key="item.id" class="ledger-card gold-card">
          <div class="ledger-card__top">
            <span class="biz-name">{{ formatBizType(item.bizType) }}</span>
            <span
              class="delta-amount mono-num"
              :class="isPositiveDelta(item.delta) ? 'is-plus' : 'is-minus'"
            >
              {{ formatSignedMoney(item.delta) }}
            </span>
          </div>

          <div class="ledger-card__balance mono-num">
            <span>{{ t('ledger.beforePrefix') }}{{ currencySymbol }} {{ formatMoney(item.balanceBefore) }}</span>
            <span>→</span>
            <span>{{ t('ledger.afterPrefix') }}{{ currencySymbol }} {{ formatMoney(item.balanceAfter) }}</span>
          </div>

          <div class="ledger-card__meta">
            <span class="mono-num">{{ t('ledger.noPrefix') }}{{ item.ledgerNo }}</span>
            <span>{{ formatDateTime(item.createTime) }}</span>
          </div>

          <div v-if="item.bizOrderNo" class="ledger-card__sub mono-num">
            {{ t('ledger.bizOrderPrefix') }}{{ item.bizOrderNo }}
          </div>
          <div v-if="item.remark" class="ledger-card__sub">
            {{ t('recharge.remarkPrefix') }}{{ item.remark }}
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
  </div>
</template>

<script setup lang="ts">
import { currencySymbol } from '@/shared/utils/currency';
import { computed, onMounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showToast } from 'vant';
import { financeApi } from '@/api/finance';
import type { WalletLedgerItem } from '@/api/types';
import { useI18n } from '@/shared/i18n';
import { formatMoney, formatSignedMoney, toDecimal } from '@/shared/utils/decimal';
import { formatBizType, formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';

const { t } = useI18n();
const router = useRouter();
const authStore = useAuthStore();

const records = ref<WalletLedgerItem[]>([]);
const pageNo = ref(1);
const pageSize = 15;
const total = ref(0);
const loading = ref(false);

const hasMore = computed(() => records.value.length < total.value);

function isPositiveDelta(delta: string): boolean {
  return toDecimal(delta).gte(0);
}

async function fetchPage(targetPage: number, append: boolean): Promise<void> {
  if (loading.value) return;
  loading.value = true;
  const epochSnapshot = authStore.sessionEpoch;

  try {
    const res = await financeApi.getLedgerPage({
      pageNo: targetPage,
      pageSize,
    });
    if (epochSnapshot !== authStore.sessionEpoch) return;
    pageNo.value = res.pageNo;
    total.value = res.total;
    records.value = append ? [...records.value, ...res.records] : res.records;
  } catch (error) {
    const message = error instanceof ApiError ? error.message : '加载账变明细失败';
    showToast(message);
  } finally {
    loading.value = false;
  }
}

async function refreshList(): Promise<void> {
  await fetchPage(1, false);
}

async function loadMore(): Promise<void> {
  if (!hasMore.value || loading.value) return;
  await fetchPage(pageNo.value + 1, true);
}

onMounted(() => {
  void refreshList();
});
</script>

<style scoped>
.page-body {
  padding: 14px 16px 28px;
}

.ledger-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.ledger-card {
  padding: 12px 14px;
}

.ledger-card__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.biz-name {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}

.delta-amount {
  font-size: 16px;
  font-weight: 700;
}

.delta-amount.is-plus {
  color: var(--status-success);
}

.delta-amount.is-minus {
  color: var(--status-danger);
}

.ledger-card__balance {
  display: flex;
  align-items: center;
  gap: 8px;
  font-size: 12px;
  color: var(--gold-light);
  margin-bottom: 6px;
}

.ledger-card__meta {
  display: flex;
  justify-content: space-between;
  font-size: 11px;
  color: var(--text-secondary);
  margin-bottom: 3px;
}

.ledger-card__sub {
  font-size: 11px;
  color: var(--text-muted);
  word-break: break-all;
}

.load-more-wrap {
  display: flex;
  justify-content: center;
  padding-top: 8px;
}
</style>
