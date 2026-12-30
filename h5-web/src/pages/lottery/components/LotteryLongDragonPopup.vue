<template>
  <van-popup
    :show="show"
    position="bottom"
    round
    closeable
    :style="{ maxHeight: '75vh' }"
    @update:show="emit('update:show', $event)"
  >
    <div class="ld-popup">
      <div class="ld-popup__header">
        <div>
          <div class="ld-popup__title gold-text">{{ t('lottery.longDragonTitle') }}</div>
          <div class="ld-popup__sub">{{ t('lottery.longDragonTip') }}</div>
        </div>
        <button
          type="button"
          class="mini-refresh"
          :disabled="loading"
          @click="emit('refresh')"
        >
          {{ loading ? t('common.loading') : t('common.refresh') }}
        </button>
      </div>

      <div v-if="loading && list.length === 0" class="ld-loading">
        <van-loading size="24px" color="var(--gold-primary)">{{ t('common.loading') }}</van-loading>
      </div>
      <van-empty
        v-else-if="list.length === 0"
        :description="t('lottery.longDragonEmpty')"
        image-size="60"
      />
      <div v-else class="ld-list">
        <div
          v-for="(item, index) in list"
          :key="`${item.gameCode}-${item.roomCode}-${item.playType}-${item.betOption}-${index}`"
          class="ld-item"
        >
          <div class="ld-item__left">
            <div class="ld-item__top">
              <span class="ld-game-name">{{ item.gameName || formatGameKindLabel(item.gameCode) }}</span>
              <span class="ld-room-name mono-num">{{ item.roomCode }}</span>
              <van-tag type="danger" round>
                {{ t('lottery.longDragonStreak', { count: item.streakCount }) }}
              </van-tag>
            </div>
            <div class="ld-item__bot">
              <span class="ld-option gold-text">
                {{ formatLongDragonOption(item) }}
              </span>
              <span v-if="item.odds" class="ld-odds mono-num">{{ formatOddsDisplay(item.odds, '2.00') }}x</span>
            </div>
          </div>
          <van-button
            size="small"
            type="primary"
            round
            class="ld-follow-btn"
            @click="emit('follow', item)"
          >
            {{ t('lottery.longDragonFollowBtn') }}
          </van-button>
        </div>
      </div>
    </div>
  </van-popup>
</template>

<script setup lang="ts">
import type { LongDragonItem } from '@/api/types';
import { useI18n } from '@/shared/i18n';

defineProps<{
  show: boolean;
  loading: boolean;
  list: LongDragonItem[];
  formatGameKindLabel: (code: string) => string;
  formatLongDragonOption: (item: LongDragonItem) => string;
  formatOddsDisplay: (odds: number | string | undefined, fallback: string) => string;
}>();

const emit = defineEmits<{
  (e: 'update:show', value: boolean): void;
  (e: 'refresh'): void;
  (e: 'follow', item: LongDragonItem): void;
}>();

const { t } = useI18n();
</script>

<style scoped>
.ld-popup {
  padding: 18px 16px 24px;
}

.ld-popup__header {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-right: 28px;
  margin-bottom: 14px;
}

.ld-popup__title {
  font-size: 17px;
  font-weight: 700;
}

.ld-popup__sub {
  margin-top: 3px;
  font-size: 12px;
  color: var(--text-muted);
}

.mini-refresh {
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 12px;
  border: 1px solid var(--border-gold);
  background: var(--bg-elevated);
  color: var(--gold-light);
}

.ld-loading {
  display: flex;
  justify-content: center;
  padding: 28px 0;
}

.ld-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
  max-height: 52vh;
  overflow-y: auto;
}

.ld-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px;
  border-radius: 12px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.ld-item__left {
  flex: 1;
  min-width: 0;
}

.ld-item__top {
  display: flex;
  align-items: center;
  gap: 6px;
  flex-wrap: wrap;
}

.ld-game-name {
  font-size: 13px;
  font-weight: 700;
  color: var(--text-primary);
}

.ld-room-name {
  font-size: 11px;
  color: var(--text-muted);
}

.ld-item__bot {
  margin-top: 6px;
  display: flex;
  align-items: center;
  gap: 10px;
}

.ld-option {
  font-size: 14px;
  font-weight: 700;
}

.ld-odds {
  font-size: 12px;
  color: var(--text-secondary);
}

.ld-follow-btn {
  flex-shrink: 0;
  min-width: 66px;
  font-weight: 700;
}
</style>
