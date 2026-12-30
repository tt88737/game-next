<template>
  <van-popup
    :show="show"
    position="bottom"
    round
    closeable
    @update:show="emit('update:show', $event)"
  >
    <div class="locale-picker">
      <div class="locale-picker__title">{{ t('common.selectLanguage') !== 'common.selectLanguage' ? t('common.selectLanguage') : 'Language / 语言' }}</div>
      <div class="locale-picker__list">
        <button
          v-for="item in enabledLocales"
          :key="item.code"
          type="button"
          class="locale-picker__item tap-press"
          :class="{ 'is-active': item.code === locale }"
          @click="handleSelect(item.code)"
        >
          <div>
            <div class="locale-picker__label">{{ item.label }}</div>
            <div class="locale-picker__code">{{ item.code }}</div>
          </div>
          <van-icon v-if="item.code === locale" name="success" class="locale-picker__check" />
        </button>
      </div>
    </div>
  </van-popup>
</template>

<script setup lang="ts">
import { useI18n } from '@/shared/i18n';

defineProps<{
  show: boolean;
}>();

const emit = defineEmits<{
  (e: 'update:show', val: boolean): void;
  (e: 'change', locale: string): void;
}>();

const { locale, enabledLocales, setLocale, t } = useI18n();

function handleSelect(code: string): void {
  setLocale(code);
  emit('change', code);
  emit('update:show', false);
}
</script>

<style scoped>
.locale-picker {
  padding: 18px 16px calc(20px + env(safe-area-inset-bottom));
  background: var(--bg-card);
  color: var(--text-primary);
}

.locale-picker__title {
  font-size: 16px;
  font-weight: 700;
  color: var(--gold-light);
  text-align: center;
  margin-bottom: 14px;
}

.locale-picker__list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.locale-picker__item {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 12px 14px;
  border-radius: 12px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
  color: var(--text-primary);
  text-align: left;
}

.locale-picker__item.is-active {
  border-color: var(--gold-primary);
}

.locale-picker__label {
  font-size: 14px;
  font-weight: 600;
}

.locale-picker__code {
  font-size: 11px;
  color: var(--text-secondary);
}

.locale-picker__check {
  color: var(--gold-primary);
  font-size: 18px;
}
</style>
