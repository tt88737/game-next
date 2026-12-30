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
          <div class="pwa-guide__title gold-text">安装 {{ siteName }} 桌面版</div>
          <div class="pwa-guide__sub">免下载安装包 · 全屏秒开 · 图标直达大厅</div>
        </div>
      </div>

      <div class="pwa-guide__mode-tag">
        {{ isIos ? '检测到 iOS 设备（请使用 Safari 浏览器）' : 'Android / 桌面端浏览器安装步骤' }}
      </div>

      <ol v-if="isIos" class="pwa-steps">
        <li class="pwa-step">
          <span class="pwa-step__num">1</span>
          <div class="pwa-step__text">
            点击 Safari 底部导航栏的 <strong>「分享」</strong> 图标（方框带向上箭头）。
          </div>
        </li>
        <li class="pwa-step">
          <span class="pwa-step__num">2</span>
          <div class="pwa-step__text">
            在弹出菜单中向下滑动，选择 <strong>「添加到主屏幕」</strong>。
          </div>
        </li>
        <li class="pwa-step">
          <span class="pwa-step__num">3</span>
          <div class="pwa-step__text">
            点击右上角 <strong>「添加」</strong>，即可在手机桌面全屏启动 {{ siteName }}。
          </div>
        </li>
      </ol>

      <ol v-else class="pwa-steps">
        <li class="pwa-step">
          <span class="pwa-step__num">1</span>
          <div class="pwa-step__text">
            点击浏览器右上角菜单按钮 <strong>「⋮」</strong>（Chrome / Edge 浏览器）。
          </div>
        </li>
        <li class="pwa-step">
          <span class="pwa-step__num">2</span>
          <div class="pwa-step__text">
            选择 <strong>「安装应用」</strong> 或 <strong>「添加到主屏幕」</strong>。
          </div>
        </li>
        <li class="pwa-step">
          <span class="pwa-step__num">3</span>
          <div class="pwa-step__text">
            在弹窗中点击 <strong>「安装 / 添加」</strong>，桌面即刻生成专属黑金图标。
          </div>
        </li>
      </ol>

      <div class="pwa-guide__tip">
        提示：若浏览器地址栏已显示安装图标，也可直接点击一键安装。
      </div>

      <van-button type="primary" round block @click="installGuideVisible = false">
        我知道了
      </van-button>
    </div>
  </van-popup>
</template>

<script setup lang="ts">
import { usePwaInstall } from '@/shared/pwa/usePwaInstall';
import { usePublicConfig } from '@/shared/config/publicConfig';

const { installGuideVisible, isIos } = usePwaInstall();
const { siteName, brand } = usePublicConfig();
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
  color: var(--van-button-primary-color);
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

.pwa-step__text strong {
  color: var(--gold-light);
}

.pwa-guide__tip {
  margin-bottom: 14px;
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.5;
}
</style>
