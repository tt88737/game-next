<template>
  <div>
    <transition name="cookie-slide">
      <div
        v-if="shouldShow"
        class="cookie-banner"
        :class="{ 'has-tabbar': showTabbar }"
        role="region"
      >
        <div class="cookie-banner__text">
          <div class="cookie-banner__title">{{ t('cookie.title') }}</div>
          <div class="cookie-banner__desc">{{ t('cookie.desc') }}</div>
        </div>
        <div class="cookie-banner__actions">
          <button type="button" class="cookie-link tap-press" @click="policyVisible = true">
            {{ t('cookie.viewPolicy') }}
          </button>
          <div class="cookie-btns">
            <van-button size="small" plain round @click="choose('essential')">
              {{ t('cookie.essentialOnly') }}
            </van-button>
            <van-button size="small" type="primary" round @click="choose('all')">
              {{ t('cookie.acceptAll') }}
            </van-button>
          </div>
        </div>
      </div>
    </transition>

    <legal-doc-popup v-model:show="policyVisible" doc-type="COOKIE" />
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRoute } from 'vue-router';
import { usePublicConfig } from '@/shared/config/publicConfig';
import { useI18n } from '@/shared/i18n';
import LegalDocPopup from '@/shared/ui/LegalDocPopup.vue';

const COOKIE_STORAGE_KEY = 'game_next_cookie_consent';

const route = useRoute();
const { compliance } = usePublicConfig();
const { t } = useI18n();

function readConsent(): string | null {
  try {
    return window.localStorage.getItem(COOKIE_STORAGE_KEY);
  } catch {
    return null;
  }
}

const storedChoice = ref<string | null>(typeof window !== 'undefined' ? readConsent() : null);
const policyVisible = ref(false);

const showTabbar = computed(() => Boolean(route.meta.showTabbar));
const shouldShow = computed(() => compliance.value.enableCookieBanner === true && !storedChoice.value);

function choose(mode: 'essential' | 'all'): void {
  const payload = JSON.stringify({ mode, updatedAt: new Date().toISOString() });
  try {
    window.localStorage.setItem(COOKIE_STORAGE_KEY, payload);
  } catch {
    // 忽略存储异常
  }
  storedChoice.value = payload;
}
</script>

<style scoped>
.cookie-banner {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  bottom: calc(var(--safe-bottom) + 12px);
  width: calc(100% - 24px);
  max-width: calc(var(--shell-max-width) - 24px);
  z-index: 120;
  padding: 12px 14px;
  border-radius: 14px;
  background: var(--bg-glass);
  backdrop-filter: blur(12px);
  border: 1px solid var(--border-gold);
  box-shadow: 0 8px 28px var(--overlay-bg);
  color: var(--text-primary);
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.cookie-banner.has-tabbar {
  bottom: calc(var(--tabbar-height) + var(--safe-bottom) + 10px);
}

.cookie-banner__title {
  font-size: 13px;
  font-weight: 700;
  color: var(--text-primary);
}

.cookie-banner__desc {
  margin-top: 2px;
  font-size: 11px;
  line-height: 1.45;
  color: var(--text-secondary);
}

.cookie-banner__actions {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.cookie-link {
  border: none;
  background: transparent;
  padding: 4px 0;
  color: var(--gold-light);
  font-size: 12px;
  font-weight: 600;
  text-decoration: underline;
  cursor: pointer;
}

.cookie-btns {
  display: flex;
  align-items: center;
  gap: 8px;
  flex-shrink: 0;
}

.cookie-slide-enter-active,
.cookie-slide-leave-active {
  transition: opacity 0.22s ease, transform 0.22s ease;
}

.cookie-slide-enter-from,
.cookie-slide-leave-to {
  opacity: 0;
  transform: translate(-50%, 16px);
}
</style>
