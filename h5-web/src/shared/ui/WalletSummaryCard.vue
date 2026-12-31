<template>
  <div class="wallet-card">
    <div class="wallet-card__top">
      <div class="wallet-card__label">
        <van-icon name="gold-coin-o" class="gold-icon" />
        <span>{{ t('wallet.availableBalance', { code: currencyCode }) }}</span>
      </div>
      <button type="button" class="refresh-btn" :disabled="loading" @click="$emit('refresh')">
        <van-icon name="replay" :class="{ spinning: loading }" />
        <span>{{ loading ? t('wallet.syncing') : t('common.refresh') }}</span>
      </button>
    </div>

    <div class="wallet-card__balance mono-num gold-text">
      {{ currencySymbol }} {{ formatMoney(wallet?.balance) }}
    </div>

    <div class="wallet-card__metrics">
      <div class="metric-item">
        <span class="metric-item__label">{{ t('wallet.frozenBalance') }}</span>
        <span class="metric-item__value mono-num">{{ currencySymbol }} {{ formatMoney(wallet?.frozenBalance) }}</span>
      </div>
      <div class="metric-divider"></div>
      <div class="metric-item">
        <span class="metric-item__label">{{ t('wallet.requiredTurnover') }}</span>
        <span
          class="metric-item__value mono-num"
          :class="{ 'is-blocked': hasTurnoverBlock }"
        >
          {{ currencySymbol }} {{ formatMoney(wallet?.requiredTurnover) }}
        </span>
      </div>
    </div>

    <div v-if="$slots.actions" class="wallet-card__actions">
      <slot name="actions" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { currencyCode, currencySymbol } from '@/shared/utils/currency';
import { computed } from 'vue';
import type { WalletInfo } from '@/api/types';
import { useI18n } from '@/shared/i18n';
import { formatMoney, isPositiveMoney } from '@/shared/utils/decimal';

const { t } = useI18n();

const props = defineProps<{
  wallet: WalletInfo | null;
  loading?: boolean;
}>();

defineEmits<{
  refresh: [];
}>();

const hasTurnoverBlock = computed(() => isPositiveMoney(props.wallet?.requiredTurnover));
</script>

<style scoped>
.wallet-card {
  position: relative;
  border-radius: 16px;
  padding: 18px 16px;
  background: var(--gold-card-gradient);
  border: 1px solid var(--border-gold);
  box-shadow: 0 10px 26px rgba(0, 0, 0, 0.45), inset 0 1px 0 rgba(244, 220, 143, 0.16);
}

.wallet-card__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.wallet-card__label {
  display: flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  color: var(--text-secondary);
}

.gold-icon {
  color: var(--gold-primary);
  font-size: 16px;
}

.refresh-btn {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px 10px;
  border-radius: 999px;
  border: 1px solid var(--border-gold);
  background: rgba(212, 175, 55, 0.1);
  color: var(--gold-light);
  font-size: 12px;
  cursor: pointer;
}

.refresh-btn:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

.spinning {
  animation: spin 0.9s linear infinite;
}

@keyframes spin {
  from {
    transform: rotate(0deg);
  }
  to {
    transform: rotate(360deg);
  }
}

.wallet-card__balance {
  margin: 10px 0 16px;
  font-size: 30px;
  font-weight: 700;
  line-height: 1.2;
  letter-spacing: 0.5px;
}

.wallet-card__metrics {
  display: flex;
  align-items: center;
  padding-top: 12px;
  border-top: 1px solid rgba(212, 175, 55, 0.14);
}

.metric-item {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.metric-item__label {
  font-size: 12px;
  color: var(--text-muted);
}

.metric-item__value {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
}

.metric-item__value.is-blocked {
  color: var(--status-warning);
}

.metric-divider {
  width: 1px;
  height: 28px;
  margin: 0 14px;
  background: var(--border-subtle);
}

.wallet-card__actions {
  margin-top: 14px;
  padding-top: 14px;
  border-top: 1px solid rgba(255, 255, 255, 0.08);
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}
</style>
