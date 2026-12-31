<template>
  <div class="tab-body">
    <section class="hero-card gold-card">
      <div class="hero-top">
        <div>
          <div class="hero-label">{{ t('appInstall.heroLabel') }}</div>
          <div class="hero-value mono-num gold-text">
            {{ currencySymbol }} {{ formatMoney(reward) }}
          </div>
        </div>
        <van-tag :type="claimed ? 'success' : 'warning'" plain round>
          {{ claimed ? t('appInstall.claimedTag') : t('appInstall.onceTag') }}
        </van-tag>
      </div>

      <div class="threshold-row">
        {{ t('appInstall.desc', { symbol: currencySymbol, amount: formatMoney(reward) }) }}
      </div>

      <div class="app-install-actions">
        <van-button
          round
          block
          type="primary"
          :loading="claiming"
          :disabled="claiming || claimed"
          :loading-text="t('appInstall.claiming')"
          @click="emit('claim')"
        >
          {{
            claimed
              ? t('appInstall.claimedBtn', { symbol: currencySymbol, amount: formatMoney(reward, 0) })
              : t('appInstall.claimBtn', { symbol: currencySymbol, amount: formatMoney(reward, 0) })
          }}
        </van-button>
      </div>
    </section>

    <section class="gold-card">
      <div class="card-head">
        <span class="card-title">{{ t('appInstall.guideTitle') }}</span>
        <span class="card-sub">{{ t('appInstall.guideSub') }}</span>
      </div>

      <div class="install-guide-list">
        <div class="install-guide-item">
          <div class="install-guide-info">
            <div class="install-guide-title">{{ t('appInstall.method1Title') }}</div>
            <div class="install-guide-desc">{{ t('appInstall.method1Desc') }}</div>
          </div>
          <van-button size="small" round plain type="primary" @click="emit('downloadApk')">
            {{ t('appInstall.downloadApkBtn') }}
          </van-button>
        </div>

        <div class="install-guide-item">
          <div class="install-guide-info">
            <div class="install-guide-title">{{ t('appInstall.method2Title') }}</div>
            <div class="install-guide-desc">{{ t('appInstall.method2Desc') }}</div>
          </div>
          <van-button size="small" round plain type="primary" @click="emit('addHomeScreen')">
            {{ t('appInstall.homeGuideBtn') }}
          </van-button>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { useI18n } from '@/shared/i18n';
import { currencySymbol } from '@/shared/utils/currency';
import { formatMoney } from '@/shared/utils/decimal';

const { t } = useI18n();

defineProps<{
  reward: number | string;
  claimed: boolean;
  claiming: boolean;
}>();

const emit = defineEmits<{
  (e: 'claim'): void;
  (e: 'downloadApk'): void;
  (e: 'addHomeScreen'): void;
}>();
</script>

<style scoped>
.tab-body {
  padding: 12px 14px 20px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.hero-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.hero-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
}

.hero-label {
  font-size: 12px;
  color: var(--text-secondary);
}

.hero-value {
  margin-top: 4px;
  font-size: 28px;
  font-weight: 800;
  line-height: 1.15;
}

.threshold-row {
  font-size: 12px;
  line-height: 1.55;
  color: var(--text-secondary);
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 10px;
}

.card-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
}

.card-sub {
  font-size: 11px;
  color: var(--text-muted);
}

.app-install-actions {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.install-guide-list {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.install-guide-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 12px;
  border-radius: 10px;
  background: var(--bg-elevated);
  border: 1px solid var(--border-subtle);
}

.install-guide-info {
  flex: 1;
  min-width: 0;
}

.install-guide-title {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
  margin-bottom: 4px;
}

.install-guide-desc {
  font-size: 12px;
  line-height: 1.45;
  color: var(--text-secondary);
}
</style>
