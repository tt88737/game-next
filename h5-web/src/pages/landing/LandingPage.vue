<template>
  <div class="landing-root" :class="`tpl-${normalizedTemplate.toLowerCase()}`">
    <div v-if="loading" class="landing-loading">
      <van-loading size="28px" color="var(--gold-primary)">{{ t('landing.loading') }}</van-loading>
    </div>

    <!-- ==================== 模板 1：仿应用商店下载页（APP_STORE_IMITATION） ==================== -->
    <div v-else-if="normalizedTemplate === 'APP_STORE_IMITATION'" class="store-page">
      <!-- 顶部应用商店导航条 -->
      <header class="store-topbar">
        <div class="store-brand">
          <span class="store-brand-badge">▶</span>
          <span class="store-brand-text">Google Play</span>
          <span class="store-brand-verified">{{ t('landing.storeVerified') }}</span>
        </div>
        <div class="store-topbar-right">
          <van-icon name="shield-o" class="store-shield-ico" />
          <span>{{ t('landing.securityPassed') }}</span>
        </div>
      </header>

      <!-- 应用头部信息 -->
      <section class="store-hero">
        <div class="store-app-row">
          <div class="store-icon-wrap">
            <img
              :src="resolvedIcon"
              :alt="pageData.title"
              class="store-app-icon"
              @error="onImgFallback"
            />
            <span class="store-icon-check">✓</span>
          </div>
          <div class="store-app-meta">
            <h1 class="store-app-title">{{ pageData.title }}</h1>
            <div class="store-dev-name">{{ pageData.developerName || 'Game Next Entertainment' }}</div>
            <div class="store-app-tags">
              <span class="store-mini-tag is-green">{{ t('landing.tagOfficial') }}</span>
              <span class="store-mini-tag">{{ t('landing.tagRewards') }}</span>
              <span class="store-mini-tag">{{ t('landing.tagFastPayout') }}</span>
            </div>
          </div>
        </div>

        <!-- 指标横条 -->
        <div class="store-metrics-bar">
          <div class="store-metric">
            <div class="store-metric-val">{{ formattedRating }} ★</div>
            <div class="store-metric-label">{{ t('landing.reviewsCount') }}</div>
          </div>
          <div class="store-metric-divider" />
          <div class="store-metric">
            <div class="store-metric-val">{{ pageData.downloadText || t('landing.defaultDownloads') }}</div>
            <div class="store-metric-label">{{ t('landing.totalDownloads') }}</div>
          </div>
          <div class="store-metric-divider" />
          <div class="store-metric">
            <div class="store-metric-val age-badge">18+</div>
            <div class="store-metric-label">{{ t('landing.ageRating') }}</div>
          </div>
        </div>

        <!-- 顶部安装按钮 -->
        <button
          type="button"
          class="store-install-btn tap-press"
          :disabled="clicking"
          @click="handleCtaClick"
        >
          <span>{{ clicking ? t('landing.redirecting') : pageData.ctaText || t('landing.defaultInstallCta') }}</span>
        </button>

        <button
          v-if="shouldShowInstallEntry"
          type="button"
          class="store-pwa-btn tap-press"
          @click="triggerPwaInstall"
        >
          <van-icon name="upgrade" />
          <span>{{ t('landing.pwaBtn') }}</span>
        </button>

        <!-- 安全认证徽标栏 -->
        <div class="store-trust-strip">
          <div class="trust-pill">
            <van-icon name="passed" class="trust-ico" />
            <span>{{ t('landing.trustPlay') }}</span>
          </div>
          <div class="trust-pill">
            <van-icon name="lock" class="trust-ico" />
            <span>{{ t('landing.trustSsl') }}</span>
          </div>
          <div class="trust-pill">
            <van-icon name="certificate" class="trust-ico" />
            <span>{{ t('landing.trustVirus') }}</span>
          </div>
        </div>
      </section>

      <!-- 横滑游戏截图预览 -->
      <section class="store-section">
        <div class="store-section-head">
          <h2 class="store-section-title">{{ t('landing.screenshotsTitle') }}</h2>
          <span class="store-section-hint">{{ t('landing.screenshotsHint') }}</span>
        </div>
        <div class="store-screenshots">
          <button
            v-for="(shot, idx) in screenshotList"
            :key="`${shot}-${idx}`"
            type="button"
            class="store-shot-card tap-press"
            @click="previewScreenshot(idx)"
          >
            <img :src="shot" :alt="t('landing.shotAlt', { index: idx + 1 })" class="store-shot-img" @error="onImgFallback" />
            <span class="store-shot-badge">HD {{ idx + 1 }}</span>
          </button>
        </div>
      </section>

      <!-- 关于此应用 -->
      <section class="store-section">
        <h2 class="store-section-title">{{ t('landing.aboutTitle') }}</h2>
        <p class="store-about-desc">
          {{ pageData.subtitle || t('landing.aboutDefaultSub') }}
        </p>
        <div class="store-feature-chips">
          <span class="store-chip">{{ t('landing.chipFair') }}</span>
          <span class="store-chip">{{ t('landing.chipSupport') }}</span>
          <span class="store-chip">{{ t('landing.chipPayout') }}</span>
          <span class="store-chip">{{ t('landing.chipVip') }}</span>
        </div>
      </section>

      <!-- 评分与分布 -->
      <section class="store-section">
        <div class="store-section-head">
          <h2 class="store-section-title">{{ t('landing.ratingsTitle') }}</h2>
          <span class="store-section-hint">{{ t('landing.ratingsHint') }}</span>
        </div>
        <div class="store-rating-summary">
          <div class="store-rating-left">
            <div class="store-rating-big">{{ formattedRating }}</div>
            <div class="store-stars">★★★★★</div>
            <div class="store-rating-count">{{ t('landing.ratingsTotal') }}</div>
          </div>
          <div class="store-rating-bars">
            <div v-for="bar in ratingBars" :key="bar.star" class="rating-bar-row">
              <span class="rating-bar-num">{{ bar.star }}</span>
              <div class="rating-bar-track">
                <div class="rating-bar-fill" :style="{ width: `${bar.pct}%` }" />
              </div>
            </div>
          </div>
        </div>

        <!-- 玩家真实评论卡片 -->
        <div class="store-reviews">
          <article
            v-for="(rev, idx) in reviewList"
            :key="`${rev.user}-${idx}`"
            class="store-review-card"
          >
            <div class="review-head">
              <div class="review-avatar" :class="`av-${idx % 3}`">
                {{ getAvatarChar(rev.user) }}
              </div>
              <div class="review-meta">
                <div class="review-user">{{ rev.user }}</div>
                <div class="review-sub">
                  <span class="review-stars">{{ '★'.repeat(Math.min(5, Math.max(1, rev.score))) }}</span>
                  <span class="review-time">{{ rev.time || t('landing.recentReview') }}</span>
                </div>
              </div>
              <span class="review-verified-badge">{{ t('landing.verifiedPlayer') }}</span>
            </div>
            <p class="review-content">{{ rev.content }}</p>
            <div class="review-foot">{{ t('landing.helpfulCount', { count: 18 + idx * 17 }) }}</div>
          </article>
        </div>
      </section>

      <!-- 合规声明底部留白 -->
      <footer class="store-footer">
        <div>{{ t('landing.complianceNotice') }}</div>
        <div class="store-footer-ch">{{ t('landing.sourcePrefix') }}{{ effectiveChannel === 'default' ? t('landing.officialChannel') : effectiveChannel }}</div>
      </footer>

      <!-- 吸底主按钮 -->
      <div class="sticky-cta store-sticky-cta">
        <div class="store-sticky-info">
          <img :src="resolvedIcon" :alt="pageData.title" class="store-sticky-icon" @error="onImgFallback" />
          <div class="store-sticky-text">
            <div class="store-sticky-name">{{ pageData.title }}</div>
            <div class="store-sticky-sub">{{ formattedRating }} ★ · {{ pageData.downloadText || t('landing.defaultDownloads') }}</div>
          </div>
        </div>
        <button
          type="button"
          class="store-sticky-btn tap-press"
          :disabled="clicking"
          @click="handleCtaClick"
        >
          {{ clicking ? t('landing.redirecting') : pageData.ctaText || t('landing.installFree') }}
        </button>
      </div>
    </div>

    <!-- ==================== 模板 2：首充领彩金页（BONUS_CLAIM） ==================== -->
    <div v-else-if="normalizedTemplate === 'BONUS_CLAIM'" class="bonus-page">
      <div class="bonus-hero">
        <div class="bonus-hero-glow" />
        <div class="bonus-badge">{{ t('landing.bonusBadge') }}</div>
        <h1 class="bonus-title gold-text">{{ pageData.title }}</h1>
        <p class="bonus-subtitle">
          {{ pageData.subtitle || t('landing.bonusDefaultSub') }}
        </p>

        <div class="bonus-highlight-box">
          <div class="bonus-rate-label">{{ t('landing.bonusRateLabel') }}</div>
          <div class="bonus-rate-val mono-num gold-text">100%</div>
          <div class="bonus-rate-desc">{{ t('landing.bonusRateDesc') }}</div>
        </div>

        <button
          type="button"
          class="gold-cta-btn tap-press"
          :disabled="clicking"
          @click="handleCtaClick"
        >
          {{ clicking ? t('landing.redirecting') : pageData.ctaText || t('landing.bonusCta') }}
        </button>
      </div>

      <!-- 核心福利卡片 -->
      <section class="bonus-section">
        <h2 class="bg-section-title">{{ t('landing.bonusPerksTitle') }}</h2>
        <div class="bonus-grid">
          <div v-for="perk in bonusPerks" :key="perk.title" class="bonus-perk-card gold-card">
            <div class="perk-icon">{{ perk.icon }}</div>
            <div class="perk-title">{{ perk.title }}</div>
            <div class="perk-desc">{{ perk.desc }}</div>
          </div>
        </div>
      </section>

      <!-- 三步领奖流程 -->
      <section class="bonus-section">
        <h2 class="bg-section-title">{{ t('landing.bonusStepsTitle') }}</h2>
        <div class="bonus-steps gold-card">
          <div class="bonus-step">
            <span class="step-num mono-num">01</span>
            <div class="step-text">
              <strong>{{ t('landing.step1Title') }}</strong>
              <span>{{ t('landing.step1Sub') }}</span>
            </div>
          </div>
          <div class="bonus-step">
            <span class="step-num mono-num">02</span>
            <div class="step-text">
              <strong>{{ t('landing.step2Title') }}</strong>
              <span>{{ t('landing.step2Sub') }}</span>
            </div>
          </div>
          <div class="bonus-step">
            <span class="step-num mono-num">03</span>
            <div class="step-text">
              <strong>{{ t('landing.step3Title') }}</strong>
              <span>{{ t('landing.step3Sub') }}</span>
            </div>
          </div>
        </div>
      </section>

      <!-- 活动展示图 -->
      <section v-if="screenshotList.length > 0" class="bonus-section">
        <h2 class="bg-section-title">{{ t('landing.eventsPreviewTitle') }}</h2>
        <div class="bonus-shots">
          <img
            v-for="(shot, idx) in screenshotList"
            :key="`${shot}-${idx}`"
            :src="shot"
            :alt="t('landing.shotAlt', { index: idx + 1 })"
            class="bonus-shot-img"
            @error="onImgFallback"
            @click="previewScreenshot(idx)"
          />
        </div>
      </section>

      <!-- 玩家反馈 -->
      <section v-if="reviewList.length > 0" class="bonus-section">
        <h2 class="bg-section-title">{{ t('landing.playerFeedbackTitle') }}</h2>
        <div class="bg-review-list">
          <div v-for="(rev, idx) in reviewList" :key="`${rev.user}-${idx}`" class="bg-review-card gold-card">
            <div class="bg-review-head">
              <span class="bg-review-user">{{ rev.user }}</span>
              <span class="bg-review-stars">{{ '★'.repeat(Math.min(5, Math.max(1, rev.score))) }}</span>
            </div>
            <p class="bg-review-content">{{ rev.content }}</p>
          </div>
        </div>
      </section>

      <footer class="store-footer" style="padding-bottom: 84px">
        <div class="store-footer-ch">{{ t('landing.adultNotice') }}</div>
      </footer>

      <div class="sticky-cta bg-sticky-cta">
        <button
          type="button"
          class="gold-cta-btn tap-press"
          :disabled="clicking"
          @click="handleCtaClick"
        >
          {{ clicking ? t('landing.redirecting') : pageData.ctaText || t('landing.bonusCta') }}
        </button>
      </div>
    </div>

    <!-- ==================== 模板 3：黑金尊享 VIP 品牌页（VIP_PROMO） ==================== -->
    <div v-else class="vip-page">
      <div class="vip-hero">
        <div class="vip-crown">♛</div>
        <div class="vip-club-tag">{{ t('landing.vipClubTag') }}</div>
        <h1 class="vip-title gold-text">{{ pageData.title }}</h1>
        <p class="vip-subtitle">
          {{ pageData.subtitle || t('landing.vipDefaultSub') }}
        </p>

        <div class="vip-hero-stats">
          <div class="vip-stat">
            <div class="vip-stat-val mono-num gold-text">1.00%</div>
            <div class="vip-stat-label">{{ t('landing.vipStatWash') }}</div>
          </div>
          <div class="vip-stat">
            <div class="vip-stat-val mono-num gold-text">VIP 0~10</div>
            <div class="vip-stat-label">{{ t('landing.vipStatTiers') }}</div>
          </div>
          <div class="vip-stat">
            <div class="vip-stat-val mono-num gold-text">24H</div>
            <div class="vip-stat-label">{{ t('landing.vipStatButler') }}</div>
          </div>
        </div>
      </div>

      <!-- VIP 核心权益 -->
      <section class="vip-section">
        <h2 class="bg-section-title">{{ t('landing.vipPrivilegesTitle') }}</h2>
        <div class="vip-privilege-list">
          <div v-for="item in vipPrivileges" :key="item.title" class="vip-priv-card gold-card">
            <div class="vip-priv-icon">{{ item.icon }}</div>
            <div class="vip-priv-body">
              <div class="vip-priv-title">{{ item.title }}</div>
              <div class="vip-priv-desc">{{ item.desc }}</div>
            </div>
          </div>
        </div>
      </section>

      <!-- VIP 0~10 等级阶梯亮点 -->
      <section class="vip-section">
        <h2 class="bg-section-title">{{ t('landing.vipGrowthTitle') }}</h2>
        <div class="vip-tier-grid">
          <div v-for="tier in vipTierHighlights" :key="tier.range" class="vip-tier-card">
            <div class="vip-tier-range mono-num gold-text">{{ tier.range }}</div>
            <div class="vip-tier-name">{{ tier.name }}</div>
            <div class="vip-tier-wash">{{ t('landing.vipWashPrefix') }}{{ tier.washRate }}</div>
            <div class="vip-tier-perk">{{ tier.perk }}</div>
          </div>
        </div>
      </section>

      <!-- 视觉展示 -->
      <section v-if="screenshotList.length > 0" class="vip-section">
        <div class="bonus-shots">
          <img
            v-for="(shot, idx) in screenshotList"
            :key="`${shot}-${idx}`"
            :src="shot"
            :alt="t('landing.shotAlt', { index: idx + 1 })"
            class="bonus-shot-img"
            @error="onImgFallback"
            @click="previewScreenshot(idx)"
          />
        </div>
      </section>

      <!-- 会员证言 -->
      <section v-if="reviewList.length > 0" class="vip-section">
        <h2 class="bg-section-title">{{ t('landing.vipReviewsTitle') }}</h2>
        <div class="bg-review-list">
          <div v-for="(rev, idx) in reviewList" :key="`${rev.user}-${idx}`" class="bg-review-card gold-card">
            <div class="bg-review-head">
              <span class="bg-review-user">{{ rev.user }}</span>
              <span class="bg-review-stars">{{ '★'.repeat(Math.min(5, Math.max(1, rev.score))) }}</span>
            </div>
            <p class="bg-review-content">{{ rev.content }}</p>
          </div>
        </div>
      </section>

      <footer class="store-footer" style="padding-bottom: 84px">
        <div class="store-footer-ch">{{ t('landing.adultNotice') }}</div>
      </footer>

      <div class="sticky-cta bg-sticky-cta">
        <button
          type="button"
          class="gold-cta-btn tap-press"
          :disabled="clicking"
          @click="handleCtaClick"
        >
          {{ clicking ? t('landing.redirecting') : pageData.ctaText || t('landing.vipJoinCta') }}
        </button>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { showImagePreview } from 'vant';
import { commonApi } from '@/api/common';
import type { LandingPageConfig, LandingReviewItem } from '@/api/types';
import { useI18n } from '@/shared/i18n';
import { usePwaInstall } from '@/shared/pwa/usePwaInstall';

const { t } = useI18n();
const { shouldShowInstallEntry, triggerPwaInstall } = usePwaInstall();

const route = useRoute();
const router = useRouter();

const loading = ref(true);
const clicking = ref(false);

const DEFAULT_FALLBACK_IMG = '/assets/banners/welcome.svg';

const FALLBACK_TEMPLATES: Record<string, LandingPageConfig> = {
  'store-main': {
    pageCode: 'store-main',
    pageName: '仿应用商店主投放页',
    templateType: 'APP_STORE_IMITATION',
    channelCode: 'default',
    title: 'Game Next · 黑金娱乐城',
    subtitle: '安全合规 · 极速出款 · 20+热门场馆',
    appIconUrl: '/assets/banners/welcome.svg',
    ratingScore: 4.9,
    downloadText: '500K+ 下载',
    developerName: 'Game Next Entertainment',
    screenshots: ['/assets/games/aviator.svg', '/assets/games/fortune-tiger.svg', '/assets/games/mines.svg'],
    reviews: [
      { user: '陈*明', score: 5, content: '开奖透明流畅，提现几分钟就到账，界面非常高级。', time: '2026-12-26' },
      { user: 'L**n', score: 5, content: '五大彩种和电子游戏齐全，新人首充福利很给力。', time: '2026-12-27' },
      { user: '王*强', score: 5, content: '客服响应快，掉单自助补单也很方便，推荐！', time: '2026-12-28' },
    ],
    ctaText: '免费安装 · 立即注册领礼金',
    targetUrl: '/login?tab=register',
  },
  'bonus-100': {
    pageCode: 'bonus-100',
    pageName: '首充100%彩金落地页',
    templateType: 'BONUS_CLAIM',
    channelCode: 'default',
    title: '新人专享 · 首充即送 100%',
    subtitle: '注册即享首充包赔兜底 + 每日签到豪礼',
    appIconUrl: '/assets/banners/welcome.svg',
    ratingScore: 4.9,
    downloadText: '限时福利活动',
    developerName: 'Game Next Official',
    screenshots: ['/assets/banners/welcome.svg', '/assets/banners/vip-bonus.svg'],
    reviews: [
      { user: '阿*', score: 5, content: '充100送100真的秒到账，还能领首充包赔！', time: '2026-12-28' },
      { user: '周*宇', score: 5, content: '福利活动非常丰富，提款速度也快。', time: '2026-12-28' },
    ],
    ctaText: '立即注册 · 领取首充礼金',
    targetUrl: '/login?tab=register',
  },
  'vip-blackgold': {
    pageCode: 'vip-blackgold',
    pageName: '黑金尊享VIP品牌页',
    templateType: 'VIP_PROMO',
    channelCode: 'default',
    title: 'Game Next 尊享黑金俱乐部',
    subtitle: 'VIP 0~10 高达 1.00% 实时洗码 · 专属周月俸禄',
    appIconUrl: '/assets/banners/vip-bonus.svg',
    ratingScore: 5.0,
    downloadText: 'VIP 尊享特权',
    developerName: 'Game Next VIP Club',
    screenshots: ['/assets/banners/vip-bonus.svg', '/assets/games/fortune-ox.svg'],
    reviews: [
      { user: 'VIP8老玩家', score: 5, content: '每周月俸禄和洗码自动到账，专属通道大额出款很稳。', time: '2026-12-27' },
    ],
    ctaText: '加入黑金俱乐部',
    targetUrl: '/login?tab=register',
  },
};

const pageCode = computed(() => String(route.params.code || 'store-main').trim());
const pageData = ref<LandingPageConfig>(FALLBACK_TEMPLATES['store-main']);

const normalizedTemplate = computed(() => {
  const raw = String(pageData.value.templateType || 'APP_STORE_IMITATION').toUpperCase();
  if (raw === 'BONUS_CLAIM' || raw === 'VIP_PROMO') return raw;
  return 'APP_STORE_IMITATION';
});

const effectiveChannel = computed(() => {
  const queryCh = typeof route.query.channel === 'string' ? route.query.channel.trim() : '';
  return queryCh || pageData.value.channelCode || 'default';
});

const formattedRating = computed(() => {
  const num = Number(pageData.value.ratingScore ?? 4.9);
  return Number.isFinite(num) && num > 0 ? num.toFixed(1) : '4.9';
});

const resolvedIcon = computed(() => pageData.value.appIconUrl || DEFAULT_FALLBACK_IMG);

function safeParseJsonArray<T>(raw?: string): T[] {
  if (!raw || typeof raw !== 'string') return [];
  try {
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

const screenshotList = computed<string[]>(() => {
  if (Array.isArray(pageData.value.screenshots) && pageData.value.screenshots.length > 0) {
    return pageData.value.screenshots;
  }
  const parsed = safeParseJsonArray<string>(pageData.value.screenshotsJson);
  if (parsed.length > 0) return parsed;
  return ['/assets/games/aviator.svg', '/assets/games/fortune-tiger.svg', '/assets/games/mines.svg'];
});

const reviewList = computed<Array<{ user: string; score: number; content: string; time?: string }>>(() => {
  const rawList: LandingReviewItem[] =
    Array.isArray(pageData.value.reviews) && pageData.value.reviews.length > 0
      ? pageData.value.reviews
      : safeParseJsonArray<LandingReviewItem>(pageData.value.reviewsJson);
  if (rawList.length > 0) {
    return rawList.map((item) => ({
      user: item.user || item.username || '匿名玩家',
      score: Number(item.score ?? item.rating ?? 5),
      content: item.content || '体验流畅，出款极速，强烈推荐！',
      time: item.time,
    }));
  }
  return [
    { user: '陈*明', score: 5, content: '开奖透明流畅，提现几分钟就到账，界面非常高级。', time: '2026-12-26' },
    { user: 'L**n', score: 5, content: '五大彩种和电子游戏齐全，新人首充福利很给力。', time: '2026-12-27' },
  ];
});

const ratingBars = [
  { star: 5, pct: 91 },
  { star: 4, pct: 6 },
  { star: 3, pct: 2 },
  { star: 2, pct: 0.7 },
  { star: 1, pct: 0.3 },
];

const bonusPerks = [
  { icon: '🎁', title: '首充 100% 翻倍', desc: '最高加赠丰厚彩金，充值即享' },
  { icon: '🛡️', title: '首充包赔兜底', desc: '新客专享安心体验，首单有保障' },
  { icon: '📅', title: '每日签到领礼金', desc: '连续签到阶梯递增，好礼不停' },
  { icon: '⚡', title: '极速出款秒到账', desc: '银联 / USDT 全天候自动审核' },
];

const vipPrivileges = [
  { icon: '💎', title: '高达 1.00% 实时洗码', desc: '投注即返，无上限随时一键领取到主钱包' },
  { icon: '👑', title: '升级礼金 & 周月俸禄', desc: '每升一级即享礼金，每周每月自动发放专属俸禄' },
  { icon: '🚀', title: '大额专属出款通道', desc: '优先审核极速放行，大额提现尊享 VIP 绿色通道' },
  { icon: '🎧', title: '1V1 专属黑金管家', desc: '7×24 小时在线服务，活动定制与专属回馈优先享' },
];

const vipTierHighlights = [
  { range: 'VIP 0~2', name: '尊享启航', washRate: '0.20%~0.40%', perk: '升级礼金 + 每日签到' },
  { range: 'VIP 3~5', name: '白银/黄金', washRate: '0.50%~0.65%', perk: '周俸禄解锁 + 专属客服' },
  { range: 'VIP 6~8', name: '铂金/钻石', washRate: '0.75%~0.85%', perk: '月俸禄翻倍 + 优先出款' },
  { range: 'VIP 9~10', name: '黑金至尊', washRate: '0.95%~1.00%', perk: '顶级洗码 + 专属大额通道' },
];

function getAvatarChar(name: string): string {
  return (name || 'V').trim().slice(0, 1).toUpperCase();
}

function onImgFallback(event: Event): void {
  const img = event.target as HTMLImageElement | null;
  if (img && !img.src.endsWith(DEFAULT_FALLBACK_IMG)) {
    img.src = DEFAULT_FALLBACK_IMG;
  }
}

function previewScreenshot(startIndex: number): void {
  showImagePreview({
    images: screenshotList.value,
    startPosition: startIndex,
    closeable: true,
  });
}

function buildTargetUrlWithChannel(rawTarget?: string): string {
  const baseTarget = (rawTarget || pageData.value.targetUrl || '/login?tab=register').trim();
  const channel = effectiveChannel.value;

  try {
    const isExternal = /^https?:\/\//i.test(baseTarget);
    const url = new URL(baseTarget, window.location.origin);
    if (!url.searchParams.has('channel')) {
      url.searchParams.set('channel', channel);
    }
    return isExternal ? url.toString() : `${url.pathname}${url.search}${url.hash}`;
  } catch {
    const sep = baseTarget.includes('?') ? '&' : '?';
    return `${baseTarget}${sep}channel=${encodeURIComponent(channel)}`;
  }
}

async function fetchLandingData(code: string): Promise<void> {
  loading.value = true;
  try {
    const res = await commonApi.getLandingPage(code);
    if (res && res.title) {
      pageData.value = res;
      document.title = `${res.title} - 官方下载`;
      return;
    }
  } catch {
    // 后端未配置或异常时自动降级为匹配编码的内置高转化模板
  } finally {
    loading.value = false;
  }
  const fallback = FALLBACK_TEMPLATES[code] ?? {
    ...FALLBACK_TEMPLATES['store-main'],
    pageCode: code,
  };
  pageData.value = fallback;
  document.title = `${fallback.title} - 官方下载`;
}

async function handleCtaClick(): Promise<void> {
  if (clicking.value) return;
  clicking.value = true;
  let serverTargetUrl: string | undefined;
  try {
    const reportPromise = commonApi
      .reportLandingClick(pageCode.value, { channel: effectiveChannel.value })
      .then((res) => {
        serverTargetUrl = res?.targetUrl;
      })
      .catch(() => {
        // 埋点上报失败绝不阻断用户注册/下载转化
      });
    await Promise.race([
      reportPromise,
      new Promise((resolve) => window.setTimeout(resolve, 800)),
    ]);

    const finalUrl = buildTargetUrlWithChannel(serverTargetUrl || pageData.value.targetUrl);
    if (/^https?:\/\//i.test(finalUrl)) {
      window.location.href = finalUrl;
    } else {
      await router.push(finalUrl);
    }
  } finally {
    clicking.value = false;
  }
}

watch(
  () => route.params.code,
  (nextCode) => {
    if (typeof nextCode === 'string' && nextCode.trim()) {
      void fetchLandingData(nextCode.trim());
    }
  },
);

onMounted(() => {
  void fetchLandingData(pageCode.value);
});
</script>

<style scoped>
.landing-root {
  min-height: 100vh;
  width: 100%;
  position: relative;
}

.landing-loading {
  min-height: 100vh;
  display: flex;
  align-items: center;
  justify-content: center;
  background: var(--bg-shell);
}

/* ==================== 模板 1：仿 Google Play 应用商店下载页 ==================== */
.store-page {
  min-height: 100vh;
  background: #ffffff;
  color: #202124;
  padding-bottom: calc(88px + var(--safe-bottom));
  font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, 'PingFang SC', sans-serif;
}

.store-topbar {
  position: sticky;
  top: 0;
  z-index: 40;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 16px;
  background: rgba(255, 255, 255, 0.96);
  border-bottom: 1px solid #e8eaed;
  backdrop-filter: blur(8px);
}

.store-brand {
  display: flex;
  align-items: center;
  gap: 6px;
}

.store-brand-badge {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 22px;
  height: 22px;
  border-radius: 5px;
  background: linear-gradient(135deg, #34a853 0%, #01875f 100%);
  color: #ffffff;
  font-size: 11px;
  font-weight: 700;
}

.store-brand-text {
  font-size: 15px;
  font-weight: 700;
  color: #3c4043;
}

.store-brand-verified {
  padding: 1px 6px;
  border-radius: 999px;
  font-size: 10px;
  color: #01875f;
  background: #e6f4ea;
  font-weight: 600;
}

.store-topbar-right {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 11px;
  color: #01875f;
  font-weight: 600;
}

.store-shield-ico {
  font-size: 14px;
}

.store-hero {
  padding: 18px 16px 14px;
  border-bottom: 8px solid #f1f3f4;
}

.store-app-row {
  display: flex;
  align-items: center;
  gap: 14px;
}

.store-icon-wrap {
  position: relative;
  width: 72px;
  height: 72px;
  flex-shrink: 0;
}

.store-app-icon {
  width: 100%;
  height: 100%;
  border-radius: 16px;
  object-fit: cover;
  box-shadow: 0 4px 12px rgba(0, 0, 0, 0.14);
  background: var(--bg-elevated);
}

.store-icon-check {
  position: absolute;
  right: -4px;
  bottom: -4px;
  width: 22px;
  height: 22px;
  border-radius: 50%;
  background: #01875f;
  color: #ffffff;
  font-size: 12px;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
  border: 2px solid #ffffff;
}

.store-app-meta {
  flex: 1;
  min-width: 0;
}

.store-app-title {
  margin: 0;
  font-size: 19px;
  font-weight: 700;
  color: #202124;
  line-height: 1.25;
}

.store-dev-name {
  margin-top: 3px;
  font-size: 13px;
  font-weight: 600;
  color: #01875f;
}

.store-app-tags {
  margin-top: 6px;
  display: flex;
  flex-wrap: wrap;
  gap: 5px;
}

.store-mini-tag {
  padding: 2px 7px;
  border-radius: 4px;
  font-size: 10px;
  color: #5f6368;
  background: #f1f3f4;
}

.store-mini-tag.is-green {
  color: #01875f;
  background: #e6f4ea;
  font-weight: 600;
}

.store-metrics-bar {
  margin: 18px 0 16px;
  display: flex;
  align-items: center;
  justify-content: space-around;
}

.store-metric {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 3px;
}

.store-metric-val {
  font-size: 14px;
  font-weight: 700;
  color: #202124;
}

.store-metric-val.age-badge {
  padding: 0 5px;
  border: 1.5px solid #202124;
  border-radius: 3px;
  font-size: 11px;
  line-height: 16px;
}

.store-metric-label {
  font-size: 11px;
  color: #5f6368;
}

.store-metric-divider {
  width: 1px;
  height: 24px;
  background: #dadce0;
}

.store-install-btn {
  width: 100%;
  height: 44px;
  border: none;
  border-radius: 999px;
  background: #01875f;
  color: #ffffff;
  font-size: 15px;
  font-weight: 700;
  cursor: pointer;
  box-shadow: 0 4px 12px rgba(1, 135, 95, 0.28);
}

.store-install-btn:disabled {
  opacity: 0.7;
}

.store-trust-strip {
  margin-top: 12px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  padding: 8px 10px;
  border-radius: 8px;
  background: #f8f9fa;
  border: 1px solid #e8eaed;
}

.trust-pill {
  display: flex;
  align-items: center;
  gap: 3px;
  font-size: 11px;
  color: #3c4043;
}

.trust-ico {
  color: #01875f;
  font-size: 13px;
}

.store-section {
  padding: 16px;
  border-bottom: 1px solid #f1f3f4;
}

.store-section-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.store-section-title {
  margin: 0;
  font-size: 16px;
  font-weight: 700;
  color: #202124;
}

.store-section-hint {
  font-size: 11px;
  color: #5f6368;
}

.store-screenshots {
  display: flex;
  gap: 10px;
  overflow-x: auto;
  padding-bottom: 4px;
}

.store-shot-card {
  position: relative;
  flex: 0 0 132px;
  height: 204px;
  padding: 0;
  border: 1px solid #e8eaed;
  border-radius: 12px;
  overflow: hidden;
  background: var(--bg-elevated);
  cursor: pointer;
}

.store-shot-img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  background: var(--bg-card);
  display: block;
}

.store-shot-badge {
  position: absolute;
  left: 6px;
  bottom: 6px;
  padding: 2px 6px;
  border-radius: 4px;
  background: var(--overlay-bg);
  color: #ffffff;
  font-size: 10px;
}

.store-about-desc {
  margin: 8px 0 12px;
  font-size: 13px;
  line-height: 1.6;
  color: #3c4043;
}

.store-feature-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.store-chip {
  padding: 5px 12px;
  border-radius: 999px;
  border: 1px solid #dadce0;
  font-size: 12px;
  color: #3c4043;
  background: #ffffff;
}

.store-rating-summary {
  display: flex;
  align-items: center;
  gap: 16px;
  margin-bottom: 16px;
}

.store-rating-left {
  display: flex;
  flex-direction: column;
  align-items: center;
  min-width: 82px;
}

.store-rating-big {
  font-size: 40px;
  font-weight: 700;
  line-height: 1;
  color: #202124;
}

.store-stars {
  margin-top: 4px;
  font-size: 12px;
  color: #01875f;
  letter-spacing: 1px;
}

.store-rating-count {
  margin-top: 3px;
  font-size: 10px;
  color: #5f6368;
}

.store-rating-bars {
  flex: 1;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.rating-bar-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.rating-bar-num {
  width: 10px;
  font-size: 11px;
  color: #5f6368;
}

.rating-bar-track {
  flex: 1;
  height: 7px;
  border-radius: 999px;
  background: #e8eaed;
  overflow: hidden;
}

.rating-bar-fill {
  height: 100%;
  border-radius: 999px;
  background: #01875f;
}

.store-reviews {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.store-review-card {
  padding: 12px;
  border-radius: 12px;
  background: #f8f9fa;
  border: 1px solid #e8eaed;
}

.review-head {
  display: flex;
  align-items: center;
  gap: 10px;
}

.review-avatar {
  width: 32px;
  height: 32px;
  border-radius: 50%;
  color: #ffffff;
  font-weight: 700;
  font-size: 14px;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.review-avatar.av-0 {
  background: #01875f;
}
.review-avatar.av-1 {
  background: #1a73e8;
}
.review-avatar.av-2 {
  background: #e37400;
}

.review-meta {
  flex: 1;
  min-width: 0;
}

.review-user {
  font-size: 13px;
  font-weight: 600;
  color: #202124;
}

.review-sub {
  display: flex;
  align-items: center;
  gap: 6px;
  margin-top: 2px;
}

.review-stars {
  font-size: 11px;
  color: #01875f;
}

.review-time {
  font-size: 11px;
  color: #5f6368;
}

.review-verified-badge {
  font-size: 10px;
  color: #01875f;
  background: #e6f4ea;
  padding: 2px 6px;
  border-radius: 999px;
}

.review-content {
  margin: 8px 0 6px;
  font-size: 13px;
  line-height: 1.55;
  color: #3c4043;
}

.review-foot {
  font-size: 11px;
  color: #80868b;
}

.store-footer {
  padding: 18px 16px;
  text-align: center;
  font-size: 11px;
  color: #80868b;
  line-height: 1.6;
}

.store-footer-ch {
  margin-top: 2px;
  color: #9aa0a6;
}

.sticky-cta {
  position: fixed;
  left: 50%;
  transform: translateX(-50%);
  bottom: 0;
  width: 100%;
  max-width: var(--shell-max-width, 430px);
  z-index: 30;
}

.store-sticky-cta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 10px 14px calc(10px + var(--safe-bottom));
  background: rgba(255, 255, 255, 0.98);
  border-top: 1px solid #dadce0;
  box-shadow: 0 -4px 16px rgba(0, 0, 0, 0.08);
}

.store-sticky-info {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  flex: 1;
}

.store-sticky-icon {
  width: 38px;
  height: 38px;
  border-radius: 9px;
  object-fit: cover;
  flex-shrink: 0;
}

.store-sticky-text {
  min-width: 0;
}

.store-sticky-name {
  font-size: 13px;
  font-weight: 700;
  color: #202124;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.store-sticky-sub {
  font-size: 11px;
  color: #5f6368;
}

.store-sticky-btn {
  flex-shrink: 0;
  padding: 0 16px;
  height: 38px;
  border: none;
  border-radius: 999px;
  background: #01875f;
  color: #ffffff;
  font-size: 13px;
  font-weight: 700;
  cursor: pointer;
}

/* ==================== 模板 2：首充领彩金页（BONUS_CLAIM） ==================== */
.bonus-page {
  min-height: 100vh;
  background: var(--gold-card-gradient);
  padding-bottom: calc(92px + var(--safe-bottom));
}

.bonus-hero {
  position: relative;
  padding: 36px 20px 26px;
  text-align: center;
  overflow: hidden;
}

.bonus-hero-glow {
  position: absolute;
  top: -60px;
  left: 50%;
  transform: translateX(-50%);
  width: 280px;
  height: 180px;
  background: radial-gradient(circle, rgba(212, 175, 55, 0.35) 0%, transparent 70%);
  pointer-events: none;
}

.bonus-badge {
  position: relative;
  display: inline-block;
  padding: 5px 14px;
  border-radius: 999px;
  font-size: 12px;
  font-weight: 600;
  color: var(--gold-light);
  background: rgba(212, 175, 55, 0.14);
  border: 1px solid rgba(212, 175, 55, 0.45);
}

.bonus-title {
  position: relative;
  margin: 16px 0 8px;
  font-size: 26px;
  font-weight: 900;
  line-height: 1.25;
}

.bonus-subtitle {
  position: relative;
  margin: 0;
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.5;
}

.bonus-highlight-box {
  position: relative;
  margin: 22px auto 20px;
  padding: 20px 16px;
  border-radius: 18px;
  background: var(--gold-card-gradient);
  border: 1px solid rgba(212, 175, 55, 0.45);
  box-shadow: 0 12px 28px rgba(0, 0, 0, 0.35);
}

.bonus-rate-label {
  font-size: 12px;
  color: var(--text-secondary);
  letter-spacing: 1px;
}

.bonus-rate-val {
  margin: 6px 0;
  font-size: 48px;
  font-weight: 900;
  line-height: 1;
}

.bonus-rate-desc {
  font-size: 12px;
  color: var(--gold-light);
}

.gold-cta-btn {
  width: 100%;
  height: 46px;
  border: none;
  border-radius: 999px;
  background: linear-gradient(135deg, #f4dc8f 0%, #d4af37 55%, #a67c1e 100%);
  color: #141006;
  font-size: 15px;
  font-weight: 800;
  cursor: pointer;
  box-shadow: 0 8px 20px rgba(212, 175, 55, 0.32);
}

.bonus-section,
.vip-section {
  padding: 0 16px 20px;
}

.bg-section-title {
  margin: 0 0 12px;
  font-size: 15px;
  font-weight: 700;
  color: var(--gold-light);
}

.bonus-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.bonus-perk-card {
  padding: 14px 12px;
  text-align: center;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 6px;
}

.perk-icon {
  font-size: 24px;
}

.perk-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
}

.perk-desc {
  font-size: 11px;
  color: var(--text-secondary);
  line-height: 1.4;
}

.bonus-steps {
  padding: 14px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.bonus-step {
  display: flex;
  align-items: center;
  gap: 12px;
}

.step-num {
  width: 34px;
  height: 34px;
  border-radius: 10px;
  background: rgba(212, 175, 55, 0.16);
  border: 1px solid rgba(212, 175, 55, 0.38);
  color: var(--gold-light);
  font-size: 13px;
  font-weight: 800;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
}

.step-text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 12px;
  color: var(--text-secondary);
}

.step-text strong {
  font-size: 13px;
  color: var(--text-primary);
}

.bonus-shots {
  display: flex;
  gap: 10px;
  overflow-x: auto;
}

.bonus-shot-img {
  flex: 0 0 210px;
  height: 120px;
  border-radius: 12px;
  object-fit: cover;
  border: 1px solid rgba(212, 175, 55, 0.28);
  cursor: pointer;
}

.bg-review-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.bg-review-card {
  padding: 12px 14px;
}

.bg-review-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.bg-review-user {
  font-size: 13px;
  font-weight: 700;
  color: var(--text-primary);
}

.bg-review-stars {
  font-size: 12px;
  color: var(--gold-light);
}

.bg-review-content {
  margin: 0;
  font-size: 12px;
  line-height: 1.5;
  color: var(--text-secondary);
}

.bg-sticky-cta {
  padding: 12px 16px calc(12px + var(--safe-bottom));
  background: var(--header-bg);
  border-top: 1px solid rgba(212, 175, 55, 0.28);
  backdrop-filter: blur(8px);
}

/* ==================== 模板 3：黑金尊享 VIP 品牌页（VIP_PROMO） ==================== */
.vip-page {
  min-height: 100vh;
  background: var(--bg-shell);
  padding-bottom: calc(92px + var(--safe-bottom));
}

.vip-hero {
  padding: 40px 20px 28px;
  text-align: center;
}

.vip-crown {
  font-size: 40px;
  color: var(--gold-light);
  text-shadow: 0 0 24px rgba(212, 175, 55, 0.6);
  line-height: 1;
}

.vip-club-tag {
  margin-top: 8px;
  font-size: 11px;
  letter-spacing: 3px;
  color: var(--gold-primary);
  font-weight: 700;
}

.vip-title {
  margin: 12px 0 8px;
  font-size: 26px;
  font-weight: 900;
  line-height: 1.25;
}

.vip-subtitle {
  margin: 0;
  font-size: 13px;
  color: var(--text-secondary);
  line-height: 1.5;
}

.vip-hero-stats {
  margin-top: 22px;
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 8px;
}

.vip-stat {
  padding: 12px 6px;
  border-radius: 12px;
  background: rgba(212, 175, 55, 0.08);
  border: 1px solid rgba(212, 175, 55, 0.28);
}

.vip-stat-val {
  font-size: 16px;
  font-weight: 800;
}

.vip-stat-label {
  margin-top: 4px;
  font-size: 10px;
  color: var(--text-secondary);
}

.vip-privilege-list {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.vip-priv-card {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px 14px;
}

.vip-priv-icon {
  width: 42px;
  height: 42px;
  border-radius: 12px;
  background: rgba(212, 175, 55, 0.14);
  border: 1px solid rgba(212, 175, 55, 0.3);
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 20px;
  flex-shrink: 0;
}

.vip-priv-body {
  flex: 1;
  min-width: 0;
}

.vip-priv-title {
  font-size: 14px;
  font-weight: 700;
  color: var(--gold-light);
}

.vip-priv-desc {
  margin-top: 3px;
  font-size: 12px;
  color: var(--text-secondary);
  line-height: 1.4;
}

.vip-tier-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.vip-tier-card {
  padding: 12px;
  border-radius: 12px;
  background: var(--gold-card-gradient);
  border: 1px solid rgba(212, 175, 55, 0.25);
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.vip-tier-range {
  font-size: 14px;
  font-weight: 800;
}

.vip-tier-name {
  font-size: 12px;
  font-weight: 600;
  color: var(--text-primary);
}

.vip-tier-wash {
  font-size: 11px;
  color: #5be0a8;
  font-weight: 600;
}

.vip-tier-perk {
  font-size: 11px;
  color: var(--text-muted);
}

.store-pwa-btn {
  margin-top: 10px;
  width: 100%;
  height: 40px;
  border-radius: 10px;
  border: 1px solid #01875f;
  background: rgba(1, 135, 95, 0.08);
  color: #016b4c;
  font-size: 13px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  cursor: pointer;
}
</style>
