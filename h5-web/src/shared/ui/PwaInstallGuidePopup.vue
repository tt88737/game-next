<template>
  <van-popup
    v-model:show="installGuideVisible"
    position="bottom"
    round
    closeable
    :close-on-click-overlay="true"
    close-on-popstate
    class="pwa-guide-popup"
  >
    <div class="pwa-guide">
      <div class="pwa-guide__head">
        <img :src="brand.pwaIcon192Url || '/icons/icon-192.png'" :alt="siteName" class="pwa-guide__icon" />
        <div>
          <div class="pwa-guide__title gold-text">{{ t('pwa.title', { name: siteName }) }}</div>
          <div class="pwa-guide__sub">{{ t('pwa.sub') }}</div>
        </div>
      </div>

      <div class="pwa-guide__mode-tag">
        {{ isIos ? t('pwa.modeIos') : t('pwa.modeOther') }}
      </div>

      <ol v-if="isIos" class="pwa-steps">
        <li class="pwa-step">
          <span class="pwa-step__num">1</span>
          <div class="pwa-step__text">{{ t('pwa.iosStep1') }}</div>
        </li>
        <li class="pwa-step">
          <span class="pwa-step__num">2</span>
          <div class="pwa-step__text">{{ t('pwa.iosStep2') }}</div>
        </li>
        <li class="pwa-step">
          <span class="pwa-step__num">3</span>
          <div class="pwa-step__text">{{ t('pwa.iosStep3', { name: siteName }) }}</div>
        </li>
      </ol>

      <ol v-else class="pwa-steps">
        <li class="pwa-step">
          <span class="pwa-step__num">1</span>
          <div class="pwa-step__text">{{ t('pwa.androidStep1') }}</div>
        </li>
        <li class="pwa-step">
          <span class="pwa-step__num">2</span>
          <div class="pwa-step__text">{{ t('pwa.androidStep2') }}</div>
        </li>
        <li class="pwa-step">
          <span class="pwa-step__num">3</span>
          <div class="pwa-step__text">{{ t('pwa.androidStep3') }}</div>
        </li>
      </ol>

      <div class="pwa-guide__tip">
        {{ t('pwa.tip') }}
      </div>

      <van-button type="primary" round block @click="installGuideVisible = false">
        {{ t('pwa.confirmBtn') }}
      </van-button>
    </div>
  </van-popup>
</template>

<script setup lang="ts">
import { usePublicConfig } from '@/shared/config/publicConfig';
import { useI18n } from '@/shared/i18n';
import { usePwaInstall } from '@/shared/pwa/usePwaInstall';

const { installGuideVisible, isIos } = usePwaInstall();
const { siteName, brand } = usePublicConfig();
const { t } = useI18n();
</script>

<style scoped>
.pwa-guide {
  padding: 20px 18px calc(22px + env(safe-area-inset-bottom));
  background: var(--bg-card);
  color: var(--text-primary);
}

.pwa-guide__head {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-right: 28px;
}

.pwa-guide__icon {
  width: 48px;
  height: 48px;
  border-radius: 12px;
  border: 1px solid var(--border-gold);
  flex-shrink: 0;
}

.pwa-guide__title {
  font-size: 16px;
  font-weight: 800;
}

.pwa-guide__sub {
  margin-top: 3px;
  font-size: 12px;
  color: var(--text-secondary);
}

.pwa-guide__mode-tag {
  margin-top: 14px;
  display: inline-block;
  padding: 4px 10px;
  border-radius: 999px;
  font-size: 11px;
  color: var(--gold-light);
  background: var(--bg-elevated);
  border: 1px solid var(--border-gold);
}

.pwa-steps {
  margin: 14px 0 12px;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.pwa-step {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 10px 12px;
  border-radius: 12px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.pwa-step__num {
  width: 22px;
  height: 22px;
  border-radius: 999px;
  background: var(--gold-gradient);
  color: var(--text-on-primary);
  font-size: 12px;
  font-weight: 800;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  margin-top: 1px;
}

.pwa-step__text {
  font-size: 13px;
  line-height: 1.55;
  color: var(--text-primary);
}

.pwa-guide__tip {
  margin-bottom: 14px;
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.5;
}
</style>
