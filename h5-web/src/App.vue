<template>
  <van-config-provider :theme="vanTheme" class="h5-shell">
    <main class="shell-main">
      <router-view v-slot="{ Component, route: currentRoute }">
        <transition :name="transitionName" mode="out-in">
          <component :is="Component" :key="currentRoute.path" />
        </transition>
      </router-view>
    </main>
    <app-tabbar v-if="showTabbar" />
    <pwa-install-guide-popup />
    <cookie-consent-banner />
    <legal-reconsent-modal />
  </van-config-provider>
</template>

<script setup lang="ts">
import { computed, onMounted, onUnmounted } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { showToast } from 'vant';
import { disposeNativeBridge, initNativeBridge } from '@/shared/native/capacitorBridge';
import { initPwa } from '@/shared/pwa/usePwaInstall';
import AppTabbar from '@/shared/ui/AppTabbar.vue';
import CookieConsentBanner from '@/shared/ui/CookieConsentBanner.vue';
import LegalReconsentModal from '@/shared/ui/LegalReconsentModal.vue';
import PwaInstallGuidePopup from '@/shared/ui/PwaInstallGuidePopup.vue';
import { onUnauthorized } from '@/shared/events/auth-events';
import { useSiteTheme } from '@/shared/theme/themeEngine';
import { useAuthStore } from '@/stores/auth';

const route = useRoute();
const router = useRouter();
const authStore = useAuthStore();
const { vanTheme } = useSiteTheme();

const showTabbar = computed(() => Boolean(route.meta.showTabbar));
const transitionName = computed(() => (route.meta.showTabbar ? 'page-fade' : 'slide-fade'));

let stopListening: (() => void) | null = null;

onMounted(() => {
  void initNativeBridge(router);
  initPwa();

  stopListening = onUnauthorized(() => {
    authStore.logout();
    if (route.path !== '/login') {
      showToast('登录状态已失效，请重新登录');
      void router.replace({
        path: '/login',
        query: { redirect: route.fullPath },
      });
    }
  });
});

onUnmounted(() => {
  stopListening?.();
  disposeNativeBridge();
});
</script>

<style scoped>
.shell-main {
  flex: 1;
  display: flex;
  flex-direction: column;
  width: 100%;
  min-height: 0;
  padding-bottom: var(--safe-bottom);
}
</style>
