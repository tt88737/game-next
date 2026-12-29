<template>
  <van-tabbar
    v-model="activePath"
    fixed
    placeholder
    safe-area-inset-bottom
    route
    class="gold-tabbar"
    @change="onTabChange"
  >
    <van-tabbar-item replace to="/home" icon="gem-o">{{ t('tabbar.home') }}</van-tabbar-item>
    <van-tabbar-item replace to="/recharge" icon="balance-o">{{ t('tabbar.recharge') }}</van-tabbar-item>
    <van-tabbar-item replace to="/withdraw" icon="cash-back-record-o">{{ t('tabbar.withdraw') }}</van-tabbar-item>
    <van-tabbar-item replace to="/profile" icon="user-o">{{ t('tabbar.profile') }}</van-tabbar-item>
  </van-tabbar>
</template>

<script setup lang="ts">
import { computed } from 'vue';
import { useRoute } from 'vue-router';
import { useI18n } from '@/shared/i18n';
import { hapticLight } from '@/shared/native/capacitorBridge';

const route = useRoute();
const { t } = useI18n();
const activePath = computed(() => route.path);

function onTabChange(): void {
  void hapticLight();
}
</script>

<style scoped>
.gold-tabbar {
  transform: none;
  filter: none;
  perspective: none;
  backdrop-filter: none;
}

.gold-tabbar :deep(.van-tabbar--fixed),
:deep(.van-tabbar--fixed) {
  position: fixed;
  bottom: 0;
  left: 50%;
  right: auto;
  transform: translateX(-50%);
  width: 100%;
  max-width: var(--shell-max-width);
  z-index: 99;
  border-top: 1px solid var(--border-gold);
  backdrop-filter: blur(12px);
}
</style>
