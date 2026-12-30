<template>
  <div class="tab-body">
    <section class="hero-card gold-card">
      <div class="hero-top">
        <div>
          <div class="hero-label">客户端 / 桌面安装见面礼</div>
          <div class="hero-value mono-num gold-text">
            {{ currencySymbol }} {{ formatMoney(reward) }}
          </div>
        </div>
        <van-tag :type="claimed ? 'success' : 'warning'" plain round>
          {{ claimed ? '已领取见面礼' : '终身限领 1 次' }}
        </van-tag>
      </div>

      <div class="threshold-row">
        下载安装官方 Android APK 客户端，或将本站添加至手机桌面快捷方式（PWA），即可一键领取 {{ currencySymbol }} {{ formatMoney(reward) }} 见面礼金，实时入账主钱包。
      </div>

      <div class="app-install-actions">
        <van-button
          round
          block
          type="primary"
          :loading="claiming"
          :disabled="claiming || claimed"
          loading-text="领取见面礼中..."
          @click="emit('claim')"
        >
          {{ claimed ? `已领取 ${currencySymbol}${formatMoney(reward, 0)} 安装见面礼` : `一键领取 ${currencySymbol}${formatMoney(reward, 0)} 见面礼` }}
        </van-button>
      </div>
    </section>

    <section class="gold-card">
      <div class="card-head">
        <span class="card-title">安装与桌面添加指引</span>
        <span class="card-sub">极速直达 · 稳定防丢</span>
      </div>

      <div class="install-guide-list">
        <div class="install-guide-item">
          <div class="install-guide-info">
            <div class="install-guide-title">方式一：下载官方 Android APK</div>
            <div class="install-guide-desc">原生壳封装、防劫持域名自动切换，支持指纹/快捷登录。</div>
          </div>
          <van-button size="small" round plain type="primary" @click="emit('downloadApk')">
            下载 APK
          </van-button>
        </div>

        <div class="install-guide-item">
          <div class="install-guide-info">
            <div class="install-guide-title">方式二：添加至手机桌面快捷方式</div>
            <div class="install-guide-desc">iOS Safari 点击底部分享 →「添加到主屏幕」；Chrome 点击菜单 →「安装应用」。</div>
          </div>
          <van-button size="small" round plain type="primary" @click="emit('addHomeScreen')">
            桌面指引
          </van-button>
        </div>
      </div>
    </section>
  </div>
</template>

<script setup lang="ts">
import { currencySymbol } from '@/shared/utils/currency';
import { formatMoney } from '@/shared/utils/decimal';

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
