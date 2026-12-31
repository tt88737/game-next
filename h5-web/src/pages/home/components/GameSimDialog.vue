<template>
  <van-popup
    :show="show"
    position="bottom"
    round
    closeable
    class="sim-popup"
    @update:show="$emit('update:show', $event)"
  >
    <div v-if="game" class="sim-container">
      <div class="sim-header">
        <div class="sim-badge">{{ game.providerCode }}</div>
        <h3 class="sim-title">{{ game.gameName }}</h3>
        <p class="sim-subtitle">{{ t('sim.subtitle') }}</p>
      </div>

      <div class="sim-balance-bar">
        <span class="balance-label">{{ t('wallet.available') }}</span>
        <span class="balance-val mono-num gold-text">{{ currencySymbol }} {{ formatMoney(walletBalance) }}</span>
      </div>

      <div class="sim-section">
        <div class="section-label">{{ t('sim.resultMode') }}</div>
        <div class="mode-grid">
          <button
            v-for="mode in outcomeOptions"
            :key="mode.value"
            type="button"
            class="mode-btn"
            :class="{ 'is-active': outcome === mode.value }"
            @click="outcome = mode.value"
          >
            <span class="mode-btn__name">{{ mode.label }}</span>
            <span class="mode-btn__desc">{{ mode.desc }}</span>
          </button>
        </div>
      </div>

      <div class="sim-section">
        <div class="section-label">{{ t('sim.betChips', { code: currencyCode }) }}</div>
        <div class="chip-row">
          <button
            v-for="chip in quickChips"
            :key="chip"
            type="button"
            class="chip-btn mono-num"
            :class="{ 'is-active': betAmount === String(chip) }"
            @click="betAmount = String(chip)"
          >
            {{ currencySymbol }}{{ chip }}
          </button>
        </div>
        <van-field
          v-model="betAmount"
          type="number"
          :label="t('sim.customAmount')"
          :placeholder="t('sim.customAmountPlaceholder')"
          class="amount-field"
        />
      </div>

      <van-button
        type="primary"
        block
        round
        :loading="submitting"
        :loading-text="t('sim.settling')"
        class="submit-btn"
        @click="handleSubmit"
      >
        {{ t('sim.submitBtn', { symbol: currencySymbol, amount: formatMoney(betAmount) }) }}
      </van-button>

      <div v-if="lastResult" class="result-banner" :class="isWinResult(lastResult) ? 'is-win' : 'is-lose'">
        <div class="result-banner__title">
          {{ isWinResult(lastResult) ? t('sim.winTitle') : t('sim.loseTitle') }}
        </div>
        <div class="result-banner__meta mono-num">
          {{ t('sim.payoutMeta', { symbol: currencySymbol, amount: formatMoney(lastResult.winAmount), orderNo: lastResult.roundOrderNo }) }}
        </div>
      </div>

      <div class="sim-section rounds-section">
        <div class="rounds-head">
          <span class="section-label">{{ t('sim.recentRounds') }}</span>
          <button type="button" class="mini-refresh" :disabled="loadingRounds" @click="loadRounds">
            {{ loadingRounds ? t('common.loading') : t('common.refresh') }}
          </button>
        </div>

        <div v-if="myRounds.length === 0 && !loadingRounds" class="empty-tip">{{ t('sim.emptyRounds') }}</div>
        <div v-else class="rounds-list">
          <div v-for="item in myRounds" :key="item.id || item.roundOrderNo" class="round-row">
            <div class="round-row__left">
              <div class="round-game">{{ item.gameCode }} · {{ formatOutcome(item.outcome) }}</div>
              <div class="round-time">{{ formatDateTime(item.createTime) }}</div>
            </div>
            <div class="round-row__right mono-num">
              <div class="round-bet">{{ t('sim.betPrefix', { symbol: currencySymbol, amount: formatMoney(item.betAmount) }) }}</div>
              <div :class="isWinResult(item) ? 'win-text' : 'lose-text'">
                {{ isWinResult(item) ? `+${currencySymbol}${formatMoney(item.winAmount)}` : `${currencySymbol}0.00` }}
              </div>
            </div>
          </div>
        </div>
      </div>
    </div>
  </van-popup>
</template>

<script setup lang="ts">
import { currencyCode, currencySymbol } from '@/shared/utils/currency';
import { computed, ref, watch } from 'vue';
import { showToast } from 'vant';
import { gameApi } from '@/api/game';
import type { SimOutcome, ThirdGameItem, ThirdRoundItem } from '@/api/types';
import { useI18n } from '@/shared/i18n';
import { compareMoney, formatMoney, isPositiveMoney, normalizeSubmitAmount } from '@/shared/utils/decimal';
import { formatDateTime } from '@/shared/utils/format';
import { ApiError } from '@/utils/http';

const { t } = useI18n();

const props = defineProps<{
  show: boolean;
  game: ThirdGameItem | null;
  walletBalance?: string;
}>();

const emit = defineEmits<{
  'update:show': [value: boolean];
  settled: [];
}>();

const outcomeOptions = computed<Array<{ value: SimOutcome; label: string; desc: string }>>(() => [
  { value: 'RANDOM', label: 'RANDOM', desc: t('sim.outcomeRandom') },
  { value: 'WIN', label: 'WIN', desc: t('sim.outcomeWin') },
  { value: 'LOSE', label: 'LOSE', desc: t('sim.outcomeLose') },
]);

const quickChips = [10, 50, 100, 500];

const outcome = ref<SimOutcome>('RANDOM');
const betAmount = ref('10');
const submitting = ref(false);
const lastResult = ref<ThirdRoundItem | null>(null);
const myRounds = ref<ThirdRoundItem[]>([]);
const loadingRounds = ref(false);

function generateRoundOrderNo(): string {
  const rand = Math.random().toString(36).slice(2, 8).toUpperCase();
  return `SIM-${Date.now()}-${rand}`;
}

function isWinResult(item: ThirdRoundItem): boolean {
  return isPositiveMoney(item.winAmount);
}

function formatOutcome(value: string): string {
  const map: Record<string, string> = {
    RANDOM: '随机',
    WIN: '必赢',
    LOSE: '未中',
  };
  return map[value?.toUpperCase()] ?? value;
}

async function loadRounds(): Promise<void> {
  loadingRounds.value = true;
  try {
    const res = await gameApi.getThirdMyRounds({ pageNo: 1, pageSize: 5 });
    myRounds.value = res.records ?? [];
  } catch {
    // 战绩加载失败不阻断弹窗主流程
  } finally {
    loadingRounds.value = false;
  }
}

async function handleSubmit(): Promise<void> {
  if (!props.game) return;
  if (!isPositiveMoney(betAmount.value)) {
    showToast('请输入大于 0 的试玩金额');
    return;
  }
  if (props.walletBalance !== undefined && compareMoney(betAmount.value, props.walletBalance) > 0) {
    showToast('可用余额不足，请先充值或调整筹码');
    return;
  }

  submitting.value = true;
  try {
    const result = await gameApi.simRound({
      roundOrderNo: generateRoundOrderNo(),
      gameCode: props.game.gameCode,
      betAmount: normalizeSubmitAmount(betAmount.value),
      outcome: outcome.value,
    });
    lastResult.value = result;
    showToast(isWinResult(result) ? `试玩中奖 +${currencySymbol.value}${formatMoney(result.winAmount)}` : '试玩已结算');
    emit('settled');
    void loadRounds();
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : '试玩提交失败');
  } finally {
    submitting.value = false;
  }
}

watch(
  () => props.show,
  (visible) => {
    if (visible) {
      lastResult.value = null;
      void loadRounds();
    }
  },
);
</script>

<style scoped>
.sim-container {
  padding: 20px 16px 24px;
  max-height: 82vh;
  overflow-y: auto;
  background: var(--bg-shell);
}

.sim-header {
  text-align: center;
  margin-bottom: 14px;
}

.sim-badge {
  display: inline-block;
  padding: 2px 10px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  color: var(--gold-light);
  border: 1px solid var(--border-gold);
  background: rgba(212, 175, 55, 0.1);
}

.sim-title {
  margin: 8px 0 4px;
  font-size: 18px;
  font-weight: 700;
  color: var(--text-primary);
}

.sim-subtitle {
  margin: 0;
  font-size: 12px;
  color: var(--text-muted);
}

.sim-balance-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 14px;
  border-radius: 10px;
  background: var(--bg-card);
  border: 1px solid var(--border-gold);
  margin-bottom: 14px;
}

.balance-label {
  font-size: 12px;
  color: var(--text-secondary);
}

.balance-val {
  font-size: 16px;
  font-weight: 700;
}

.sim-section {
  margin-bottom: 14px;
}

.section-label {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
  margin-bottom: 8px;
}

.mode-grid {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}

.mode-btn {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 10px 6px;
  border-radius: 10px;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
  color: var(--text-primary);
  cursor: pointer;
}

.mode-btn.is-active {
  border-color: var(--gold-primary);
  background: rgba(212, 175, 55, 0.14);
}

.mode-btn__name {
  font-size: 13px;
  font-weight: 700;
}

.mode-btn__desc {
  font-size: 11px;
  color: var(--text-muted);
  margin-top: 2px;
}

.chip-row {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 8px;
  margin-bottom: 10px;
}

.chip-btn {
  padding: 8px 0;
  border-radius: 8px;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
  color: var(--text-primary);
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
}

.chip-btn.is-active {
  border-color: var(--gold-primary);
  color: var(--gold-light);
  background: rgba(212, 175, 55, 0.15);
}

.amount-field {
  border-radius: 10px;
  overflow: hidden;
  border: 1px solid var(--border-subtle);
}

.submit-btn {
  margin-top: 6px;
  font-weight: 700;
}

.result-banner {
  margin-top: 12px;
  padding: 10px 12px;
  border-radius: 10px;
  text-align: center;
}

.result-banner.is-win {
  background: rgba(46, 189, 133, 0.14);
  border: 1px solid rgba(46, 189, 133, 0.4);
  color: var(--status-success);
}

.result-banner.is-lose {
  background: rgba(255, 255, 255, 0.04);
  border: 1px solid var(--border-subtle);
  color: var(--text-secondary);
}

.result-banner__title {
  font-size: 14px;
  font-weight: 700;
}

.result-banner__meta {
  font-size: 11px;
  margin-top: 2px;
}

.rounds-section {
  margin-top: 16px;
  padding-top: 12px;
  border-top: 1px solid var(--border-subtle);
}

.rounds-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.rounds-head .section-label {
  margin-bottom: 0;
}

.mini-refresh {
  background: transparent;
  border: none;
  color: var(--gold-primary);
  font-size: 12px;
  cursor: pointer;
}

.empty-tip {
  text-align: center;
  padding: 14px 0;
  font-size: 12px;
  color: var(--text-muted);
}

.rounds-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.round-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 10px;
  border-radius: 8px;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
}

.round-game {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-primary);
}

.round-time {
  font-size: 11px;
  color: var(--text-muted);
}

.round-row__right {
  text-align: right;
  font-size: 12px;
}

.round-bet {
  color: var(--text-secondary);
}

.win-text {
  color: var(--status-success);
  font-weight: 700;
}

.lose-text {
  color: var(--text-muted);
}
</style>
