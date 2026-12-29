<template>
  <div class="app-skeleton" aria-busy="true" aria-label="内容加载中">
    <!-- 首页大厅骨架 -->
    <template v-if="variant === 'home'">
      <div class="sk-row-between">
        <div class="sk-flex-row">
          <div class="sk-block sk-avatar-sm" />
          <div class="sk-col">
            <div class="sk-block sk-line-md" />
            <div class="sk-block sk-line-xs" />
          </div>
        </div>
        <div class="sk-block sk-pill" />
      </div>

      <div class="sk-block sk-notice" />
      <div class="sk-block sk-wallet-card" />

      <div class="sk-grid-4">
        <div v-for="idx in 4" :key="idx" class="sk-block sk-quick-item" />
      </div>

      <div class="sk-grid-2">
        <div v-for="idx in 4" :key="idx" class="sk-block sk-game-card" />
      </div>
    </template>

    <!-- 彩票页骨架 -->
    <template v-else-if="variant === 'lottery'">
      <div class="sk-grid-4">
        <div v-for="idx in 4" :key="idx" class="sk-block sk-tab-item" />
      </div>
      <div class="sk-block sk-issue-card" />
      <div class="sk-block sk-panel-lg" />
      <div class="sk-block sk-panel-md" />
    </template>

    <!-- 充值/提现财务页骨架 -->
    <template v-else-if="variant === 'finance'">
      <div class="sk-block sk-strip" />
      <div class="sk-block sk-panel-lg" />
      <div class="sk-col-gap">
        <div v-for="idx in rows" :key="idx" class="sk-block sk-list-card" />
      </div>
    </template>

    <!-- 个人中心骨架 -->
    <template v-else-if="variant === 'profile'">
      <div class="sk-block sk-profile-card" />
      <div class="sk-block sk-wallet-card" />
      <div class="sk-col-gap">
        <div v-for="idx in 6" :key="idx" class="sk-block sk-cell-row" />
      </div>
    </template>

    <!-- 通用卡片骨架 -->
    <template v-else-if="variant === 'card'">
      <div class="sk-block sk-panel-lg" />
    </template>

    <!-- 通用列表骨架 -->
    <template v-else>
      <div class="sk-col-gap">
        <div v-for="idx in rows" :key="idx" class="sk-block sk-list-card" />
      </div>
    </template>
  </div>
</template>

<script setup lang="ts">
withDefaults(
  defineProps<{
    variant?: 'home' | 'lottery' | 'finance' | 'profile' | 'card' | 'list';
    rows?: number;
  }>(),
  {
    variant: 'list',
    rows: 3,
  },
);
</script>

<style scoped>
.app-skeleton {
  display: flex;
  flex-direction: column;
  gap: 14px;
  width: 100%;
}

.sk-block {
  position: relative;
  overflow: hidden;
  border-radius: 12px;
  background: #171a24;
  border: 1px solid rgba(212, 175, 55, 0.1);
}

.sk-block::after {
  content: '';
  position: absolute;
  inset: 0;
  transform: translateX(-100%);
  background: linear-gradient(
    90deg,
    transparent 0%,
    rgba(244, 220, 143, 0.08) 45%,
    rgba(212, 175, 55, 0.14) 50%,
    rgba(244, 220, 143, 0.08) 55%,
    transparent 100%
  );
  animation: sk-shimmer 1.5s infinite ease-in-out;
}

@keyframes sk-shimmer {
  100% {
    transform: translateX(100%);
  }
}

.sk-row-between {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.sk-flex-row {
  display: flex;
  align-items: center;
  gap: 10px;
}

.sk-col {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.sk-col-gap {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.sk-avatar-sm {
  width: 34px;
  height: 34px;
  border-radius: 10px;
}

.sk-line-md {
  width: 110px;
  height: 14px;
  border-radius: 6px;
}

.sk-line-xs {
  width: 78px;
  height: 10px;
  border-radius: 5px;
}

.sk-pill {
  width: 82px;
  height: 28px;
  border-radius: 999px;
}

.sk-notice {
  height: 38px;
}

.sk-wallet-card {
  height: 116px;
  border-radius: 14px;
}

.sk-grid-4 {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
}

.sk-quick-item {
  height: 82px;
}

.sk-tab-item {
  height: 36px;
  border-radius: 10px;
}

.sk-grid-2 {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.sk-game-card {
  height: 128px;
}

.sk-issue-card {
  height: 92px;
  border-radius: 14px;
}

.sk-panel-lg {
  height: 210px;
  border-radius: 14px;
}

.sk-panel-md {
  height: 136px;
  border-radius: 14px;
}

.sk-strip {
  height: 52px;
  border-radius: 14px;
}

.sk-profile-card {
  height: 86px;
  border-radius: 14px;
}

.sk-list-card {
  height: 86px;
  border-radius: 14px;
}

.sk-cell-row {
  height: 46px;
  border-radius: 10px;
}
</style>
