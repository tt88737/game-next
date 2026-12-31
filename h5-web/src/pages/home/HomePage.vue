<template>
  <van-pull-refresh v-model="refreshing" @refresh="onPullRefresh">
    <div class="home-page">
      <app-skeleton v-if="initialLoading" variant="home" />
      <template v-else>
        <header class="home-header" style="order: -2">
          <div class="brand-left">
            <img
              v-if="brand.siteLogoUrl"
              :src="brand.siteLogoUrl"
              :alt="siteName"
              class="brand-logo-img"
              style="width:32px;height:32px;border-radius:8px;object-fit:cover;flex-shrink:0"
            />
            <span v-else class="brand-crown">♛</span>
            <div>
              <div class="brand-name gold-text">{{ siteName }}</div>
              <div class="brand-tag">{{ brand.brandTagline || t('home.brandTag') }}</div>
            </div>
          </div>

          <div class="header-actions">
            <button
              v-if="features.enableLiveChat"
              type="button"
              class="service-pill tap-press"
              :aria-label="t('home.onlineServiceBtn')"
              @click="openCustomerServicePopup"
            >
              <van-icon name="chat-o" />
            </button>
            <button type="button" class="lang-pill tap-press" @click="handleToggleLocale">
              <van-icon name="exchange" />
              <span>{{ currentLocaleShortLabel }}</span>
            </button>
            <button type="button" class="user-pill tap-press" @click="goPage('/profile')">
              <van-icon name="manager-o" />
              <span class="user-pill__text">{{ displayName }}</span>
            </button>
          </div>
        </header>

        <section v-if="shouldShowHomeBanner && features.enablePwaBanner" class="pwa-home-banner" style="order: -1">
          <img :src="brand.pwaIcon192Url || '/icons/icon-192.png'" :alt="siteName" class="pwa-home-banner__icon" />
          <div class="pwa-home-banner__body">
            <div class="pwa-home-banner__title">{{ t('home.pwaTitle') }}</div>
            <div class="pwa-home-banner__sub">{{ t('home.pwaSub') }}</div>
          </div>
          <button type="button" class="pwa-home-banner__btn tap-press" @click="triggerPwaInstall">
            {{ t('home.pwaInstallBtn') }}
          </button>
          <button
            type="button"
            class="pwa-home-banner__close"
            :aria-label="t('home.pwaDismissAria')"
            @click="dismissInstallBanner"
          >
            <van-icon name="cross" />
          </button>
        </section>

    <section v-if="isHomeSectionVisible('banner')" class="section-block banner-section" :style="{ order: getHomeSectionOrder('banner') }">
      <van-swipe class="home-banner-swipe" :autoplay="4500" indicator-color="#d4af37">
        <van-swipe-item
          v-for="item in displayBanners"
          :key="item.id"
          class="banner-swipe-item"
          @click="handleBannerClick(item)"
        >
          <div class="banner-card">
            <img
              v-if="item.imageUrl && !failedBannerImages[String(item.id)]"
              :src="item.imageUrl"
              :alt="item.title"
              class="banner-img"
              @error="onBannerImgError(item.id)"
            />
            <div v-else class="banner-fallback">
              <div class="banner-fallback__badge">♛ {{ siteName }}</div>
              <div class="banner-fallback__title">{{ item.title }}</div>
              <div class="banner-fallback__sub">
                {{ item.linkUrl ? t('home.bannerGo') : t('home.bannerDefaultSub') }}
              </div>
            </div>
          </div>
        </van-swipe-item>
      </van-swipe>
    </section>

    <section v-if="isHomeSectionVisible('notice')" class="section-block notice-section" :style="{ order: getHomeSectionOrder('notice') }">
      <div v-if="marqueeNotices.length > 0" class="notice-bar-wrap">
        <van-notice-bar
          left-icon="volume-o"
          background="var(--bg-card)"
          color="var(--gold-light)"
          :scrollable="false"
          class="home-notice-bar"
        >
          <van-swipe
            vertical
            class="notice-swipe"
            :autoplay="4000"
            :show-indicators="false"
          >
            <van-swipe-item
              v-for="item in marqueeNotices"
              :key="item.id"
              class="notice-swipe-item"
              @click="openNoticeDetail(item)"
            >
              <span class="notice-item-title">{{ item.title }}</span>
              <span class="notice-item-more">{{ t('home.noticeDetail') }}</span>
            </van-swipe-item>
          </van-swipe>
        </van-notice-bar>
      </div>
      <div v-else-if="!loadingNotices" class="notice-empty-bar">
        <van-icon name="volume-o" class="notice-empty-icon" />
        <span>{{ t('home.noNotice') }}</span>
      </div>
    </section>

    <section v-if="isHomeSectionVisible('jackpot')" class="section-block jackpot-section" :style="{ order: getHomeSectionOrder('jackpot') }">
      <div class="jackpot-banner gold-card">
        <div class="jackpot-banner__top">
          <div class="jackpot-pool-meta">
            <span class="jackpot-live-dot" />
            <span class="jackpot-pool-label">{{ t('home.jackpotLabel') }}</span>
          </div>
          <div class="jackpot-pool-value mono-num gold-text">
            {{ currencySymbol }} {{ formatJackpotPool(displayJackpotPool) }}
          </div>
        </div>
        <div v-if="jackpotWinners.length > 0" class="jackpot-ticker-row">
          <span class="jackpot-ticker-badge">🎉 {{ t('home.jackpotWinBadge') }}</span>
          <van-swipe
            vertical
            class="jackpot-ticker-swipe"
            :autoplay="3200"
            :show-indicators="false"
          >
            <van-swipe-item
              v-for="(winner, idx) in jackpotWinners"
              :key="String(winner.id ?? idx)"
              class="jackpot-ticker-item"
            >
              <span class="ticker-text">
                {{ t('home.jackpotCongratsPrefix') }}
                <strong class="ticker-user">{{ winner.usernameMasked || winner.accountMasked || 'vip***88' }}</strong>
                {{ t('home.jackpotWonIn', { game: winner.gameName || t('home.hotGame') }) }}
              </span>
              <span class="ticker-amount mono-num gold-text">
                {{ currencySymbol }} {{ formatJackpotAmount(winner.winAmount ?? winner.amount) }}
              </span>
            </van-swipe-item>
          </van-swipe>
        </div>
      </div>
    </section>

    <section v-if="isHomeSectionVisible('wallet')" class="section-block" :style="{ order: getHomeSectionOrder('wallet') }">
      <wallet-summary-card :wallet="wallet" :loading="loadingWallet" @refresh="refreshWallet" />
    </section>

    <section v-if="isHomeSectionVisible('quickGrid')" class="section-block" :style="{ order: getHomeSectionOrder('quickGrid') }">
      <div class="first-deposit-promo tap-press" @click="goPage('/recharge')">
        <div class="first-deposit-promo__left">
          <span class="first-deposit-promo__tag">{{ t('home.firstDepositTag') }}</span>
          <div class="first-deposit-promo__title">
            {{ t('home.firstDepositTitle') }}
          </div>
          <div class="first-deposit-promo__sub">
            {{ t('home.firstDepositSub', { symbol: currencySymbol }) }}
          </div>
        </div>
        <div class="first-deposit-promo__cta">
          <span>{{ t('home.firstDepositCta') }}</span>
          <van-icon name="arrow" />
        </div>
      </div>

      <div class="quick-grid">
        <button type="button" class="quick-item tap-press" @click="goPage('/recharge')">
          <div class="quick-icon is-gold">
            <van-icon name="balance-pay" />
          </div>
          <span class="quick-title">{{ t('home.rechargeTitle') }}</span>
          <span class="quick-desc">{{ t('home.rechargeDesc') }}</span>
        </button>

        <button type="button" class="quick-item tap-press" @click="goPage('/withdraw')">
          <div class="quick-icon">
            <van-icon name="cash-on-deliver" />
          </div>
          <span class="quick-title">{{ t('home.withdrawTitle') }}</span>
          <span class="quick-desc">{{ t('home.withdrawDesc') }}</span>
        </button>

        <button type="button" class="quick-item tap-press" @click="goPage('/activity')">
          <div class="quick-icon">
            <van-icon name="gift-o" />
          </div>
          <span class="quick-title">{{ t('home.activityTitle') }}</span>
          <span class="quick-desc">{{ t('home.activityDesc') }}</span>
        </button>

        <button type="button" class="quick-item tap-press" @click="goPage('/vip')">
          <div class="quick-icon">
            <van-icon name="vip-card-o" />
          </div>
          <span class="quick-title">{{ t('home.vipTitle') }}</span>
          <span class="quick-desc">{{ t('home.vipDesc') }}</span>
        </button>
      </div>
    </section>

    <section v-if="features.enableLottery && isHomeSectionVisible('lottery')" class="section-block" :style="{ order: getHomeSectionOrder('lottery') }">
      <div class="section-head">
        <h2 class="section-title">{{ t('home.lotterySectionTitle') }}</h2>
        <span class="section-tip">{{ t('home.lotterySectionTip') }}</span>
      </div>

      <div class="lottery-grid">
        <button
          v-for="item in lotteryEntries"
          :key="item.gameKind"
          type="button"
          class="lottery-card tap-press"
          @click="goLottery(item.gameKind)"
        >
          <div class="lottery-card__top">
            <span class="lottery-badge" :class="item.badgeClass">{{ item.tag }}</span>
            <van-icon name="arrow" class="lottery-arrow" />
          </div>
          <div class="lottery-card__title">{{ item.title }}</div>
          <div class="lottery-card__desc">{{ item.desc }}</div>
        </button>
      </div>
    </section>

    <section v-if="features.enableThirdGames && isHomeSectionVisible('thirdGames')" class="section-block" :style="{ order: getHomeSectionOrder('thirdGames') }">
      <div class="section-head">
        <h2 class="section-title">{{ t('home.hallSectionTitle') }}</h2>
        <span class="section-tip">{{ t('home.hallSectionTip') }}</span>
      </div>

      <div class="hall-filter">
        <van-search
          v-model="keyword"
          :placeholder="t('home.searchPlaceholder')"
          background="transparent"
          class="hall-search"
          @search="loadCatalog"
          @clear="loadCatalog"
        />

        <div class="category-tabs">
          <button
            v-for="cat in categoryOptions"
            :key="cat.value"
            type="button"
            class="cat-pill tap-press"
            :class="{ 'is-active': activeCategory === cat.value }"
            @click="selectCategory(cat.value)"
          >
            {{ cat.label }}
          </button>
        </div>
      </div>

      <app-skeleton v-if="loadingCatalog" variant="list" :rows="2" />

      <van-empty
        v-else-if="filteredGames.length === 0"
        :description="emptyGamesDescription"
        image-size="64"
      />

      <div v-else class="game-grid">
        <div
          v-for="game in filteredGames"
          :key="game.id || game.gameCode"
          role="button"
          tabindex="0"
          class="game-card tap-press"
          :class="{ 'is-maintenance': game.status !== 1 }"
          @click="handleOpenGame(game)"
        >
          <div class="game-card__cover">
            <img
              v-if="resolveGameCover(game) && !failedGameCovers[String(game.id || game.gameCode)]"
              :src="resolveGameCover(game)"
              :alt="game.gameName"
              class="cover-img"
              @error="onGameCoverError(game.id || game.gameCode)"
            />
            <div v-else class="cover-placeholder">{{ game.gameName.slice(0, 2).toUpperCase() }}</div>
            <button
              type="button"
              class="game-fav-btn tap-press"
              :class="{ 'is-fav': isFavoriteGame(game.gameCode) }"
              :aria-label="isFavoriteGame(game.gameCode) ? t('home.favoriteRemoved') : t('home.favoriteAdded')"
              @click.stop="handleToggleFavorite(game)"
            >
              <van-icon :name="isFavoriteGame(game.gameCode) ? 'star' : 'star-o'" />
            </button>
          </div>
          <div class="game-card__body">
            <div class="game-card__name">{{ game.gameName }}</div>
            <div class="game-card__meta">
              <span class="provider-tag">{{ formatCategory(game.categoryCode) }}</span>
              <span v-if="isSimGame(game)" class="meta-dot">·</span>
              <span v-if="isSimGame(game)">{{ t('home.officialOriginal') }}</span>
            </div>
            <div class="game-card__actions" @click.stop>
              <button
                type="button"
                class="game-action-btn tap-press is-secondary"
                :disabled="game.status !== 1"
                @click="handleDemoGame(game)"
              >
                {{ t('home.demoBtn') }}
              </button>
              <button
                type="button"
                class="game-action-btn tap-press is-primary"
                :disabled="game.status !== 1 || launchingGameCode === game.gameCode"
                @click="handleOpenGame(game)"
              >
                {{
                  launchingGameCode === game.gameCode
                    ? t('home.launchingBtn')
                    : t('home.playBtn')
                }}
              </button>
            </div>
          </div>
        </div>
      </div>
    </section>

    <section
      v-if="isHomeSectionVisible('partners') && sitePartners.length > 0"
      class="section-block partners-section"
      :style="{ order: getHomeSectionOrder('partners') }"
    >
      <div class="section-head">
        <h2 class="section-title">{{ t('home.partnersTitle') }}</h2>
      </div>
      <div class="partners-strip">
        <div
          v-for="p in sitePartners"
          :key="String(p.id)"
          class="partner-chip"
        >
          <img
            v-if="p.logoUrl"
            :src="p.logoUrl"
            :alt="p.name"
            class="partner-chip__img"
          />
          <span class="partner-chip__name">{{ p.name }}</span>
        </div>
      </div>
    </section>

    <game-sim-dialog
      v-model:show="simVisible"
      :game="selectedGame"
      :wallet-balance="wallet?.balance"
      @settled="refreshWallet"
    />

    <van-popup
      v-model:show="noticeVisible"
      round
      position="bottom"
      class="notice-popup"
    >
      <div v-if="activeNotice" class="notice-sheet">
        <div class="notice-sheet__head">
          <div class="notice-sheet__title">{{ activeNotice.title }}</div>
          <button type="button" class="notice-close-btn" @click="noticeVisible = false">
            <van-icon name="cross" />
          </button>
        </div>
        <div v-if="activeNotice.createTime" class="notice-sheet__time">
          {{ t('home.noticePublishTime') }}{{ formatDateTime(activeNotice.createTime) }}
        </div>
        <div class="notice-sheet__content">{{ activeNotice.content }}</div>
        <van-button round block type="primary" @click="noticeVisible = false">
          {{ t('home.popupClose') }}
        </van-button>
      </div>
    </van-popup>

    <van-popup
      v-model:show="popupNoticeVisible"
      round
      close-on-click-overlay
      class="image-notice-popup"
    >
      <div v-if="activePopupNotice" class="image-notice-card">
        <button
          type="button"
          class="image-notice-close"
          aria-label="close"
          @click="popupNoticeVisible = false"
        >
          <van-icon name="cross" />
        </button>
        <div v-if="activePopupNotice.imageUrl && !popupImageError" class="image-notice-media">
          <img
            :src="activePopupNotice.imageUrl"
            :alt="activePopupNotice.title"
            class="image-notice-img"
            @error="popupImageError = true"
          />
        </div>
        <div class="image-notice-body">
          <div class="image-notice-title">{{ activePopupNotice.title }}</div>
          <div v-if="activePopupNotice.content" class="image-notice-content">
            {{ activePopupNotice.content }}
          </div>
          <div class="image-notice-actions">
            <van-button round plain type="warning" size="small" @click="dismissPopupForever">
              {{ t('home.popupDismissForever') }}
            </van-button>
            <van-button round type="primary" size="small" @click="popupNoticeVisible = false">
              {{ t('home.popupClose') }}
            </van-button>
          </div>
        </div>
      </div>
    </van-popup>

    <customer-service-popup
      v-model:show="customerServiceVisible"
      :fallback-url="serviceUrl"
    />
      </template>
      <locale-picker-popup v-model:show="showLocalePicker" />
  </div>
  </van-pull-refresh>
</template>

<script setup lang="ts">
import { currencySymbol } from '@/shared/utils/currency';
import { computed, onMounted, onUnmounted, ref } from 'vue';
import { useRouter } from 'vue-router';
import { showConfirmDialog, showToast } from 'vant';
import { commonApi } from '@/api/common';
import { financeApi } from '@/api/finance';
import { fetchThirdMeta, gameApi } from '@/api/game';
import { fetchH5Banners, opsApi } from '@/api/ops';
import type {
  H5BannerItem,
  JackpotWinnerItem,
  LotteryGameKind,
  NoticeItem,
  ThirdCategoryMeta,
  ThirdGameItem,
  WalletInfo,
} from '@/api/types';
import { usePublicConfig } from '@/shared/config/publicConfig';
import { http } from '@/utils/http';
import LocalePickerPopup from '@/shared/ui/LocalePickerPopup.vue';
import { useI18n } from '@/shared/i18n';
import { hapticLight } from '@/shared/native/capacitorBridge';
import { usePwaInstall } from '@/shared/pwa/usePwaInstall';
import AppSkeleton from '@/shared/ui/AppSkeleton.vue';
import WalletSummaryCard from '@/shared/ui/WalletSummaryCard.vue';
import { formatDateTime } from '@/shared/utils/format';
import { useAuthStore } from '@/stores/auth';
import { ApiError } from '@/utils/http';
import CustomerServicePopup from '@/components/CustomerServicePopup.vue';
import GameSimDialog from './components/GameSimDialog.vue';

const router = useRouter();
const authStore = useAuthStore();
const { siteName, serviceUrl, brand, features, homeLayout } = usePublicConfig();
const sitePartners = ref<Array<{ id: string | number; name: string; logoUrl?: string; linkUrl?: string }>>([]);

async function loadSitePartners(): Promise<void> {
  try {
    const list = await http.get<Array<{ id: string | number; name: string; logoUrl?: string; linkUrl?: string }>>(
      '/h5/public/partners',
      { skipAuth: true },
    );
    sitePartners.value = Array.isArray(list) ? list : [];
  } catch {
    sitePartners.value = [];
  }
}
const { enabledLocales, currentLocaleShortLabel, toggleLocale, t } = useI18n();
const showLocalePicker = ref(false);

function isHomeSectionVisible(key: string): boolean {
  const found = homeLayout.value.find((s) => s.key === key);
  return found ? found.visible !== false : true;
}

function getHomeSectionOrder(key: string): number {
  const found = homeLayout.value.find((s) => s.key === key);
  return found ? found.sortOrder : 99;
}

function handleToggleLocale(): void {
  void hapticLight();
  if (enabledLocales.value.length > 2) {
    showLocalePicker.value = true;
    return;
  }
  toggleLocale();
  showToast(t('common.switchLangSuccess'));
}
const { shouldShowHomeBanner, triggerPwaInstall, dismissInstallBanner } = usePwaInstall();

const wallet = ref<WalletInfo | null>(null);
const loadingWallet = ref(false);
const initialLoading = ref(true);
const refreshing = ref(false);

const FAVORITES_CATEGORY = '__FAVORITES__';
const RECENT_CATEGORY = '__RECENT__';

const catalog = ref<ThirdGameItem[]>([]);
const loadingCatalog = ref(false);
const thirdCategories = ref<ThirdCategoryMeta[]>([]);
const favoriteCodes = ref<string[]>([]);
const recentCodes = ref<string[]>([]);
const togglingFavoriteCode = ref('');
const activeCategory = ref('');
const keyword = ref('');

const simVisible = ref(false);
const selectedGame = ref<ThirdGameItem | null>(null);
const launchingGameCode = ref('');

const DEFAULT_JACKPOT_POOL = 2688420.88;
const DEFAULT_JACKPOT_WINNERS: JackpotWinnerItem[] = [
  { id: 'w1', usernameMasked: 'vip***68', gameName: 'Fortune Tiger', winAmount: '1280.00' },
  { id: 'w2', usernameMasked: 'gold***19', gameName: 'Aviator', winAmount: '3650.00' },
  { id: 'w3', usernameMasked: 'luck***07', gameName: 'WinGo 30s', winAmount: '880.00' },
  { id: 'w4', usernameMasked: 'king***52', gameName: 'Mega Fishing', winAmount: '2140.00' },
];

const targetJackpotPool = ref(DEFAULT_JACKPOT_POOL);
const displayJackpotPool = ref(DEFAULT_JACKPOT_POOL);
const jackpotWinners = ref<JackpotWinnerItem[]>(DEFAULT_JACKPOT_WINNERS);
let jackpotRafId: number | null = null;
let jackpotTickTimer: ReturnType<typeof setInterval> | null = null;

const preferDemoMode = computed(() => {
  if (!authStore.isAuthenticated) return true;
  const bal = Number(wallet.value?.balance ?? 0);
  return !Number.isFinite(bal) || bal <= 0;
});

function animateJackpotTo(nextValue: number): void {
  if (typeof window === 'undefined') {
    displayJackpotPool.value = nextValue;
    return;
  }
  if (jackpotRafId !== null) {
    cancelAnimationFrame(jackpotRafId);
  }
  const startValue = displayJackpotPool.value;
  const diff = nextValue - startValue;
  const duration = 900;
  const startTime = performance.now();

  const step = (now: number): void => {
    const elapsed = now - startTime;
    const progress = Math.min(1, elapsed / duration);
    const eased = 1 - Math.pow(1 - progress, 3);
    displayJackpotPool.value = startValue + diff * eased;
    if (progress < 1) {
      jackpotRafId = requestAnimationFrame(step);
    } else {
      jackpotRafId = null;
    }
  };
  jackpotRafId = requestAnimationFrame(step);
}

function formatJackpotPool(val: number): string {
  return val.toLocaleString('en-US', {
    minimumFractionDigits: 2,
    maximumFractionDigits: 2,
  });
}

function formatJackpotAmount(val?: string | number): string {
  const num = Number(val ?? 0);
  return Number.isFinite(num)
    ? num.toLocaleString('en-US', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
    : '0.00';
}

async function loadJackpotTicker(): Promise<void> {
  try {
    const res = await commonApi.getJackpotTicker();
    const rawPool = Number(res?.poolAmount ?? res?.totalPool ?? res?.jackpotAmount ?? 0);
    if (Number.isFinite(rawPool) && rawPool > 0) {
      targetJackpotPool.value = rawPool;
      animateJackpotTo(rawPool);
    }
    const rawList = res?.winners ?? res?.records ?? res?.list ?? res?.items;
    if (Array.isArray(rawList) && rawList.length > 0) {
      jackpotWinners.value = rawList;
    }
  } catch {
    // 接口未就绪或网络异常时使用默认奖池与脱敏喜报兜底
  }
}

const DISMISSED_POPUP_STORAGE_KEY = 'game_next_dismissed_popup_notices';

const notices = ref<NoticeItem[]>([]);
const loadingNotices = ref(false);
const noticeVisible = ref(false);
const activeNotice = ref<NoticeItem | null>(null);
const popupNoticeVisible = ref(false);
const activePopupNotice = ref<NoticeItem | null>(null);
const popupImageError = ref(false);
const popupCheckedInSession = ref(false);
const customerServiceVisible = ref(false);

const marqueeNotices = computed<NoticeItem[]>(() => {
  const marquees = notices.value.filter((item) => item.noticeType === 'MARQUEE');
  if (marquees.length > 0) {
    return marquees;
  }
  return notices.value.filter((item) => item.noticeType !== 'POPUP_IMAGE');
});

const banners = ref<H5BannerItem[]>([]);
const failedBannerImages = ref<Record<string, boolean>>({});
const failedGameCovers = ref<Record<string, boolean>>({});

const DEFAULT_FALLBACK_BANNERS = computed<H5BannerItem[]>(() => [
  {
    id: 'default-blackgold-1',
    title: t('home.fallbackBanner1'),
    imageUrl: '/assets/banners/welcome.svg',
    linkUrl: '/recharge',
    sortOrder: 1,
  },
  {
    id: 'default-blackgold-2',
    title: t('home.fallbackBanner2'),
    imageUrl: '/assets/banners/vip-bonus.svg',
    linkUrl: '/vip',
    sortOrder: 2,
  },
]);

const LOCAL_GAME_COVER_MAP: Array<{ match: RegExp; src: string }> = [
  { match: /aviator|飞行/i, src: '/assets/games/aviator.svg' },
  { match: /tiger|虎/i, src: '/assets/games/fortune-tiger.svg' },
  { match: /mines|扫雷/i, src: '/assets/games/mines.svg' },
  { match: /crash|爆点/i, src: '/assets/games/crash.svg' },
  { match: /ox|牛/i, src: '/assets/games/fortune-ox.svg' },
  { match: /fish|捕鱼/i, src: '/assets/games/mega-fishing.svg' },
];

function resolveGameCover(game: ThirdGameItem): string {
  const raw = (game.coverUrl || '').trim();
  if (raw) return raw;
  const hay = `${game.gameCode || ''} ${game.gameName || ''}`;
  const found = LOCAL_GAME_COVER_MAP.find((item) => item.match.test(hay));
  return found?.src || '';
}

const displayBanners = computed<H5BannerItem[]>(() => {
  return banners.value.length > 0 ? banners.value : DEFAULT_FALLBACK_BANNERS.value;
});

const displayName = computed(() => {
  return authStore.profile?.nickname || authStore.profile?.account || t('home.defaultMemberName');
});

const lotteryEntries = computed<Array<{
  gameKind: LotteryGameKind;
  title: string;
  tag: string;
  desc: string;
  badgeClass: string;
}>>(() => [
  {
    gameKind: 'WINGO',
    title: 'WinGo',
    tag: '30s–10m',
    desc: t('home.lotteryWingoDesc'),
    badgeClass: 'is-green',
  },
  {
    gameKind: 'TRX_WINGO',
    title: 'TrxWinGo',
    tag: t('home.lotteryTrxTag'),
    desc: t('home.lotteryTrxDesc'),
    badgeClass: 'is-blue',
  },
  {
    gameKind: 'FIVE_D',
    title: '5D',
    tag: t('home.lotteryFiveDTag'),
    desc: t('home.lotteryFiveDDesc'),
    badgeClass: 'is-gold',
  },
  {
    gameKind: 'K3',
    title: 'K3',
    tag: t('home.lotteryK3Tag'),
    desc: t('home.lotteryK3Desc'),
    badgeClass: 'is-purple',
  },
  {
    gameKind: 'DRAGON_TIGER',
    title: t('lottery.dragonTigerLabel'),
    tag: t('home.lotteryDtTag'),
    desc: t('home.lotteryDtDesc'),
    badgeClass: 'is-red',
  },
]);

const categoryKeyMap: Record<string, string> = {
  CRASH: 'home.catCrash',
  SLOTS: 'home.catSlots',
  SLOT: 'home.catSlots',
  FISHING: 'home.catFishing',
  LIVE: 'home.catLive',
  TABLE: 'home.catTable',
  MINES: 'home.catMines',
};

function formatCategory(code?: string): string {
  if (!code) return t('home.catGeneral');
  const upper = code.toUpperCase();
  const matched = thirdCategories.value.find(
    (item) => (item.categoryCode || '').toUpperCase() === upper,
  );
  if (matched?.categoryName) return matched.categoryName;
  const key = categoryKeyMap[upper];
  return key ? t(key) : code;
}

const categoryOptions = computed(() => {
  const list: Array<{ label: string; value: string }> = [
    { label: t('home.allCategory'), value: '' },
    { label: t('home.favoritesTab'), value: FAVORITES_CATEGORY },
    { label: t('home.recentTab'), value: RECENT_CATEGORY },
  ];
  if (thirdCategories.value.length > 0) {
    const seen = new Set<string>();
    for (const item of thirdCategories.value) {
      const code = (item.categoryCode || '').trim();
      if (code && !seen.has(code)) {
        seen.add(code);
        list.push({
          label: item.categoryName || formatCategory(code),
          value: code,
        });
      }
    }
    return list;
  }

  const seen = new Set<string>();
  for (const item of catalog.value) {
    const code = (item.categoryCode || '').trim();
    if (code && !seen.has(code)) {
      seen.add(code);
      list.push({ label: formatCategory(code), value: code });
    }
  }
  return list;
});

const emptyGamesDescription = computed(() => {
  if (activeCategory.value === FAVORITES_CATEGORY) return t('home.emptyFavorites');
  if (activeCategory.value === RECENT_CATEGORY) return t('home.emptyRecent');
  return t('home.emptyGames');
});

function isFavoriteGame(gameCode: string): boolean {
  return favoriteCodes.value.includes(gameCode);
}

const filteredGames = computed(() => {
  const kw = keyword.value.trim().toLowerCase();
  const baseList = catalog.value.filter((item) => {
    const matchKw =
      !kw ||
      item.gameName.toLowerCase().includes(kw) ||
      item.gameCode.toLowerCase().includes(kw) ||
      item.providerCode.toLowerCase().includes(kw);
    if (!matchKw) return false;

    if (activeCategory.value === FAVORITES_CATEGORY) {
      return favoriteCodes.value.includes(item.gameCode);
    }
    if (activeCategory.value === RECENT_CATEGORY) {
      return recentCodes.value.includes(item.gameCode);
    }
    return !activeCategory.value || item.categoryCode === activeCategory.value;
  });

  if (activeCategory.value === RECENT_CATEGORY) {
    const orderMap = new Map(recentCodes.value.map((code, idx) => [code, idx]));
    return [...baseList].sort(
      (a, b) => (orderMap.get(a.gameCode) ?? Number.MAX_SAFE_INTEGER) - (orderMap.get(b.gameCode) ?? Number.MAX_SAFE_INTEGER),
    );
  }
  return baseList;
});

async function refreshWallet(): Promise<void> {
  if (loadingWallet.value) return;
  loadingWallet.value = true;
  const epochSnapshot = authStore.sessionEpoch;
  try {
    const [, walletData] = await Promise.all([
      authStore.profile ? Promise.resolve(authStore.profile) : authStore.fetchProfile(),
      financeApi.getWallet(),
    ]);
    if (epochSnapshot !== authStore.sessionEpoch) return;
    wallet.value = walletData;
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('home.loadWalletFail'));
  } finally {
    loadingWallet.value = false;
  }
}

async function loadThirdMeta(): Promise<void> {
  try {
    const meta = await fetchThirdMeta();
    const rawCats = Array.isArray(meta?.categories) ? meta.categories : [];
    thirdCategories.value = rawCats
      .filter((item) => item.status === undefined || item.status === 1)
      .slice()
      .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));

    if (
      activeCategory.value &&
      activeCategory.value !== FAVORITES_CATEGORY &&
      activeCategory.value !== RECENT_CATEGORY &&
      thirdCategories.value.length > 0 &&
      !thirdCategories.value.some((c) => c.categoryCode === activeCategory.value)
    ) {
      activeCategory.value = '';
    }
  } catch {
    // 元数据加载失败时保留基于游戏目录的本地兜底大类与编码展示
  }
}

async function loadCatalog(): Promise<void> {
  loadingCatalog.value = true;
  try {
    catalog.value = await gameApi.getThirdCatalog({
      keyword: keyword.value.trim() || undefined,
    });
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('home.loadCatalogFail'));
  } finally {
    loadingCatalog.value = false;
  }
}

async function loadFavoritesRecent(): Promise<void> {
  try {
    const res = await gameApi.getThirdFavoritesRecent();
    favoriteCodes.value = Array.isArray(res?.favoriteCodes) ? res.favoriteCodes : [];
    recentCodes.value = Array.isArray(res?.recentCodes) ? res.recentCodes : [];
  } catch {
    // 静默降级：收藏与最近游玩失败不影响大厅主列表展示
  }
}

async function handleToggleFavorite(game: ThirdGameItem): Promise<void> {
  void hapticLight();
  const code = game.gameCode;
  if (!code || togglingFavoriteCode.value === code) return;
  togglingFavoriteCode.value = code;
  const wasFavorite = isFavoriteGame(code);
  try {
    const res = await gameApi.toggleThirdFavorite({ gameCode: code });
    let nextFavorite = !wasFavorite;
    if (typeof res === 'boolean') {
      nextFavorite = res;
    } else if (res && typeof res === 'object') {
      if (typeof res.favorited === 'boolean') nextFavorite = res.favorited;
      else if (typeof res.favorite === 'boolean') nextFavorite = res.favorite;
      else if (typeof res.isFavorite === 'boolean') nextFavorite = res.isFavorite;
    }
    if (nextFavorite) {
      if (!favoriteCodes.value.includes(code)) {
        favoriteCodes.value = [code, ...favoriteCodes.value];
      }
      showToast(t('home.favoriteAdded'));
    } else {
      favoriteCodes.value = favoriteCodes.value.filter((item) => item !== code);
      showToast(t('home.favoriteRemoved'));
    }
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('common.operationFailed'));
  } finally {
    togglingFavoriteCode.value = '';
  }
}

function selectCategory(cat: string): void {
  void hapticLight();
  activeCategory.value = cat;
}

function goPage(path: string): void {
  void hapticLight();
  void router.push(path);
}

function goLottery(gameKind: LotteryGameKind): void {
  void hapticLight();
  void router.push({ path: '/lottery', query: { gameKind } });
}

function isSimGame(game: ThirdGameItem): boolean {
  return (game.providerCode || '').toUpperCase() === 'GAME_SIM';
}

async function handleDemoGame(game: ThirdGameItem): Promise<void> {
  void hapticLight();
  if (game.status !== 1) {
    showToast(t('home.gameMaintenanceDemo', { name: game.gameName }));
    return;
  }
  if (isSimGame(game) || !authStore.isAuthenticated) {
    selectedGame.value = game;
    simVisible.value = true;
    return;
  }
  if (launchingGameCode.value) return;
  launchingGameCode.value = game.gameCode;
  try {
    const res = await gameApi.launchThirdGame({
      gameCode: game.gameCode,
      mode: 'DEMO',
      device: 'H5',
      returnUrl: `${window.location.origin}/home`,
    });
    if (res?.launchUrl) {
      await router.push({
        path: '/game/play',
        query: {
          gameCode: res.gameCode || game.gameCode,
          gameName: `${res.gameName || game.gameName} (${t('home.demoBtn')})`,
          providerCode: res.providerCode || game.providerCode,
          launchUrl: res.launchUrl,
        },
      });
      return;
    }
    selectedGame.value = game;
    simVisible.value = true;
  } catch {
    // 三方试玩通道不可用时，无缝降级为 GameSimDialog 试玩体验
    selectedGame.value = game;
    simVisible.value = true;
  } finally {
    launchingGameCode.value = '';
  }
}

async function handleOpenGame(game: ThirdGameItem): Promise<void> {
  void hapticLight();
  if (game.status !== 1) {
    showToast(t('home.gameMaintenanceOpen', { name: game.gameName }));
    return;
  }
  if (isSimGame(game)) {
    selectedGame.value = game;
    simVisible.value = true;
    return;
  }
  if (launchingGameCode.value) return;
  launchingGameCode.value = game.gameCode;
  try {
    const res = await gameApi.launchThirdGame({
      gameCode: game.gameCode,
      mode: 'REAL',
      device: 'H5',
      returnUrl: `${window.location.origin}/home`,
    });
    if (!res?.launchUrl) {
      showToast(t('home.launchUrlMissing'));
      return;
    }
    await router.push({
      path: '/game/play',
      query: {
        gameCode: res.gameCode || game.gameCode,
        gameName: res.gameName || game.gameName,
        providerCode: res.providerCode || game.providerCode,
        launchUrl: res.launchUrl,
      },
    });
  } catch (error) {
    showToast(error instanceof ApiError ? error.message : t('home.launchGameFail'));
  } finally {
    launchingGameCode.value = '';
  }
}

async function loadBanners(): Promise<void> {
  try {
    const list = await fetchH5Banners();
    if (!Array.isArray(list)) {
      banners.value = [];
      return;
    }
    banners.value = list
      .filter((item) => item.status === undefined || item.status === 1)
      .slice()
      .sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0));
  } catch {
    // Banner 加载失败时自动降级默认黑金 Banner
    banners.value = [];
  }
}

function onBannerImgError(id: string | number): void {
  failedBannerImages.value[String(id)] = true;
}

function onGameCoverError(id: string | number): void {
  failedGameCovers.value[String(id)] = true;
}

async function handleBannerClick(item: H5BannerItem): Promise<void> {
  void hapticLight();
  const url = (item.linkUrl || '').trim();
  if (!url) {
    showToast(item.title || t('home.noLinkUrl'));
    return;
  }
  if (url.startsWith('/')) {
    void router.push(url);
    return;
  }
  if (/^https?:\/\//i.test(url)) {
    try {
      await showConfirmDialog({
        title: t('home.externalLinkTitle'),
        message: t('home.externalLinkMsg', { url }),
        confirmButtonText: t('home.externalLinkConfirm'),
        cancelButtonText: t('common.cancel'),
      });
      const anchor = document.createElement('a');
      anchor.href = url;
      anchor.target = '_blank';
      anchor.rel = 'noopener noreferrer';
      document.body.appendChild(anchor);
      anchor.click();
      document.body.removeChild(anchor);
    } catch {
      // 用户取消外链跳转
    }
    return;
  }
  showToast(t('home.externalLinkToast', { url }));
}

function readDismissedPopupIds(): string[] {
  try {
    const raw = window.localStorage.getItem(DISMISSED_POPUP_STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw);
    return Array.isArray(parsed) ? parsed.map((id) => String(id)) : [];
  } catch {
    return [];
  }
}

function maybeShowFirstVisitPopup(list: NoticeItem[]): void {
  if (popupCheckedInSession.value) return;
  popupCheckedInSession.value = true;
  const popupItem = list.find((item) => item.noticeType === 'POPUP_IMAGE');
  if (!popupItem) return;
  const dismissed = readDismissedPopupIds();
  if (dismissed.includes(String(popupItem.id))) return;
  activePopupNotice.value = popupItem;
  popupImageError.value = false;
  popupNoticeVisible.value = true;
}

function dismissPopupForever(): void {
  void hapticLight();
  const target = activePopupNotice.value;
  if (target) {
    const nextIds = Array.from(new Set([...readDismissedPopupIds(), String(target.id)]));
    try {
      window.localStorage.setItem(DISMISSED_POPUP_STORAGE_KEY, JSON.stringify(nextIds));
    } catch {
      // 忽略存储异常
    }
  }
  popupNoticeVisible.value = false;
}

function openCustomerServicePopup(): void {
  void hapticLight();
  customerServiceVisible.value = true;
}

async function loadNotices(): Promise<void> {
  loadingNotices.value = true;
  try {
    const list = await opsApi.getNotices();
    const normalized = Array.isArray(list) ? list : [];
    notices.value = normalized;
    maybeShowFirstVisitPopup(normalized);
  } catch {
    // 公告加载失败不阻断首页核心业务
    notices.value = [];
  } finally {
    loadingNotices.value = false;
  }
}

function openNoticeDetail(item: NoticeItem): void {
  activeNotice.value = item;
  noticeVisible.value = true;
}

async function onPullRefresh(): Promise<void> {
  void hapticLight();
  try {
    await Promise.all([
      refreshWallet(),
      loadThirdMeta(),
      loadCatalog(),
      loadFavoritesRecent(),
      loadNotices(),
      loadBanners(),
      loadJackpotTicker(),
    ]);
  } finally {
    refreshing.value = false;
  }
}

onMounted(async () => {
  void loadSitePartners();
  jackpotTickTimer = setInterval(() => {
    const delta = 12 + Math.random() * 68;
    targetJackpotPool.value += delta;
    animateJackpotTo(targetJackpotPool.value);
  }, 4200);

  try {
    await Promise.all([
      refreshWallet(),
      loadThirdMeta(),
      loadCatalog(),
      loadFavoritesRecent(),
      loadNotices(),
      loadBanners(),
      loadJackpotTicker(),
    ]);
  } finally {
    initialLoading.value = false;
  }
});

onUnmounted(() => {
  if (jackpotRafId !== null) {
    cancelAnimationFrame(jackpotRafId);
    jackpotRafId = null;
  }
  if (jackpotTickTimer !== null) {
    clearInterval(jackpotTickTimer);
    jackpotTickTimer = null;
  }
});
</script>

<style scoped>
.partners-strip {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
}

.partner-chip {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
  padding: 8px 6px;
  border-radius: 10px;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
}

.partner-chip__img {
  width: 28px;
  height: 28px;
  object-fit: contain;
}

.partner-chip__name {
  font-size: 10px;
  color: var(--text-secondary);
  text-align: center;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 100%;
}

.home-page {
  display: flex;
  flex-direction: column;
  padding: 12px 14px calc(var(--tabbar-height) + var(--safe-bottom) + 28px);
}

.home-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  min-width: 0;
  margin-bottom: 14px;
  padding: 8px 10px;
  border-radius: 12px;
  background: var(--header-bg);
  border: 1px solid var(--border-subtle);
}

.header-actions {
  display: flex;
  align-items: center;
  gap: 5px;
  flex-shrink: 0;
}

.lang-pill,
.service-pill {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 3px;
  height: 28px;
  padding: 0 8px;
  border-radius: 999px;
  border: 1px solid var(--border-gold);
  background: var(--surface-accent-soft);
  color: var(--gold-light);
  font-size: 11px;
  font-weight: 600;
  cursor: pointer;
}

.service-pill {
  width: 28px;
  padding: 0;
  font-size: 14px;
}

.image-notice-popup {
  width: min(86vw, 340px);
  background: transparent;
  overflow: visible;
}

.image-notice-card {
  position: relative;
  border-radius: 16px;
  overflow: hidden;
  background: var(--bg-card);
  border: 1px solid var(--border-gold);
  box-shadow: 0 16px 40px var(--overlay-bg);
}

.image-notice-close {
  position: absolute;
  top: 10px;
  right: 10px;
  z-index: 2;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  border: 1px solid rgba(255, 255, 255, 0.25);
  background: var(--overlay-bg);
  color: #f5f5f5;
  display: flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}

.image-notice-media {
  width: 100%;
  max-height: 240px;
  overflow: hidden;
  background: var(--bg-elevated);
}

.image-notice-img {
  display: block;
  width: 100%;
  max-height: 240px;
  object-fit: cover;
}

.image-notice-body {
  padding: 16px;
}

.image-notice-title {
  font-size: 16px;
  font-weight: 700;
  color: var(--gold-light);
  margin-bottom: 8px;
}

.image-notice-content {
  font-size: 13px;
  line-height: 1.55;
  color: var(--text-secondary);
  max-height: 120px;
  overflow-y: auto;
  margin-bottom: 14px;
  white-space: pre-wrap;
}

.image-notice-actions {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 10px;
}

.brand-left {
  display: flex;
  align-items: center;
  gap: 8px;
  min-width: 0;
  flex: 1;
}

.brand-crown {
  width: 32px;
  height: 32px;
  border-radius: 9px;
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--gold-gradient);
  color: var(--text-on-primary);
  font-size: 16px;
  font-weight: 700;
}

.brand-name {
  font-size: 14px;
  font-weight: 700;
  line-height: 1.2;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 110px;
}

.brand-tag {
  font-size: 10px;
  color: var(--text-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  max-width: 100px;
}

.user-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  height: 28px;
  padding: 0 9px;
  max-width: 92px;
  border-radius: 999px;
  border: 1px solid var(--border-gold);
  background: var(--bg-card);
  color: var(--gold-light);
  font-size: 11px;
  cursor: pointer;
}

.user-pill__text {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.section-block {
  margin-bottom: 18px;
}

.banner-section {
  margin-bottom: 14px;
}

.home-banner-swipe {
  border-radius: 14px;
  overflow: hidden;
  border: 1px solid var(--border-gold);
  background: var(--bg-card);
}

.banner-swipe-item {
  cursor: pointer;
}

.banner-card {
  position: relative;
  width: 100%;
  aspect-ratio: 5 / 2;
  overflow: hidden;
}

.banner-img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  display: block;
}

.banner-caption {
  position: absolute;
  left: 0;
  right: 0;
  bottom: 0;
  padding: 16px 12px 10px;
  background: linear-gradient(180deg, rgba(11, 13, 19, 0) 0%, rgba(11, 13, 19, 0.88) 100%);
  color: #f8fafc;
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.banner-fallback {
  width: 100%;
  height: 100%;
  padding: 16px 18px;
  display: flex;
  flex-direction: column;
  justify-content: center;
  gap: 6px;
  background: var(--gold-card-gradient);
}

.banner-fallback__badge {
  display: inline-flex;
  align-self: flex-start;
  padding: 2px 9px;
  border-radius: 999px;
  background: rgba(212, 175, 55, 0.16);
  border: 1px solid rgba(212, 175, 55, 0.42);
  color: var(--gold-light);
  font-size: 11px;
  font-weight: 600;
}

.banner-fallback__title {
  font-size: 16px;
  font-weight: 700;
  color: var(--gold-light);
  line-height: 1.35;
}

.banner-fallback__sub {
  font-size: 12px;
  color: var(--text-secondary);
}

.notice-section {
  margin-bottom: 14px;
}

.notice-bar-wrap {
  border-radius: 12px;
  overflow: hidden;
  border: 1px solid var(--border-gold);
}

.home-notice-bar {
  height: 38px;
  padding: 0 12px;
}

.notice-swipe {
  height: 38px;
  line-height: 38px;
}

.notice-swipe-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  cursor: pointer;
}

.notice-item-title {
  flex: 1;
  min-width: 0;
  font-size: 12px;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.notice-item-more {
  flex-shrink: 0;
  font-size: 11px;
  color: var(--gold-primary);
}

.notice-empty-bar {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 36px;
  padding: 0 12px;
  border-radius: 12px;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
  font-size: 12px;
  color: var(--text-muted);
}

.notice-empty-icon {
  color: var(--gold-primary);
  font-size: 15px;
}

.ops-quick-grid {
  margin-top: 10px;
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}

.notice-sheet {
  padding: 18px 16px 24px;
  background: var(--bg-card);
}

.notice-sheet__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 8px;
}

.notice-sheet__title {
  font-size: 16px;
  font-weight: 700;
  color: var(--gold-light);
  line-height: 1.4;
}

.notice-close-btn {
  border: none;
  background: rgba(255, 255, 255, 0.06);
  color: var(--text-secondary);
  width: 28px;
  height: 28px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  cursor: pointer;
}

.notice-sheet__time {
  font-size: 12px;
  color: var(--text-muted);
  padding-bottom: 10px;
  margin-bottom: 12px;
  border-bottom: 1px solid var(--border-subtle);
}

.notice-sheet__content {
  font-size: 14px;
  line-height: 1.7;
  color: var(--text-primary);
  white-space: pre-wrap;
  word-break: break-word;
  min-height: 68px;
  max-height: 46vh;
  overflow-y: auto;
  margin-bottom: 18px;
}

.first-deposit-promo {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 12px;
  padding: 13px 14px;
  border-radius: 14px;
  background: var(--gold-card-gradient);
  border: 1px solid var(--border-gold);
  box-shadow: 0 6px 18px var(--overlay-bg);
  cursor: pointer;
}

.first-deposit-promo__left {
  min-width: 0;
  flex: 1;
}

.first-deposit-promo__tag {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 999px;
  background: var(--surface-accent-soft);
  border: 1px solid var(--border-gold);
  color: var(--gold-light);
  font-size: 10px;
  font-weight: 700;
  margin-bottom: 5px;
}

.first-deposit-promo__title {
  font-size: 15px;
  font-weight: 700;
  color: var(--gold-light);
  line-height: 1.3;
}

.first-deposit-promo__sub {
  margin-top: 3px;
  font-size: 11px;
  color: var(--text-secondary);
}

.first-deposit-promo__cta {
  flex-shrink: 0;
  display: inline-flex;
  align-items: center;
  gap: 2px;
  padding: 7px 12px;
  border-radius: 999px;
  background: var(--gold-gradient);
  color: var(--text-on-primary);
  font-size: 12px;
  font-weight: 700;
}

.quick-grid {
  display: grid;
  grid-template-columns: repeat(4, 1fr);
  gap: 10px;
}

.quick-item {
  display: flex;
  flex-direction: column;
  align-items: center;
  padding: 12px 6px;
  border-radius: 12px;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
  color: var(--text-primary);
  cursor: pointer;
}

.quick-icon {
  width: 38px;
  height: 38px;
  border-radius: 12px;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(212, 175, 55, 0.12);
  color: var(--gold-light);
  font-size: 20px;
  margin-bottom: 8px;
}

.quick-icon.is-gold {
  background: var(--gold-gradient);
  color: var(--text-on-primary);
}

.quick-title {
  font-size: 12px;
  font-weight: 600;
}

.quick-desc {
  margin-top: 2px;
  font-size: 10px;
  color: var(--text-muted);
}

.growth-quick-grid {
  margin-top: 10px;
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 10px;
}

.growth-quick-card {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 10px 10px;
  border-radius: 12px;
  background: var(--gold-card-gradient);
  border: 1px solid var(--border-gold);
  color: var(--text-primary);
  text-align: left;
  cursor: pointer;
}

.growth-quick-icon {
  width: 32px;
  height: 32px;
  border-radius: 10px;
  flex-shrink: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  background: rgba(212, 175, 55, 0.16);
  color: var(--gold-light);
  font-size: 17px;
}

.growth-quick-info {
  display: flex;
  flex-direction: column;
  min-width: 0;
}

.section-head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  margin-bottom: 10px;
}

.section-title {
  margin: 0;
  font-size: 15px;
  font-weight: 600;
  color: var(--gold-light);
}

.section-tip {
  font-size: 11px;
  color: var(--text-muted);
}

.lottery-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.lottery-card {
  text-align: left;
  padding: 12px;
  border-radius: 12px;
  background: var(--gold-card-gradient);
  border: 1px solid var(--border-gold);
  color: var(--text-primary);
  cursor: pointer;
}

.lottery-card__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.lottery-badge {
  padding: 2px 8px;
  border-radius: 999px;
  font-size: 10px;
  font-weight: 600;
}

.lottery-badge.is-green {
  background: rgba(46, 189, 133, 0.16);
  color: #2ebd85;
}

.lottery-badge.is-blue {
  background: rgba(96, 165, 250, 0.16);
  color: #60a5fa;
}

.lottery-badge.is-gold {
  background: rgba(212, 175, 55, 0.18);
  color: var(--gold-light);
}

.lottery-badge.is-purple {
  background: rgba(168, 85, 247, 0.18);
  color: #c084fc;
}

.lottery-badge.is-red {
  background: rgba(239, 68, 68, 0.16);
  color: #f87171;
}

.lottery-arrow {
  color: var(--gold-primary);
  font-size: 13px;
}

.lottery-card__title {
  font-size: 14px;
  font-weight: 700;
  color: var(--gold-light);
  margin-bottom: 3px;
}

.lottery-card__desc {
  font-size: 11px;
  color: var(--text-muted);
  line-height: 1.4;
}

.hall-filter {
  margin-bottom: 10px;
}

.hall-search {
  padding: 0 0 8px;
}

.hall-search :deep(.van-search__content) {
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
  border-radius: 10px;
}

.category-tabs {
  display: flex;
  gap: 8px;
  overflow-x: auto;
  padding-bottom: 4px;
}

.cat-pill {
  flex-shrink: 0;
  padding: 5px 12px;
  border-radius: 999px;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
  color: var(--text-secondary);
  font-size: 12px;
  cursor: pointer;
}

.cat-pill.is-active {
  background: rgba(212, 175, 55, 0.16);
  border-color: var(--gold-primary);
  color: var(--gold-light);
  font-weight: 600;
}

.hall-loading {
  display: flex;
  justify-content: center;
  padding: 28px 0;
}

.game-grid {
  display: grid;
  grid-template-columns: repeat(2, 1fr);
  gap: 10px;
}

.game-card {
  text-align: left;
  padding: 0;
  border-radius: 12px;
  overflow: hidden;
  background: var(--bg-card);
  border: 1px solid var(--border-subtle);
  color: var(--text-primary);
  cursor: pointer;
}

.game-card.is-maintenance {
  opacity: 0.65;
}

.game-card__cover {
  position: relative;
  width: 100%;
  aspect-ratio: 4 / 3;
  overflow: hidden;
  background: var(--bg-elevated);
  display: flex;
  align-items: center;
  justify-content: center;
}

.cover-img {
  width: 100%;
  height: 100%;
  object-fit: contain;
  display: block;
}

.cover-placeholder {
  font-size: 22px;
  font-weight: 800;
  letter-spacing: 1px;
  color: var(--gold-primary);
}

.game-status {
  position: absolute;
  top: 8px;
  left: 8px;
  padding: 2px 7px;
  border-radius: 999px;
  font-size: 10px;
  font-weight: 600;
}

.game-fav-btn {
  position: absolute;
  top: 6px;
  right: 6px;
  width: 28px;
  height: 28px;
  border-radius: 999px;
  border: 1px solid rgba(255, 255, 255, 0.16);
  background: var(--overlay-bg);
  color: rgba(255, 255, 255, 0.78);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  font-size: 15px;
  cursor: pointer;
}

.game-fav-btn.is-fav {
  color: var(--gold-primary, #d4af37);
  border-color: rgba(212, 175, 55, 0.55);
  background: rgba(212, 175, 55, 0.16);
}

.game-status.is-online {
  background: rgba(46, 189, 133, 0.22);
  color: #2ebd85;
  border: 1px solid rgba(46, 189, 133, 0.4);
}

.game-status.is-off {
  background: rgba(229, 83, 83, 0.22);
  color: #e55353;
  border: 1px solid rgba(229, 83, 83, 0.4);
}

.game-card__body {
  padding: 10px;
}

.game-card__name {
  font-size: 13px;
  font-weight: 600;
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.game-card__meta {
  margin-top: 4px;
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  font-size: 11px;
  color: var(--text-muted);
}

.provider-tag {
  display: inline-block;
  padding: 1px 6px;
  border-radius: 4px;
  background: rgba(212, 175, 55, 0.12);
  border: 1px solid rgba(212, 175, 55, 0.25);
  color: var(--gold-light);
  font-size: 10px;
  line-height: 1.4;
}

.meta-dot {
  opacity: 0.6;
}

.jackpot-banner {
  padding: 12px 14px;
  background: var(--gold-card-gradient);
  border: 1px solid var(--border-gold);
}

.jackpot-banner__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.jackpot-pool-meta {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}

.jackpot-live-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--status-success);
  box-shadow: 0 0 8px var(--status-success);
}

.jackpot-pool-label {
  font-size: 12px;
  font-weight: 700;
  color: var(--gold-light);
  letter-spacing: 0.4px;
}

.jackpot-pool-value {
  font-size: 19px;
  font-weight: 900;
  letter-spacing: 0.5px;
}

.jackpot-ticker-row {
  margin-top: 8px;
  padding-top: 8px;
  border-top: 1px dashed var(--border-gold);
  display: flex;
  align-items: center;
  gap: 8px;
}

.jackpot-ticker-badge {
  flex-shrink: 0;
  font-size: 10px;
  font-weight: 700;
  color: var(--text-on-primary);
  background: var(--gold-gradient);
  padding: 2px 7px;
  border-radius: 999px;
}

.jackpot-ticker-swipe {
  flex: 1;
  height: 20px;
  line-height: 20px;
}

.jackpot-ticker-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 6px;
  font-size: 11px;
  color: var(--text-secondary);
}

.ticker-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.ticker-user {
  color: var(--text-primary);
}

.ticker-amount {
  flex-shrink: 0;
  font-weight: 700;
}

.game-card__actions {
  margin-top: 8px;
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 6px;
}

.game-action-btn {
  height: 26px;
  border-radius: 999px;
  font-size: 11px;
  font-weight: 600;
  cursor: pointer;
  border: 1px solid transparent;
  transition: opacity 0.15s ease;
}

.game-action-btn:disabled {
  opacity: 0.45;
  cursor: not-allowed;
}

.game-action-btn.is-primary {
  background: var(--gold-gradient);
  color: var(--text-on-primary);
  border-color: var(--gold-primary);
}

.game-action-btn.is-secondary {
  background: var(--surface-accent-soft);
  color: var(--gold-light);
  border-color: var(--border-gold);
}

.pwa-home-banner {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 10px 9px 12px;
  margin-bottom: 12px;
  border-radius: 12px;
  background: var(--gold-card-gradient);
  border: 1px solid var(--border-gold);
}

.pwa-home-banner__icon {
  width: 34px;
  height: 34px;
  border-radius: 8px;
  flex-shrink: 0;
}

.pwa-home-banner__body {
  flex: 1;
  min-width: 0;
}

.pwa-home-banner__title {
  font-size: 12px;
  font-weight: 700;
  color: var(--gold-light);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pwa-home-banner__sub {
  font-size: 11px;
  color: var(--text-muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.pwa-home-banner__btn {
  height: 26px;
  padding: 0 12px;
  border: none;
  border-radius: 999px;
  background: var(--gold-gradient);
  color: var(--text-on-primary);
  font-size: 12px;
  font-weight: 700;
  flex-shrink: 0;
  cursor: pointer;
}

.pwa-home-banner__close {
  width: 24px;
  height: 24px;
  border: none;
  background: transparent;
  color: var(--text-muted);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-shrink: 0;
  cursor: pointer;
}

@media (max-width: 375px) {
  .user-pill {
    max-width: 76px;
    padding: 0 7px;
  }
}
</style>
