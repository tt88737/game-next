<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Decimal from 'decimal.js'
import {
  ArrowRight,
  Bell,
  ChatDotRound,
  Coin,
  DataAnalysis,
  DocumentChecked,
  Money,
  Service,
  Tickets,
  TrendCharts,
  User,
  Wallet,
  WarningFilled
} from '@element-plus/icons-vue'
import { fetchAdminProfile } from '@/api/auth'
import { fetchDashboardReport } from '@/api/report'
import type { AdminProfileRecord, DashboardReport } from '@/types/api'
import { formatAmount } from '@/utils/format'
import { useAuthStore } from '@/stores/auth'
import { usePendingTodosStore } from '@/stores/pendingTodos'
import { useSiteBrandStore } from '@/stores/siteBrand'

const router = useRouter()
const authStore = useAuthStore()
const pendingTodosStore = usePendingTodosStore()
const siteBrandStore = useSiteBrandStore()
const loading = ref(false)
const report = ref<DashboardReport | null>(null)
const adminProfile = ref<AdminProfileRecord | null>(null)

const show2faWarningBanner = computed(() => Boolean(adminProfile.value?.highRiskRoleWithout2fa))
const is2faForceRequired = computed(() => Boolean(adminProfile.value?.require2faHighRisk))
const is2faBound = computed(() => Boolean(adminProfile.value?.totpBound))
const twoFaWarningTitle = computed(() => {
  const statusText = is2faBound.value
    ? '您已绑定 Google 2FA 但尚未启用'
    : '您当前账号尚未绑定 Google 2FA'
  if (is2faForceRequired.value) {
    return `高危安全强制要求：${statusText}，系统已开启强制 2FA，高危操作将被拦截`
  }
  return `安全加固提醒：${statusText}，您拥有高危管理角色，强烈建议立即开启二步验证`
})
const twoFaWarningDesc = computed(() => {
  return is2faBound.value
    ? '请前往个人中心开启 Google 二步验证开关，以防止账号被盗后执行高危配置变更或资金操作。'
    : '请立即前往个人中心扫描绑定 Google Authenticator 并启用二步验证，加固后台核心权限安全。'
})

interface KpiItem {
  label: string
  value: string
  isNetProfit?: boolean
  rawProfit?: string | number
}

function buildMetrics(scope: 'today' | 'total'): KpiItem[] {
  const data = report.value
  const group = scope === 'today' ? data?.today : data?.total
  const memberCount =
    scope === 'today'
      ? (data?.todayRegisterCount ?? group?.registerCount ?? group?.memberCount ?? data?.todayMemberCount)
      : (data?.totalRegisterCount ?? group?.memberCount ?? group?.registerCount ?? data?.totalMemberCount)
  const rechargeAmount =
    (scope === 'today' ? data?.todayRechargeAmount : data?.totalRechargeAmount) ??
    group?.rechargeAmount
  const withdrawAmount =
    (scope === 'today' ? data?.todayWithdrawAmount : data?.totalWithdrawAmount) ??
    group?.withdrawAmount
  const validBetAmount =
    (scope === 'today'
      ? (data?.todayValidBet ?? data?.todayValidBetAmount)
      : (data?.totalValidBet ?? data?.totalValidBetAmount)) ??
    group?.validBetAmount ??
    group?.betAmount
  const payoutAmount =
    (scope === 'today'
      ? (data?.todayWinAmount ?? data?.todayPayoutAmount)
      : (data?.totalWinAmount ?? data?.totalPayoutAmount)) ??
    group?.payoutAmount ??
    group?.winAmount
  const netProfit =
    (scope === 'today' ? data?.todayNetProfit : data?.totalNetProfit) ?? group?.netProfit

  return [
    {
      label: scope === 'today' ? '今日注册会员' : '累计注册会员',
      value: memberCount !== undefined && memberCount !== null ? String(memberCount) : '--'
    },
    {
      label: scope === 'today' ? '今日充值总额' : '累计充值总额',
      value: data ? formatAmount(rechargeAmount, 2) : '--'
    },
    {
      label: scope === 'today' ? '今日提现总额' : '累计提现总额',
      value: data ? formatAmount(withdrawAmount, 2) : '--'
    },
    {
      label: scope === 'today' ? '今日有效投注' : '累计有效投注',
      value: data ? formatAmount(validBetAmount, 2) : '--'
    },
    {
      label: scope === 'today' ? '今日派彩总额' : '累计派彩总额',
      value: data ? formatAmount(payoutAmount, 2) : '--'
    },
    {
      label: scope === 'today' ? '今日平台净盈亏' : '累计平台净盈亏',
      value: data ? formatAmount(netProfit, 2) : '--',
      isNetProfit: true,
      rawProfit: netProfit
    }
  ]
}

const todayKpis = computed(() => buildMetrics('today'))
const totalKpis = computed(() => buildMetrics('total'))

interface TodoItem {
  key: string
  label: string
  count: number
  route: string
  desc: string
  colorClass: string
}

const todoItems = computed<TodoItem[]>(() => [
  {
    key: 'recharge',
    label: '待审充值订单',
    count: Number(report.value?.pendingRechargeCount ?? 0),
    route: '/finance/recharge?status=0',
    desc: '人工核对转账并入账',
    colorClass: 'todo-amber'
  },
  {
    key: 'withdraw',
    label: '待审提现订单',
    count: Number(report.value?.pendingWithdrawCount ?? 0),
    route: '/finance/withdraw?status=0',
    desc: '核验打码与出款账户',
    colorClass: 'todo-rose'
  },
  {
    key: 'replenish',
    label: '待审掉单补单',
    count: Number(report.value?.pendingReplenishCount ?? 0),
    route: '/ops/replenishment?status=PENDING',
    desc: '核查回单流水并补发',
    colorClass: 'todo-blue'
  },
  {
    key: 'workorder',
    label: '待处理自助工单',
    count: Number(report.value?.pendingWorkOrderCount ?? 0),
    route: '/ops/work-orders?status=0',
    desc: '及时响应会员问题反馈',
    colorClass: 'todo-indigo'
  }
])

const circuitOpenChannelCount = computed(() => {
  const fromReport = Number(report.value?.circuitOpenChannelCount ?? 0)
  const fromPoll = Number(pendingTodosStore.counts.circuitOpenChannelCount ?? 0)
  return Math.max(fromReport, fromPoll)
})

const totalPendingCount = computed(() =>
  todoItems.value.reduce((sum, item) => sum + item.count, 0)
)

function profitClass(raw?: string | number): string {
  if (raw === undefined || raw === null || raw === '') return ''
  try {
    const val = new Decimal(raw)
    if (val.gt(0)) return 'amount-positive'
    if (val.lt(0)) return 'amount-negative'
  } catch {
    return ''
  }
  return ''
}

async function loadDashboard(): Promise<void> {
  loading.value = true
  try {
    report.value = await fetchDashboardReport()
  } catch {
    // 全局错误拦截已提示
  } finally {
    loading.value = false
  }
}

async function loadAdminProfile(): Promise<void> {
  try {
    adminProfile.value = await fetchAdminProfile()
  } catch {
    // 静默忽略，不干扰主仪表盘展示
  }
}

onMounted(() => {
  void siteBrandStore.loadPublicBrand()
  void loadAdminProfile()
  void loadDashboard()
})
</script>

<template>
  <div class="dashboard-wrap">
    <el-alert
      v-if="show2faWarningBanner"
      :type="is2faForceRequired ? 'error' : 'warning'"
      show-icon
      :closable="false"
      class="totp-security-alert"
    >
      <template #title>
        <div class="flex flex-wrap items-center justify-between gap-2">
          <span class="font-semibold">{{ twoFaWarningTitle }}</span>
          <el-button
            :type="is2faForceRequired ? 'danger' : 'warning'"
            size="small"
            @click="router.push('/profile#totp')"
          >
            {{ is2faBound ? '前往启用 2FA' : '立即绑定 2FA' }}
          </el-button>
        </div>
      </template>
      <div class="mt-1 text-xs">{{ twoFaWarningDesc }}</div>
    </el-alert>

    <div class="page-card welcome-banner">
      <div>
        <h2 class="welcome-title">欢迎回来，{{ authStore.displayName }}</h2>
        <p class="welcome-desc">
          当前运行于 Game Next 全链路运营平台，实时聚合会员、充提、投注、派彩与净盈亏核心指标。
        </p>
      </div>
      <el-button type="primary" plain :loading="loading" @click="loadDashboard">
        刷新数据
      </el-button>
    </div>

    <div
      v-if="circuitOpenChannelCount > 0"
      class="circuit-alert-banner"
      role="alert"
      @click="router.push('/finance/channels')"
    >
      <div class="flex items-center gap-3">
        <el-icon :size="22" class="text-red-600 dark:text-red-400"><WarningFilled /></el-icon>
        <div>
          <div class="font-semibold text-red-700 dark:text-red-300">
            支付通道熔断告警：当前有 {{ circuitOpenChannelCount }} 条通道处于熔断降权状态
          </div>
          <div class="text-xs text-red-600/90 dark:text-red-300/80">
            近 1 小时成功率低于阈值或连续失败超限，已自动触发熔断与降权保护。点击前往通道管理核查并恢复。
          </div>
        </div>
      </div>
      <el-button type="danger" size="small">
        立即处理
        <el-icon class="ml-1"><ArrowRight /></el-icon>
      </el-button>
    </div>

    <div class="page-card todo-radar-card">
      <div class="section-header">
        <div class="flex items-center gap-2">
          <span class="section-title">实时待办工作台</span>
          <el-tag :type="totalPendingCount > 0 ? 'danger' : 'success'" size="small" effect="dark">
            {{ totalPendingCount > 0 ? `共 ${totalPendingCount} 项待处理` : '全部已清零' }}
          </el-tag>
        </div>
        <span class="text-xs text-slate-500 dark:text-slate-400">点击卡片直达对应待审核列表</span>
      </div>
      <el-row :gutter="14">
        <el-col
          v-for="item in todoItems"
          :key="item.key"
          :xs="24"
          :sm="12"
          :md="6"
        >
          <div
            class="todo-card"
            :class="[item.colorClass, { 'todo-card-active': item.count > 0 }]"
            @click="router.push(item.route)"
          >
            <div class="todo-card-top">
              <span class="todo-label">{{ item.label }}</span>
              <el-icon class="todo-arrow"><ArrowRight /></el-icon>
            </div>
            <div class="todo-count-row">
              <span class="todo-count">{{ item.count }}</span>
              <span class="todo-unit">笔</span>
            </div>
            <div class="todo-desc">{{ item.desc }}</div>
          </div>
        </el-col>
      </el-row>
    </div>

    <div class="page-card">
      <div class="section-title">快捷业务入口</div>
      <div class="quick-actions">
        <el-button type="primary" :icon="DataAnalysis" @click="router.push('/report/daily')">
          每日汇总报表
        </el-button>
        <el-button type="primary" plain :icon="TrendCharts" @click="router.push('/report/agent')">
          代理业绩报表
        </el-button>
        <el-button type="success" plain @click="router.push('/system/site-config')">
          站点白标配置
        </el-button>
        <el-button type="warning" :icon="Money" @click="router.push('/finance/recharge')">
          充值订单审核
        </el-button>
        <el-button type="danger" :icon="Wallet" @click="router.push('/finance/withdraw')">
          提现订单审核
        </el-button>
        <el-button :icon="DocumentChecked" @click="router.push('/ops/replenishment')">
          掉单补单审核
        </el-button>
        <el-button :icon="User" @click="router.push('/member/list')">会员管理</el-button>
        <el-button :icon="Tickets" @click="router.push('/finance/ledger')">账变流水</el-button>
        <el-button :icon="Bell" @click="router.push('/ops/notices')">站点公告</el-button>
        <el-button :icon="ChatDotRound" @click="router.push('/ops/messages')">站内信</el-button>
        <el-button :icon="Service" @click="router.push('/ops/work-orders')">自助工单</el-button>
        <el-button :icon="Coin" @click="router.push('/growth/rebate')">返佣记录</el-button>
      </div>
    </div>

    <div class="page-card">
      <div class="section-header">
        <div class="flex items-center gap-2">
          <span class="section-title">今日实时运营指标</span>
          <el-tag type="warning" size="small" effect="plain">
            币种：{{ siteBrandStore.currencyCode }} ({{ siteBrandStore.currencySymbol }})
          </el-tag>
        </div>
        <el-tag type="success" size="small" effect="plain">实时聚合</el-tag>
      </div>
      <el-row :gutter="14">
        <el-col
          v-for="(item, idx) in todayKpis"
          :key="`today-${idx}`"
          :xs="24"
          :sm="12"
          :md="8"
          :lg="4"
        >
          <div class="kpi-box kpi-box-today">
            <div class="kpi-label">{{ item.label }}</div>
            <div
              class="kpi-value"
              :class="item.isNetProfit ? profitClass(item.rawProfit) : ''"
            >
              {{ item.value }}
            </div>
          </div>
        </el-col>
      </el-row>
    </div>

    <div class="page-card">
      <div class="section-header">
        <span class="section-title">平台累计核心指标</span>
        <el-tag type="info" size="small" effect="plain">全站汇总</el-tag>
      </div>
      <el-row :gutter="14">
        <el-col
          v-for="(item, idx) in totalKpis"
          :key="`total-${idx}`"
          :xs="24"
          :sm="12"
          :md="8"
          :lg="4"
        >
          <div class="kpi-box kpi-box-total">
            <div class="kpi-label">{{ item.label }}</div>
            <div
              class="kpi-value"
              :class="item.isNetProfit ? profitClass(item.rawProfit) : ''"
            >
              {{ item.value }}
            </div>
          </div>
        </el-col>
      </el-row>
    </div>
  </div>
</template>

<style scoped>
.dashboard-wrap {
  display: flex;
  flex-direction: column;
  gap: 16px;
}

.welcome-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}

.welcome-title {
  margin: 0 0 6px;
  font-size: 18px;
  font-weight: 700;
  color: #0f172a;
}

.welcome-desc {
  margin: 0;
  font-size: 13px;
  color: #64748b;
}

.section-header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 14px;
}

.section-title {
  font-size: 15px;
  font-weight: 600;
  color: #0f172a;
  margin-bottom: 14px;
}

.section-header .section-title {
  margin-bottom: 0;
}

.kpi-box {
  border-radius: 8px;
  padding: 16px;
  margin-bottom: 12px;
  border: 1px solid #e2e8f0;
  background-color: #f8fafc;
}

.kpi-box-today {
  border-left: 3px solid #2563eb;
}

.kpi-box-total {
  border-left: 3px solid #f59e0b;
}

.kpi-label {
  font-size: 12px;
  color: #64748b;
  margin-bottom: 8px;
}

.kpi-value {
  font-size: 20px;
  font-weight: 700;
  color: #0f172a;
  font-variant-numeric: tabular-nums;
  word-break: break-all;
}

.quick-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.quick-actions :deep(.el-button:not(.el-button--primary):not(.el-button--warning):not(.el-button--danger):not(.el-button--success)) {
  color: #1e293b;
  border-color: #cbd5e1;
  font-weight: 500;
}

.quick-actions :deep(.el-button:not(.el-button--primary):not(.el-button--warning):not(.el-button--danger):not(.el-button--success):hover) {
  color: #0f172a;
  border-color: #94a3b8;
  background-color: #f8fafc;
}

.quick-actions :deep(.el-button.is-plain.el-button--primary) {
  color: #1d4ed8;
  border-color: #93c5fd;
  background-color: #eff6ff;
  font-weight: 500;
}

.quick-actions :deep(.el-button.is-plain.el-button--success) {
  color: #15803d;
  border-color: #86efac;
  background-color: #f0fdf4;
  font-weight: 500;
}

html.dark .quick-actions :deep(.el-button:not(.el-button--primary):not(.el-button--warning):not(.el-button--danger):not(.el-button--success)) {
  color: #e2e8f0;
  border-color: #475569;
  background-color: #1e293b;
}

html.dark .quick-actions :deep(.el-button.is-plain.el-button--primary) {
  color: #93c5fd;
  border-color: #2563eb;
  background-color: rgba(37, 99, 235, 0.16);
}

html.dark .quick-actions :deep(.el-button.is-plain.el-button--success) {
  color: #86efac;
  border-color: #16a34a;
  background-color: rgba(22, 163, 74, 0.16);
}

.circuit-alert-banner {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 14px 18px;
  border-radius: 12px;
  border: 1px solid #f87171;
  background: linear-gradient(90deg, #fef2f2 0%, #fee2e2 100%);
  cursor: pointer;
  transition: transform 0.15s ease, box-shadow 0.15s ease;
}

.circuit-alert-banner:hover {
  transform: translateY(-1px);
  box-shadow: 0 6px 16px rgba(220, 38, 38, 0.14);
}

html.dark .circuit-alert-banner {
  border-color: #991b1b;
  background: linear-gradient(90deg, rgba(127, 29, 29, 0.38) 0%, rgba(153, 27, 27, 0.25) 100%);
}

.todo-radar-card {
  border-top: 3px solid #f59e0b;
}

.todo-card {
  border-radius: 10px;
  padding: 14px 16px;
  border: 1px solid #e2e8f0;
  background: #f8fafc;
  cursor: pointer;
  transition: all 0.2s ease;
  margin-bottom: 8px;
}

.todo-card:hover {
  transform: translateY(-2px);
  box-shadow: 0 6px 16px rgba(15, 23, 42, 0.08);
}

.todo-card-active.todo-amber {
  border-color: #f59e0b;
  background: linear-gradient(135deg, #fffbeb 0%, #fef3c7 100%);
}

.todo-card-active.todo-rose {
  border-color: #f43f5e;
  background: linear-gradient(135deg, #fff1f2 0%, #ffe4e6 100%);
}

.todo-card-active.todo-blue {
  border-color: #3b82f6;
  background: linear-gradient(135deg, #eff6ff 0%, #dbeafe 100%);
}

.todo-card-active.todo-indigo {
  border-color: #6366f1;
  background: linear-gradient(135deg, #eef2ff 0%, #e0e7ff 100%);
}

.todo-card-top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 8px;
}

.todo-label {
  font-size: 13px;
  font-weight: 600;
  color: #334155;
}

.todo-arrow {
  color: #64748b;
  font-size: 14px;
}

.todo-count-row {
  display: flex;
  align-items: baseline;
  gap: 4px;
  margin-bottom: 4px;
}

.todo-count {
  font-size: 26px;
  font-weight: 800;
  color: #0f172a;
  line-height: 1.1;
  font-variant-numeric: tabular-nums;
}

.todo-card-active .todo-count {
  color: #b91c1c;
}

.todo-unit {
  font-size: 12px;
  color: #64748b;
}

.todo-desc {
  font-size: 12px;
  color: #64748b;
}

html.dark .welcome-title,
html.dark .section-title,
html.dark .kpi-value,
html.dark .todo-count {
  color: #f1f5f9;
}

html.dark .welcome-desc,
html.dark .kpi-label,
html.dark .todo-label,
html.dark .todo-desc,
html.dark .todo-unit {
  color: #94a3b8;
}

html.dark .kpi-box,
html.dark .todo-card {
  background-color: #1e293b;
  border-color: #334155;
}

html.dark .todo-card-active {
  background: rgba(245, 158, 11, 0.14);
  border-color: #f59e0b;
}

html.dark .todo-card-active .todo-count {
  color: #fbbf24;
}
</style>
