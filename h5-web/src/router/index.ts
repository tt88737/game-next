import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router';
import { showToast } from 'vant';
import { DEFAULT_PUBLIC_CONFIG, refreshPublicConfig, usePublicConfig } from '@/shared/config/publicConfig';
import { getAccessToken } from '@/shared/storage/token';

const routes: RouteRecordRaw[] = [
  {
    path: '/',
    redirect: '/home',
  },
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/pages/login/LoginPage.vue'),
    meta: { title: '登录 / 注册', requiresAuth: false },
  },
  {
    path: '/lp/:code',
    name: 'LandingPage',
    component: () => import('@/pages/landing/LandingPage.vue'),
    meta: { title: '官方下载', requiresAuth: false, showTabbar: false },
  },
  {
    path: '/home',
    name: 'Home',
    component: () => import('@/pages/home/HomePage.vue'),
    meta: { title: '黑金大厅', requiresAuth: true, showTabbar: true },
  },
  {
    path: '/lottery',
    name: 'Lottery',
    component: () => import('@/pages/lottery/LotteryPage.vue'),
    meta: { title: '自研极速彩票', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/game/play',
    name: 'GamePlay',
    component: () => import('@/pages/home/GamePlayPage.vue'),
    meta: { title: '游戏大厅', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/recharge',
    name: 'Recharge',
    component: () => import('@/pages/recharge/RechargePage.vue'),
    meta: { title: '充值中心', requiresAuth: true, showTabbar: true },
  },
  {
    path: '/withdraw',
    name: 'Withdraw',
    component: () => import('@/pages/withdraw/WithdrawPage.vue'),
    meta: { title: '提现中心', requiresAuth: true, showTabbar: true },
  },
  {
    path: '/bank-cards',
    name: 'BankCards',
    component: () => import('@/pages/bank-cards/BankCardsPage.vue'),
    meta: { title: '银行卡管理', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/ledger',
    name: 'Ledger',
    component: () => import('@/pages/ledger/LedgerPage.vue'),
    meta: { title: '账变明细', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/bet-history',
    name: 'BetHistory',
    component: () => import('@/pages/game/BetHistoryPage.vue'),
    meta: { title: '投注记录', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/promotion',
    name: 'Promotion',
    component: () => import('@/pages/growth/PromotionPage.vue'),
    meta: { title: '推广返佣', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/vip',
    name: 'Vip',
    component: () => import('@/pages/growth/VipPage.vue'),
    meta: { title: 'VIP 成长', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/wash',
    name: 'Wash',
    component: () => import('@/pages/growth/WashPage.vue'),
    meta: { title: '会员洗码', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/activity',
    name: 'Activity',
    component: () => import('@/pages/activity/ActivityPage.vue'),
    meta: { title: '活动中心', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/mall',
    name: 'Mall',
    component: () => import('@/pages/mall/MallPage.vue'),
    meta: { title: '积分商城与夺宝', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/safe',
    name: 'Safe',
    component: () => import('@/pages/safe/SafePage.vue'),
    meta: { title: '黑金保险箱', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/messages',
    name: 'Messages',
    component: () => import('@/pages/ops/MessagesPage.vue'),
    meta: { title: '站内信收件箱', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/work-orders',
    name: 'WorkOrders',
    component: () => import('@/pages/ops/WorkOrdersPage.vue'),
    meta: { title: '自助客服工单', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/self-service',
    name: 'SelfService',
    component: () => import('@/pages/ops/SelfServicePage.vue'),
    meta: { title: '自助服务中心', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/profile',
    name: 'Profile',
    component: () => import('@/pages/profile/ProfilePage.vue'),
    meta: { title: '个人中心', requiresAuth: true, showTabbar: true },
  },
  {
    path: '/responsible-gaming',
    name: 'ResponsibleGaming',
    component: () => import('@/pages/compliance/ResponsibleGamingPage.vue'),
    meta: { title: '负责任博彩', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/kyc',
    name: 'Kyc',
    component: () => import('@/pages/compliance/KycPage.vue'),
    meta: { title: 'KYC 实名认证', requiresAuth: true, showTabbar: false },
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/home',
  },
];

export const router = createRouter({
  history: createWebHistory(),
  routes,
});

router.beforeEach(async (to) => {
  const hasToken = Boolean(getAccessToken());
  const requiresAuth = to.meta.requiresAuth !== false;

  if (requiresAuth && !hasToken) {
    return {
      path: '/login',
      query: to.fullPath && to.fullPath !== '/login' ? { redirect: to.fullPath } : undefined,
    };
  }

  if (to.path === '/login' && hasToken) {
    return { path: '/home' };
  }

  // 白标功能开关直达路由守卫（等待首屏配置拉取完成，避免冷启动竞态放行）
  const GUARDED_PATHS = ['/safe', '/mall', '/lottery', '/game/play', '/promotion', '/responsible-gaming'];
  if (GUARDED_PATHS.includes(to.path)) {
    await refreshPublicConfig();
    const { features, compliance } = usePublicConfig();
    const routeGuardMap: Record<string, boolean> = {
      '/safe': features.value.enableSafe,
      '/mall': features.value.enableMall,
      '/lottery': features.value.enableLottery,
      '/game/play': features.value.enableThirdGames,
      '/promotion': features.value.enableAgentApply,
      '/responsible-gaming': compliance.value.enableResponsibleGaming,
    };
    if (routeGuardMap[to.path] === false) {
      showToast('当前站点未开启该功能模块');
      return { path: '/home' };
    }
  }

  return true;
});

function applyDocumentTitle(pageTitle?: string): void {
  const { siteName } = usePublicConfig();
  const resolvedSiteName = siteName.value || DEFAULT_PUBLIC_CONFIG.siteName;
  document.title = pageTitle ? `${pageTitle} - ${resolvedSiteName}` : resolvedSiteName;
}

router.afterEach((to) => {
  const pageTitle = to.meta.title as string | undefined;
  applyDocumentTitle(pageTitle);
  void refreshPublicConfig().then(() => {
    if (router.currentRoute.value.fullPath === to.fullPath) {
      applyDocumentTitle(pageTitle);
    }
  });
});
