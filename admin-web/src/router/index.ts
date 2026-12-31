import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useSiteBrandStore } from '@/stores/siteBrand'
import AdminLayout from '@/layout/AdminLayout.vue'

const routes: RouteRecordRaw[] = [
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue'),
    meta: { title: '管理员登录', public: true }
  },
  {
    path: '/',
    component: AdminLayout,
    redirect: '/dashboard',
    children: [
      {
        path: 'dashboard',
        name: 'Dashboard',
        component: () => import('@/views/dashboard/index.vue'),
        meta: { title: '首页仪表盘' }
      },
      {
        path: 'profile',
        name: 'AdminProfile',
        component: () => import('@/views/profile/index.vue'),
        meta: { title: '个人中心' }
      },
      {
        path: 'system/site-config',
        name: 'SystemSiteConfig',
        component: () => import('@/views/system/SiteConfigCenterView.vue'),
        meta: { title: '站点配置中心' }
      },
      {
        path: 'system/users',
        name: 'SystemUsers',
        component: () => import('@/views/system/users/index.vue'),
        meta: { title: '用户管理' }
      },
      {
        path: 'system/roles',
        name: 'SystemRoles',
        component: () => import('@/views/system/roles/index.vue'),
        meta: { title: '角色列表' }
      },
      {
        path: 'system/menus',
        name: 'SystemMenus',
        component: () => import('@/views/system/menus/index.vue'),
        meta: { title: '菜单管理' }
      },
      {
        path: 'system/configs',
        name: 'SystemConfigs',
        component: () => import('@/views/system/configs/index.vue'),
        meta: { title: '系统参数' }
      },
      {
        path: 'system/audit-logs',
        name: 'SystemAuditLogs',
        component: () => import('@/views/system/audit-logs/index.vue'),
        meta: { title: '操作日志' }
      },
      {
        path: 'system/area-codes',
        name: 'SystemAreaCodes',
        component: () => import('@/views/system/AreaCodesView.vue'),
        meta: { title: '区号配置' }
      },
      {
        path: 'system/ip-whitelist',
        name: 'SystemIpWhitelist',
        component: () => import('@/views/system/IpWhitelistView.vue'),
        meta: { title: 'IP 白名单' }
      },
      {
        path: 'system/notify-channels',
        name: 'SystemNotifyChannels',
        component: () => import('@/views/system/NotifyChannelsView.vue'),
        meta: { title: '消息通道管理' }
      },
      {
        path: 'system/i18n',
        name: 'SystemI18n',
        component: () => import('@/views/system/I18nView.vue'),
        meta: { title: '动态多语言词条' }
      },
      {
        path: 'member/list',
        name: 'MemberList',
        component: () => import('@/views/member/list/index.vue'),
        meta: { title: '会员列表' }
      },
      {
        path: 'member/risk-control',
        name: 'MemberRiskControl',
        component: () => import('@/views/member/RiskControlView.vue'),
        meta: { title: '会员风控' }
      },
      {
        path: 'member/monitoring',
        name: 'MemberMonitoring',
        component: () => import('@/views/member/MonitoringView.vue'),
        meta: { title: '反刷与派奖监控' }
      },
      {
        path: 'member/groups-visits',
        name: 'MemberGroupsVisits',
        component: () => import('@/views/member/GroupsVisitsView.vue'),
        meta: { title: '会员分组与回访' }
      },
      {
        path: 'member/kyc',
        name: 'MemberKycAudit',
        component: () => import('@/views/member/KycAuditView.vue'),
        meta: { title: 'KYC 实名审核' }
      },
      {
        path: 'finance/manual-adjust',
        redirect: '/member/list'
      },
      {
        path: 'finance/recharge',
        name: 'FinanceRecharge',
        component: () => import('@/views/finance/recharge/index.vue'),
        meta: { title: '充值审核' }
      },
      {
        path: 'finance/withdraw',
        name: 'FinanceWithdraw',
        component: () => import('@/views/finance/withdraw/index.vue'),
        meta: { title: '提现审核' }
      },
      {
        path: 'finance/ledger',
        name: 'FinanceLedger',
        component: () => import('@/views/finance/ledger/index.vue'),
        meta: { title: '账变流水' }
      },
      {
        path: 'finance/channels',
        name: 'FinanceChannels',
        component: () => import('@/views/finance/channels/index.vue'),
        meta: { title: '支付通道配置' }
      },
      {
        path: 'finance/notify-logs',
        name: 'FinanceNotifyLogs',
        component: () => import('@/views/finance/notify-logs/index.vue'),
        meta: { title: '三方回调日志' }
      },
      {
        path: 'finance/manual-discounts',
        name: 'FinanceManualDiscounts',
        component: () => import('@/views/finance/ManualDiscountsView.vue'),
        meta: { title: '批量优惠赠送' }
      },
      {
        path: 'game/issues',
        name: 'GameIssues',
        component: () => import('@/views/game/issues/index.vue'),
        meta: { title: '彩票期号管理' }
      },
      {
        path: 'game/bets',
        name: 'GameBets',
        component: () => import('@/views/game/bets/index.vue'),
        meta: { title: '彩票注单记录' }
      },
      {
        path: 'game/catalog',
        name: 'GameCatalog',
        component: () => import('@/views/game/catalog/index.vue'),
        meta: { title: '三方游戏目录' }
      },
      {
        path: 'game/categories',
        name: 'GameCategories',
        component: () => import('@/views/game/categories/index.vue'),
        meta: { title: '游戏大类管理' }
      },
      {
        path: 'game/providers',
        name: 'GameProviders',
        component: () => import('@/views/game/providers/index.vue'),
        meta: { title: '三方厂商管理' }
      },
      {
        path: 'game/plays',
        name: 'GamePlays',
        component: () => import('@/views/game/plays/index.vue'),
        meta: { title: '彩票房间与赔率' }
      },
      {
        path: 'game/win-rate',
        name: 'GameWinRate',
        component: () => import('@/views/game/win-rate/index.vue'),
        meta: { title: '自动控盘配置' }
      },
      {
        path: 'game/third-error-logs',
        name: 'GameThirdErrorLogs',
        component: () => import('@/views/game/third-error-logs/index.vue'),
        meta: { title: '三方 API 故障日志' }
      },
      {
        path: 'game/third-bets',
        name: 'GameThirdBets',
        component: () => import('@/views/game/ThirdBetsView.vue'),
        meta: { title: '三方注单明细' }
      },
      {
        path: 'game/balance-recovery',
        name: 'GameBalanceRecovery',
        component: () => import('@/views/game/BalanceRecoveryView.vue'),
        meta: { title: '三方余额回收' }
      },
      {
        path: 'game/trx-blocks',
        name: 'GameTrxBlocks',
        component: () => import('@/views/game/TrxBlocksView.vue'),
        meta: { title: '波场区块溯源' }
      },
      {
        path: 'game/third-risk',
        name: 'GameThirdRisk',
        component: () => import('@/views/game/ThirdRiskView.vue'),
        meta: { title: '三方风控与告警' }
      },
      {
        path: 'growth/rebate',
        name: 'GrowthRebate',
        component: () => import('@/views/growth/rebate/index.vue'),
        meta: { title: '代理返佣记录' }
      },
      {
        path: 'growth/rebate-config',
        name: 'GrowthRebateConfig',
        component: () => import('@/views/growth/rebate-config/index.vue'),
        meta: { title: '返佣比例配置' }
      },
      {
        path: 'growth/vip',
        name: 'GrowthVip',
        component: () => import('@/views/growth/vip/index.vue'),
        meta: { title: 'VIP 成长与日志' }
      },
      {
        path: 'growth/wash',
        name: 'GrowthWash',
        component: () => import('@/views/growth/wash/index.vue'),
        meta: { title: '洗码领取记录' }
      },
      {
        path: 'growth/agent-center',
        name: 'GrowthAgentCenter',
        component: () => import('@/views/growth/AgentCenterView.vue'),
        meta: { title: '代理与合伙人中心' }
      },
      {
        path: 'activity/check-in',
        name: 'ActivityCheckIn',
        component: () => import('@/views/activity/check-in/index.vue'),
        meta: { title: '每日签到记录' }
      },
      {
        path: 'activity/new-user',
        name: 'ActivityNewUser',
        component: () => import('@/views/activity/new-user/index.vue'),
        meta: { title: '新会员礼包审核' }
      },
      {
        path: 'activity/championship',
        name: 'ActivityChampionship',
        component: () => import('@/views/activity/championship/index.vue'),
        meta: { title: '锦标赛管理' }
      },
      {
        path: 'activity/rules',
        name: 'ActivityRules',
        component: () => import('@/views/activity/rules/index.vue'),
        meta: { title: '活动与转盘配置' }
      },
      {
        path: 'activity/gift-codes',
        name: 'ActivityGiftCodes',
        component: () => import('@/views/activity/gift-codes/index.vue'),
        meta: { title: '口令红包管理' }
      },
      {
        path: 'activity/tasks',
        name: 'ActivityTasks',
        component: () => import('@/views/activity/tasks/index.vue'),
        meta: { title: '任务与救济金配置' }
      },
      {
        path: 'activity/marketing-1to1',
        name: 'ActivityMarketing1to1',
        component: () => import('@/views/activity/Marketing1to1View.vue'),
        meta: { title: '营销阶梯配置' }
      },
      {
        path: 'activity/super-jackpot',
        name: 'ActivitySuperJackpot',
        component: () => import('@/views/activity/SuperJackpotView.vue'),
        meta: { title: '超级大奖管理' }
      },
      {
        path: 'mall/manage',
        name: 'MallManage',
        component: () => import('@/views/mall/manage/index.vue'),
        meta: { title: '积分商城与夺宝' }
      },
      {
        path: 'finance/safe',
        name: 'FinanceSafe',
        component: () => import('@/views/finance/safe/index.vue'),
        meta: { title: '保险箱记录与结息' }
      },
      {
        path: 'report/daily',
        name: 'ReportDaily',
        component: () => import('@/views/report/daily/index.vue'),
        meta: { title: '每日汇总报表' }
      },
      {
        path: 'report/agent',
        name: 'ReportAgent',
        component: () => import('@/views/report/agent/index.vue'),
        meta: { title: '代理业绩报表' }
      },
      {
        path: 'report/advanced',
        name: 'ReportAdvanced',
        component: () => import('@/views/report/AdvancedReportView.vue'),
        meta: { title: '多维分析报表' }
      },
      {
        path: 'report/game',
        name: 'ReportGame',
        component: () => import('@/views/report/GameReportView.vue'),
        meta: { title: '游戏盈亏报表', icon: 'DataAnalysis' }
      },
      {
        path: 'report/finance-analytics',
        name: 'ReportFinanceAnalytics',
        component: () => import('@/views/report/FinanceAnalyticsView.vue'),
        meta: { title: '财务专项报表', icon: 'DataAnalysis' }
      },
      {
        path: 'ops/notices',
        name: 'OpsNotices',
        component: () => import('@/views/ops/notices/index.vue'),
        meta: { title: '站点公告管理' }
      },
      {
        path: 'ops/banners',
        name: 'OpsBanners',
        component: () => import('@/views/ops/banners/index.vue'),
        meta: { title: '轮播图管理' }
      },
      {
        path: 'ops/posters',
        name: 'OpsPosters',
        component: () => import('@/views/ops/PostersView.vue'),
        meta: { title: '推广海报管理' }
      },
      {
        path: 'ops/messages',
        name: 'OpsMessages',
        component: () => import('@/views/ops/messages/index.vue'),
        meta: { title: '站内信管理' }
      },
      {
        path: 'ops/work-orders',
        name: 'OpsWorkOrders',
        component: () => import('@/views/ops/work-orders/index.vue'),
        meta: { title: '自助工单客服' }
      },
      {
        path: 'ops/help-feedback',
        name: 'OpsHelpFeedback',
        component: () => import('@/views/ops/HelpFeedbackView.vue'),
        meta: { title: '帮助与反馈' }
      },
      {
        path: 'ops/channels',
        name: 'OpsChannels',
        component: () => import('@/views/ops/ChannelsView.vue'),
        meta: { title: '渠道归因与 ROI' }
      },
      {
        path: 'ops/customer-services',
        name: 'OpsCustomerServices',
        component: () => import('@/views/ops/CustomerServicesView.vue'),
        meta: { title: '多客服分流配置' }
      },
      {
        path: 'ops/replenishment',
        name: 'OpsReplenishment',
        component: () => import('@/views/ops/ReplenishmentView.vue'),
        meta: { title: 'UTR补单与工单配置' }
      },
      {
        path: 'ops/promotion-hub',
        name: 'OpsPromotionHub',
        component: () => import('@/views/ops/PromotionHubView.vue'),
        meta: { title: '域名池与APK分包' }
      },
      {
        path: 'ops/landing-pages',
        name: 'OpsLandingPages',
        component: () => import('@/views/ops/LandingPagesView.vue'),
        meta: { title: '落地页与站点模板' }
      },
      {
        path: 'ops/legal-docs',
        name: 'OpsLegalDocs',
        component: () => import('@/views/ops/LegalDocsView.vue'),
        meta: { title: '动态法律协议' }
      }
    ]
  },
  {
    path: '/:pathMatch(.*)*',
    redirect: '/dashboard'
  }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach(async (to) => {
  const authStore = useAuthStore()
  const isPublic = Boolean(to.meta.public)

  if (!authStore.isAuthenticated) {
    if (isPublic) {
      return true
    }
    return { path: '/login', query: { redirect: to.fullPath } }
  }

  if (to.path === '/login') {
    return { path: '/dashboard' }
  }

  if (!authStore.menusLoaded) {
    try {
      await authStore.loadMenus()
    } catch {
      authStore.logout()
      return { path: '/login' }
    }
  }

  return true
})

router.afterEach((to) => {
  const title = to.meta.title as string | undefined
  const siteBrandStore = useSiteBrandStore()
  const suffix = `${siteBrandStore.siteName || 'Game Next'} 运营管理后台`
  document.title = title ? `${title} - ${suffix}` : suffix
})

export default router
