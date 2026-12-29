<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { Download, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import Decimal from 'decimal.js'
import {
  fetchAdvancedReport,
  fetchCohortReport,
  fetchLoginActiveReport,
  fetchLtvLifecycleReport,
  fetchTrialRoiReport
} from '@/api/report'
import MemberQuickDrawer from '@/components/MemberQuickDrawer.vue'
import TrendChartCard from '@/components/TrendChartCard.vue'
import type {
  AdvancedReportResponse,
  AdvancedRetentionSummary,
  AdvancedSafeDailyRecord,
  CohortRetentionRecord,
  DuplicatePhoneGroupRecord,
  LoginActiveDailyRecord,
  LoginActiveResponse,
  LtvLifecycleRecord,
  PageResult,
  TrialRoiRecord
} from '@/types/api'
import { exportToCsv } from '@/utils/csv'
import { extractPageList, formatAmount } from '@/utils/format'

interface DepositTierRow {
  tierLabel: string
  userCount: number
  totalAmount: string | number
}

const activeTab = ref<'overview' | 'cohort' | 'ltv' | 'trial-roi' | 'login-active'>('overview')

const loading = ref(false)
const days = ref<number>(7)
const reportData = ref<AdvancedReportResponse>({})

// 会员全景抽屉（用于同号排查快捷穿透）
const drawerVisible = ref(false)
const drawerUserId = ref<string | number | null>(null)
const drawerAccount = ref('')

function openMemberDrawer(userId?: string | number | null, account?: string): void {
  drawerUserId.value = userId ?? null
  drawerAccount.value = account || ''
  drawerVisible.value = true
}

// Cohort 留存矩阵状态
const cohortLoading = ref(false)
const cohortDays = ref<number>(14)
const cohortChannelCode = ref('')
const cohortRows = ref<CohortRetentionRecord[]>([])
const cohortLoaded = ref(false)

// Tab 3: 会员 LTV 生命周期
const ltvLoading = ref(false)
const ltvLoaded = ref(false)
const ltvDays = ref<number>(30)
const ltvChannelCode = ref('')
const ltvExcludeTest = ref(true)
const ltvRows = ref<LtvLifecycleRecord[]>([])

// Tab 4: 试玩转化与 ROI
const trialLoading = ref(false)
const trialLoaded = ref(false)
const trialDays = ref<number>(30)
const trialChannelCode = ref('')
const trialExcludeTest = ref(true)
const trialRows = ref<TrialRoiRecord[]>([])

// Tab 5: 登录活跃与同号排查
const loginLoading = ref(false)
const loginLoaded = ref(false)
const loginDays = ref<number>(14)
const loginExcludeTest = ref(true)
const loginDailyRows = ref<LoginActiveDailyRecord[]>([])
const duplicatePhones = ref<DuplicatePhoneGroupRecord[]>([])

const depositTierRows = computed<DepositTierRow[]>(() => {
  const tiers = reportData.value.depositTiers ?? {}
  return [
    {
      tierLabel: '首充用户',
      userCount: Number(tiers.firstDepositUsers ?? 0),
      totalAmount: tiers.firstDepositAmount ?? 0
    },
    {
      tierLabel: '二充用户',
      userCount: Number(tiers.secondDepositUsers ?? 0),
      totalAmount: tiers.secondDepositAmount ?? 0
    },
    {
      tierLabel: '三充及以上',
      userCount: Number(tiers.thirdPlusDepositUsers ?? 0),
      totalAmount: tiers.thirdPlusDepositAmount ?? 0
    }
  ]
})

const retentionSummary = computed<AdvancedRetentionSummary>(() => {
  return reportData.value.retentionSummary ?? {}
})

const safeDaily = computed<AdvancedSafeDailyRecord[]>(() => {
  return Array.isArray(reportData.value.safeDaily) ? reportData.value.safeDaily : []
})

function resolveAvgAmount(row: DepositTierRow): string {
  if (row.userCount <= 0) return '0.00'
  try {
    return new Decimal(row.totalAmount || 0).div(row.userCount).toFixed(2)
  } catch {
    return '0.00'
  }
}

const retentionCards = computed(() => {
  const r = retentionSummary.value
  return [
    {
      label: '总会员数',
      value: String(r.totalMembers ?? 0),
      highlight: 'text-blue-600'
    },
    {
      label: '今日活跃',
      value: String(r.activeToday ?? 0),
      highlight: 'text-emerald-600'
    },
    {
      label: '近 7 日活跃',
      value: String(r.active7d ?? 0),
      highlight: 'text-indigo-600'
    },
    {
      label: '累计已充值会员',
      value: String(r.rechargedMembers ?? 0),
      highlight: 'text-amber-600'
    }
  ]
})

function unwrapCohortList(
  res: CohortRetentionRecord[] | PageResult<CohortRetentionRecord>
): CohortRetentionRecord[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function getRegCount(row: CohortRetentionRecord): number {
  return Number(row.regCount ?? row.registerCount ?? row.newUsers ?? 0)
}

/**
 * 将后端留存率统一归一化为 0~100 百分比数值；无数据返回 null
 */
function normalizeRetentionPct(
  rawRate: number | string | null | undefined,
  retainedCount: number | null | undefined,
  regCount: number
): number | null {
  if (rawRate === null || rawRate === undefined || rawRate === '') {
    if (retainedCount !== null && retainedCount !== undefined && regCount > 0) {
      return Number(((Number(retainedCount) / regCount) * 100).toFixed(2))
    }
    return null
  }
  const str = String(rawRate).trim()
  const hasPercent = str.endsWith('%')
  const num = Number(hasPercent ? str.slice(0, -1) : str)
  if (Number.isNaN(num)) return null

  if (
    !hasPercent &&
    num > 0 &&
    num <= 1 &&
    retainedCount !== null &&
    retainedCount !== undefined &&
    regCount > 0 &&
    Math.abs(Number(retainedCount) / regCount - num) < 0.02
  ) {
    return Number((num * 100).toFixed(2))
  }
  return Number(num.toFixed(2))
}

function formatRetentionText(
  rawRate: number | string | null | undefined,
  retainedCount: number | null | undefined,
  regCount: number
): string {
  const pct = normalizeRetentionPct(rawRate, retainedCount, regCount)
  if (pct === null) return '-'
  return `${pct.toFixed(2)}%`
}

function resolveHeatmapStyle(
  rawRate: number | string | null | undefined,
  retainedCount: number | null | undefined,
  regCount: number
): Record<string, string> {
  const pct = normalizeRetentionPct(rawRate, retainedCount, regCount)
  if (pct === null) {
    return { color: '#9ca3af' }
  }
  if (pct <= 0) {
    return {
      backgroundColor: 'rgba(16, 185, 129, 0.04)',
      color: '#6b7280'
    }
  }
  const clamped = Math.min(Math.max(pct, 0), 100)
  const alpha = (0.08 + (clamped / 100) * 0.62).toFixed(2)
  const textColor = clamped >= 60 ? '#ffffff' : '#065f46'
  return {
    backgroundColor: `rgba(16, 185, 129, ${alpha})`,
    color: textColor,
    fontWeight: '600'
  }
}

const cohortDayColumns = [
  { key: 'd1', label: 'D1 次日留存', rateKey: 'd1Rate', countKey: 'd1Count' },
  { key: 'd3', label: 'D3 三日留存', rateKey: 'd3Rate', countKey: 'd3Count' },
  { key: 'd7', label: 'D7 七日留存', rateKey: 'd7Rate', countKey: 'd7Count' },
  { key: 'd14', label: 'D14 十四日留存', rateKey: 'd14Rate', countKey: 'd14Count' },
  { key: 'd30', label: 'D30 三十日留存', rateKey: 'd30Rate', countKey: 'd30Count' }
] as const

async function loadReport(): Promise<void> {
  loading.value = true
  try {
    reportData.value = await fetchAdvancedReport(days.value)
  } finally {
    loading.value = false
  }
}

async function loadCohortReport(): Promise<void> {
  cohortLoading.value = true
  try {
    const res = await fetchCohortReport({
      days: cohortDays.value,
      channelCode: cohortChannelCode.value.trim() || undefined
    })
    cohortRows.value = unwrapCohortList(res)
    cohortLoaded.value = true
  } finally {
    cohortLoading.value = false
  }
}

function handleCohortReset(): void {
  cohortDays.value = 14
  cohortChannelCode.value = ''
  void loadCohortReport()
}

// ==================== LTV 生命周期 ====================
function unwrapArray<T>(res: T[] | PageResult<T>): T[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function toDec(val: string | number | null | undefined): Decimal {
  if (val === null || val === undefined || val === '') return new Decimal(0)
  try {
    return new Decimal(val)
  } catch {
    return new Decimal(0)
  }
}

function formatPct(raw: string | number | null | undefined, num = 0, denom = 0): string {
  if (raw !== null && raw !== undefined && raw !== '') {
    const str = String(raw).trim()
    const n = Number(str.endsWith('%') ? str.slice(0, -1) : str)
    if (!Number.isNaN(n)) {
      const pct = !str.endsWith('%') && n > 0 && n <= 1 ? n * 100 : n
      return `${pct.toFixed(2)}%`
    }
  }
  if (denom <= 0) return '0.00%'
  return `${((num / denom) * 100).toFixed(2)}%`
}

const ltvSummary = computed(() => {
  let reg = 0
  let depUsers = 0
  let recharge = new Decimal(0)
  let withdraw = new Decimal(0)
  let net = new Decimal(0)
  for (const r of ltvRows.value) {
    reg += Number(r.registerCount ?? r.regCount ?? 0)
    depUsers += Number(r.depositUsers ?? r.rechargeUsers ?? 0)
    const rc = toDec(r.totalRecharge ?? r.rechargeAmount)
    const wd = toDec(r.totalWithdraw ?? r.withdrawAmount)
    recharge = recharge.plus(rc)
    withdraw = withdraw.plus(wd)
    net = net.plus(
      r.netContribution !== undefined || r.netAmount !== undefined
        ? toDec(r.netContribution ?? r.netAmount)
        : rc.minus(wd)
    )
  }
  const arpu = reg > 0 ? recharge.div(reg).toFixed(2) : '0.00'
  const arppu = depUsers > 0 ? recharge.div(depUsers).toFixed(2) : '0.00'
  return {
    reg,
    depUsers,
    recharge: recharge.toFixed(2),
    withdraw: withdraw.toFixed(2),
    net: net.toFixed(2),
    netRaw: net,
    arpu,
    arppu
  }
})

const ltvChart = computed(() => ({
  categories: ltvRows.value.map((r) => r.regDate || r.statDate || r.date || r.channelCode || '-'),
  series: [
    {
      name: '累计充值',
      color: '#10b981',
      data: ltvRows.value.map((r) => Number(r.totalRecharge ?? r.rechargeAmount ?? 0))
    },
    {
      name: '累计提现',
      color: '#f59e0b',
      data: ltvRows.value.map((r) => Number(r.totalWithdraw ?? r.withdrawAmount ?? 0))
    },
    {
      name: '净贡献',
      color: '#2563eb',
      data: ltvRows.value.map((r) =>
        Number(
          r.netContribution ??
            r.netAmount ??
            toDec(r.totalRecharge ?? r.rechargeAmount)
              .minus(toDec(r.totalWithdraw ?? r.withdrawAmount))
              .toNumber()
        )
      )
    }
  ]
}))

async function loadLtvReport(): Promise<void> {
  ltvLoading.value = true
  try {
    const res = await fetchLtvLifecycleReport({
      days: ltvDays.value,
      channelCode: ltvChannelCode.value.trim() || undefined,
      excludeTest: ltvExcludeTest.value
    })
    ltvRows.value = unwrapArray(res)
    ltvLoaded.value = true
  } finally {
    ltvLoading.value = false
  }
}

function handleLtvReset(): void {
  ltvDays.value = 30
  ltvChannelCode.value = ''
  ltvExcludeTest.value = true
  void loadLtvReport()
}

function handleExportLtvCsv(): void {
  if (ltvRows.value.length === 0) {
    ElMessage.warning('暂无可导出的 LTV 生命周期数据')
    return
  }
  exportToCsv(
    `ltv-lifecycle-${ltvDays.value}d.csv`,
    ['注册日期', '渠道', '注册人数', '充值人数', '累计充值', '累计提现', '净贡献', 'ARPU', 'ARPPU'],
    ltvRows.value.map((r) => {
      const reg = Number(r.registerCount ?? r.regCount ?? 0)
      const dep = Number(r.depositUsers ?? r.rechargeUsers ?? 0)
      const rc = toDec(r.totalRecharge ?? r.rechargeAmount)
      const wd = toDec(r.totalWithdraw ?? r.withdrawAmount)
      const net =
        r.netContribution !== undefined || r.netAmount !== undefined
          ? toDec(r.netContribution ?? r.netAmount)
          : rc.minus(wd)
      const arpu = r.arpu !== undefined ? formatAmount(r.arpu) : reg > 0 ? rc.div(reg).toFixed(2) : '0.00'
      const arppu = r.arppu !== undefined ? formatAmount(r.arppu) : dep > 0 ? rc.div(dep).toFixed(2) : '0.00'
      return [
        r.regDate || r.statDate || r.date || '-',
        r.channelCode || '全部',
        reg,
        dep,
        rc.toFixed(2),
        wd.toFixed(2),
        net.toFixed(2),
        arpu,
        arppu
      ]
    })
  )
  ElMessage.success('会员 LTV 生命周期 CSV 导出成功')
}

// ==================== 试玩转化与 ROI ====================
const trialSummary = computed(() => {
  let trialUsers = 0
  let regUsers = 0
  let fdUsers = 0
  let fdAmt = new Decimal(0)
  let adCost = new Decimal(0)
  for (const r of trialRows.value) {
    trialUsers += Number(r.trialUsers ?? r.trialCount ?? 0)
    regUsers += Number(r.registerUsers ?? r.registerCount ?? 0)
    fdUsers += Number(r.firstDepositUsers ?? r.firstRechargeUsers ?? 0)
    fdAmt = fdAmt.plus(toDec(r.firstDepositAmount))
    adCost = adCost.plus(toDec(r.adCost ?? r.costAmount))
  }
  const roi = adCost.gt(0) ? fdAmt.minus(adCost).div(adCost).mul(100).toFixed(2) : '0.00'
  return {
    trialUsers,
    regUsers,
    fdUsers,
    fdAmt: fdAmt.toFixed(2),
    adCost: adCost.toFixed(2),
    roi
  }
})

const trialChart = computed(() => ({
  categories: trialRows.value.map((r) => r.channelName || r.channelCode || r.statDate || r.date || '-'),
  series: [
    {
      name: '试玩人数',
      color: '#6366f1',
      data: trialRows.value.map((r) => Number(r.trialUsers ?? r.trialCount ?? 0))
    },
    {
      name: '注册人数',
      color: '#10b981',
      data: trialRows.value.map((r) => Number(r.registerUsers ?? r.registerCount ?? 0))
    },
    {
      name: '首充人数',
      color: '#f59e0b',
      data: trialRows.value.map((r) => Number(r.firstDepositUsers ?? r.firstRechargeUsers ?? 0))
    }
  ]
}))

async function loadTrialRoiReport(): Promise<void> {
  trialLoading.value = true
  try {
    const res = await fetchTrialRoiReport({
      days: trialDays.value,
      channelCode: trialChannelCode.value.trim() || undefined,
      excludeTest: trialExcludeTest.value
    })
    trialRows.value = unwrapArray(res)
    trialLoaded.value = true
  } finally {
    trialLoading.value = false
  }
}

function handleTrialReset(): void {
  trialDays.value = 30
  trialChannelCode.value = ''
  trialExcludeTest.value = true
  void loadTrialRoiReport()
}

function handleExportTrialCsv(): void {
  if (trialRows.value.length === 0) {
    ElMessage.warning('暂无可导出的试玩转化与 ROI 数据')
    return
  }
  exportToCsv(
    `trial-roi-${trialDays.value}d.csv`,
    ['日期/渠道', '试玩人数', '注册人数', '注册转化率', '首充人数', '首充转化率', '首充总额', '投放成本', 'ROI%'],
    trialRows.value.map((r) => {
      const t = Number(r.trialUsers ?? r.trialCount ?? 0)
      const reg = Number(r.registerUsers ?? r.registerCount ?? 0)
      const fd = Number(r.firstDepositUsers ?? r.firstRechargeUsers ?? 0)
      const fdAmt = toDec(r.firstDepositAmount)
      const cost = toDec(r.adCost ?? r.costAmount)
      const roiText =
        r.roiPercent !== undefined || r.roi !== undefined
          ? `${formatAmount(r.roiPercent ?? r.roi)}%`
          : cost.gt(0)
            ? `${fdAmt.minus(cost).div(cost).mul(100).toFixed(2)}%`
            : '0.00%'
      return [
        r.channelName || r.channelCode || r.statDate || r.date || '-',
        t,
        reg,
        formatPct(r.regConversionRate, reg, t),
        fd,
        formatPct(r.firstDepositConversionRate, fd, reg),
        fdAmt.toFixed(2),
        cost.toFixed(2),
        roiText
      ]
    })
  )
  ElMessage.success('试玩转化与 ROI CSV 导出成功')
}

// ==================== 登录活跃与同号排查 ====================
const loginChart = computed(() => {
  const sorted = [...loginDailyRows.value].sort((a, b) =>
    (a.statDate || a.date || '').localeCompare(b.statDate || b.date || '')
  )
  return {
    categories: sorted.map((r) => r.statDate || r.date || '-'),
    series: [
      {
        name: '日活人数 (DAU)',
        color: '#2563eb',
        data: sorted.map((r) => Number(r.dau ?? r.activeUsers ?? 0))
      },
      {
        name: '登录次数',
        color: '#10b981',
        data: sorted.map((r) => Number(r.loginCount ?? 0))
      }
    ]
  }
})

function normalizeAccountList(raw?: string[] | string): string[] {
  if (!raw) return []
  if (Array.isArray(raw)) return raw
  return String(raw)
    .split(/[,，\s]+/)
    .map((s) => s.trim())
    .filter(Boolean)
}

async function loadLoginActiveReport(): Promise<void> {
  loginLoading.value = true
  try {
    const res = await fetchLoginActiveReport({
      days: loginDays.value,
      excludeTest: loginExcludeTest.value
    })
    if (Array.isArray(res)) {
      loginDailyRows.value = res
      duplicatePhones.value = []
    } else if ('daily' in (res as LoginActiveResponse) || 'duplicatePhones' in (res as LoginActiveResponse)) {
      const obj = res as LoginActiveResponse
      loginDailyRows.value = Array.isArray(obj.daily) ? obj.daily : []
      duplicatePhones.value = Array.isArray(obj.duplicatePhones) ? obj.duplicatePhones : []
    } else {
      loginDailyRows.value = extractPageList(res as PageResult<LoginActiveDailyRecord>)
      duplicatePhones.value = []
    }
    loginLoaded.value = true
  } finally {
    loginLoading.value = false
  }
}

function handleExportLoginCsv(): void {
  if (loginDailyRows.value.length === 0 && duplicatePhones.value.length === 0) {
    ElMessage.warning('暂无可导出的登录活跃数据')
    return
  }
  exportToCsv(
    `login-active-${loginDays.value}d.csv`,
    ['统计日期', 'DAU 日活', '登录次数', '人均登录频次', '独立设备数', '独立IP数'],
    loginDailyRows.value.map((r) => {
      const dau = Number(r.dau ?? r.activeUsers ?? 0)
      const cnt = Number(r.loginCount ?? 0)
      const freq = r.avgLoginFreq !== undefined ? String(r.avgLoginFreq) : dau > 0 ? (cnt / dau).toFixed(2) : '0.00'
      return [
        r.statDate || r.date || '-',
        dau,
        cnt,
        freq,
        r.uniqueDevices ?? '-',
        r.uniqueIps ?? '-'
      ]
    })
  )
  ElMessage.success('登录活跃报表 CSV 导出成功')
}

watch(activeTab, (tab) => {
  if (tab === 'cohort' && !cohortLoaded.value) void loadCohortReport()
  if (tab === 'ltv' && !ltvLoaded.value) void loadLtvReport()
  if (tab === 'trial-roi' && !trialLoaded.value) void loadTrialRoiReport()
  if (tab === 'login-active' && !loginLoaded.value) void loadLoginActiveReport()
})

onMounted(() => {
  void loadReport()
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab">
      <el-tab-pane label="多维分析概览" name="overview">
        <div v-loading="loading" class="space-y-4">
          <!-- 顶部筛选栏 -->
          <div class="search-bar" style="justify-content: space-between; margin-bottom: 0">
            <div class="flex items-center gap-3">
              <span class="text-base font-semibold">多维运营分析报表</span>
              <el-radio-group v-model="days" size="small" @change="loadReport">
                <el-radio-button :value="7">近 7 天</el-radio-button>
                <el-radio-button :value="14">近 14 天</el-radio-button>
                <el-radio-button :value="30">近 30 天</el-radio-button>
              </el-radio-group>
            </div>
            <el-button type="primary" :icon="Refresh" @click="loadReport">刷新数据</el-button>
          </div>

          <!-- 模块一：会员活跃留存概览 -->
          <div class="rounded-lg border border-slate-200 p-4 dark:border-slate-700">
            <div class="mb-3 flex items-center justify-between">
              <h3 class="m-0 text-sm font-semibold">会员活跃留存概览</h3>
            </div>
            <div class="grid grid-cols-2 gap-4 lg:grid-cols-4">
              <div
                v-for="item in retentionCards"
                :key="item.label"
                class="rounded-lg border border-slate-200 bg-slate-50/70 p-4 dark:border-slate-700 dark:bg-slate-800/60"
              >
                <div class="text-xs text-slate-500 dark:text-slate-400">{{ item.label }}</div>
                <div class="mt-2 text-2xl font-bold tabular-nums" :class="item.highlight">
                  {{ item.value }}
                </div>
              </div>
            </div>
          </div>

          <!-- 模块二：首充/二充/三充转化统计 -->
          <div class="rounded-lg border border-slate-200 p-4 dark:border-slate-700">
            <div class="mb-3 flex items-center justify-between">
              <h3 class="m-0 text-sm font-semibold">首充 / 二充 / 三充转化统计</h3>
            </div>
            <el-table :data="depositTierRows" border stripe>
              <el-table-column label="充值层级" min-width="140">
                <template #default="{ row }">
                  <el-tag type="primary" effect="plain">{{ row.tierLabel }}</el-tag>
                </template>
              </el-table-column>
              <el-table-column prop="userCount" label="达成人数" width="160" align="right" />
              <el-table-column label="充值总额" min-width="180" align="right">
                <template #default="{ row }">
                  <span class="amount-positive">{{ formatAmount(row.totalAmount) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="人均充值" min-width="160" align="right">
                <template #default="{ row }">
                  <span class="amount-neutral">{{ resolveAvgAmount(row) }}</span>
                </template>
              </el-table-column>
            </el-table>
          </div>

          <!-- 模块三：保险箱存取与结息日报 -->
          <div class="rounded-lg border border-slate-200 p-4 dark:border-slate-700">
            <div class="mb-3 flex items-center justify-between">
              <h3 class="m-0 text-sm font-semibold">保险箱存取与结息日报（近 {{ days }} 天）</h3>
            </div>
            <el-table :data="safeDaily" border stripe>
              <el-table-column label="日期" min-width="140">
                <template #default="{ row }">
                  {{ row.statDate || '-' }}
                </template>
              </el-table-column>
              <el-table-column label="存入金额" min-width="160" align="right">
                <template #default="{ row }">
                  <span class="amount-positive">{{ formatAmount(row.depositAmount) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="取出金额" min-width="160" align="right">
                <template #default="{ row }">
                  <span class="amount-negative">{{ formatAmount(row.withdrawAmount) }}</span>
                </template>
              </el-table-column>
              <el-table-column label="发放利息" min-width="160" align="right">
                <template #default="{ row }">
                  <span class="amount-neutral">{{ formatAmount(row.interestPaid) }}</span>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </div>
      </el-tab-pane>

      <el-tab-pane label="Cohort 留存矩阵" name="cohort">
        <div class="search-bar">
          <el-radio-group v-model="cohortDays" @change="loadCohortReport">
            <el-radio-button :value="7">近 7 天</el-radio-button>
            <el-radio-button :value="14">近 14 天</el-radio-button>
            <el-radio-button :value="30">近 30 天</el-radio-button>
          </el-radio-group>
          <el-input
            v-model="cohortChannelCode"
            placeholder="推广渠道码（选填）"
            clearable
            style="width: 200px"
            @keyup.enter="loadCohortReport"
          />
          <el-button type="primary" :icon="Search" :loading="cohortLoading" @click="loadCohortReport">
            查询
          </el-button>
          <el-button :icon="Refresh" @click="handleCohortReset">重置</el-button>
        </div>

        <el-table v-loading="cohortLoading" :data="cohortRows" border>
          <el-table-column label="注册日期" width="130" fixed="left">
            <template #default="{ row }">
              {{ row.regDate || row.statDate || row.date || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="新增人数" width="110" align="right" fixed="left">
            <template #default="{ row }">
              <span class="font-semibold tabular-nums">{{ getRegCount(row) }}</span>
            </template>
          </el-table-column>
          <el-table-column
            v-for="col in cohortDayColumns"
            :key="col.key"
            :label="col.label"
            min-width="135"
            align="center"
          >
            <template #default="{ row }">
              <div
                class="cohort-cell"
                :style="resolveHeatmapStyle(row[col.rateKey], row[col.countKey], getRegCount(row))"
              >
                <div class="tabular-nums">
                  {{ formatRetentionText(row[col.rateKey], row[col.countKey], getRegCount(row)) }}
                </div>
                <div
                  v-if="row[col.countKey] !== null && row[col.countKey] !== undefined"
                  class="cohort-subcount tabular-nums"
                >
                  {{ row[col.countKey] }} 人
                </div>
              </div>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- Tab 3: 会员 LTV 生命周期 -->
      <el-tab-pane label="会员 LTV 生命周期" name="ltv">
        <div class="search-bar" style="justify-content: space-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-radio-group v-model="ltvDays" @change="loadLtvReport">
              <el-radio-button :value="7">近 7 天</el-radio-button>
              <el-radio-button :value="14">近 14 天</el-radio-button>
              <el-radio-button :value="30">近 30 天</el-radio-button>
              <el-radio-button :value="90">近 90 天</el-radio-button>
            </el-radio-group>
            <el-input
              v-model="ltvChannelCode"
              placeholder="渠道码（选填）"
              clearable
              style="width: 170px"
              @keyup.enter="loadLtvReport"
            />
            <el-switch v-model="ltvExcludeTest" active-text="剔除测试号" @change="loadLtvReport" />
            <el-button type="primary" :icon="Search" :loading="ltvLoading" @click="loadLtvReport">
              查询
            </el-button>
            <el-button :icon="Refresh" @click="handleLtvReset">重置</el-button>
          </div>
          <el-button
            type="success"
            :icon="Download"
            :disabled="ltvRows.length === 0"
            @click="handleExportLtvCsv"
          >
            导出 CSV
          </el-button>
        </div>

        <div class="summary-strip">
          <span>区间汇总：</span>
          <span>注册 <b>{{ ltvSummary.reg }}</b> 人</span>
          <span>充值 <b>{{ ltvSummary.depUsers }}</b> 人</span>
          <span>累计充值 <b class="amount-positive">{{ ltvSummary.recharge }}</b></span>
          <span>累计提现 <b class="amount-negative">{{ ltvSummary.withdraw }}</b></span>
          <span>
            净贡献
            <b :class="ltvSummary.netRaw.gte(0) ? 'amount-positive' : 'amount-negative'">
              {{ ltvSummary.net }}
            </b>
          </span>
          <span>ARPU <b>{{ ltvSummary.arpu }}</b></span>
          <span>ARPPU <b>{{ ltvSummary.arppu }}</b></span>
        </div>

        <TrendChartCard
          title="会员 LTV 充值 / 提现 / 净贡献趋势"
          subtitle="按注册日或渠道维度衡量用户全生命周期价值"
          type="line"
          :loading="ltvLoading"
          :categories="ltvChart.categories"
          :series="ltvChart.series"
          empty-text="暂无 LTV 生命周期数据"
        />

        <el-table v-loading="ltvLoading" :data="ltvRows" border stripe>
          <template #empty><el-empty description="暂无会员 LTV 生命周期数据" /></template>
          <el-table-column label="注册日期" width="125" align="center" fixed="left">
            <template #default="{ row }">{{ row.regDate || row.statDate || row.date || '-' }}</template>
          </el-table-column>
          <el-table-column label="渠道" width="115">
            <template #default="{ row }">{{ row.channelCode || '全部' }}</template>
          </el-table-column>
          <el-table-column label="注册人数" width="100" align="right">
            <template #default="{ row }">{{ row.registerCount ?? row.regCount ?? 0 }}</template>
          </el-table-column>
          <el-table-column label="充值人数" width="100" align="right">
            <template #default="{ row }">{{ row.depositUsers ?? row.rechargeUsers ?? 0 }}</template>
          </el-table-column>
          <el-table-column label="累计充值" min-width="130" align="right">
            <template #default="{ row }">
              <span class="amount-positive">{{ formatAmount(row.totalRecharge ?? row.rechargeAmount) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="累计提现" min-width="130" align="right">
            <template #default="{ row }">
              <span class="amount-negative">{{ formatAmount(row.totalWithdraw ?? row.withdrawAmount) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="净贡献" min-width="130" align="right">
            <template #default="{ row }">
              <span
                :class="
                  (row.netContribution !== undefined || row.netAmount !== undefined
                    ? toDec(row.netContribution ?? row.netAmount)
                    : toDec(row.totalRecharge ?? row.rechargeAmount).minus(toDec(row.totalWithdraw ?? row.withdrawAmount))
                  ).gte(0)
                    ? 'amount-positive'
                    : 'amount-negative'
                "
              >
                {{
                  (row.netContribution !== undefined || row.netAmount !== undefined
                    ? toDec(row.netContribution ?? row.netAmount)
                    : toDec(row.totalRecharge ?? row.rechargeAmount).minus(toDec(row.totalWithdraw ?? row.withdrawAmount))
                  ).toFixed(2)
                }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="ARPU" width="110" align="right">
            <template #default="{ row }">
              {{
                row.arpu !== undefined
                  ? formatAmount(row.arpu)
                  : Number(row.registerCount ?? row.regCount ?? 0) > 0
                    ? toDec(row.totalRecharge ?? row.rechargeAmount)
                        .div(Number(row.registerCount ?? row.regCount))
                        .toFixed(2)
                    : '0.00'
              }}
            </template>
          </el-table-column>
          <el-table-column label="ARPPU" width="110" align="right">
            <template #default="{ row }">
              {{
                row.arppu !== undefined
                  ? formatAmount(row.arppu)
                  : Number(row.depositUsers ?? row.rechargeUsers ?? 0) > 0
                    ? toDec(row.totalRecharge ?? row.rechargeAmount)
                        .div(Number(row.depositUsers ?? row.rechargeUsers))
                        .toFixed(2)
                    : '0.00'
              }}
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- Tab 4: 试玩转化与 ROI -->
      <el-tab-pane label="试玩转化与 ROI" name="trial-roi">
        <div class="search-bar" style="justify-content: space-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-radio-group v-model="trialDays" @change="loadTrialRoiReport">
              <el-radio-button :value="7">近 7 天</el-radio-button>
              <el-radio-button :value="14">近 14 天</el-radio-button>
              <el-radio-button :value="30">近 30 天</el-radio-button>
            </el-radio-group>
            <el-input
              v-model="trialChannelCode"
              placeholder="渠道码（选填）"
              clearable
              style="width: 170px"
              @keyup.enter="loadTrialRoiReport"
            />
            <el-switch v-model="trialExcludeTest" active-text="剔除测试号" @change="loadTrialRoiReport" />
            <el-button type="primary" :icon="Search" :loading="trialLoading" @click="loadTrialRoiReport">
              查询
            </el-button>
            <el-button :icon="Refresh" @click="handleTrialReset">重置</el-button>
          </div>
          <el-button
            type="success"
            :icon="Download"
            :disabled="trialRows.length === 0"
            @click="handleExportTrialCsv"
          >
            导出 CSV
          </el-button>
        </div>

        <div class="summary-strip">
          <span>区间汇总：</span>
          <span>试玩 <b>{{ trialSummary.trialUsers }}</b> 人</span>
          <span>转注册 <b>{{ trialSummary.regUsers }}</b> 人</span>
          <span>首充 <b>{{ trialSummary.fdUsers }}</b> 人</span>
          <span>首充总额 <b class="amount-positive">{{ trialSummary.fdAmt }}</b></span>
          <span>投放成本 <b>{{ trialSummary.adCost }}</b></span>
          <span>综合 ROI <b class="amount-positive">{{ trialSummary.roi }}%</b></span>
        </div>

        <TrendChartCard
          title="试玩 -> 注册 -> 首充转化漏斗"
          subtitle="评估各渠道试玩引流质量与付费回收效率"
          type="bar"
          :loading="trialLoading"
          :categories="trialChart.categories"
          :series="trialChart.series"
          :value-formatter="(v) => `${Math.round(v)} 人`"
          empty-text="暂无试玩转化与 ROI 数据"
        />

        <el-table v-loading="trialLoading" :data="trialRows" border stripe>
          <template #empty><el-empty description="暂无试玩转化与 ROI 数据" /></template>
          <el-table-column label="日期 / 渠道" min-width="140" fixed="left">
            <template #default="{ row }">
              {{ row.channelName || row.channelCode || row.statDate || row.date || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="试玩人数" width="100" align="right">
            <template #default="{ row }">{{ row.trialUsers ?? row.trialCount ?? 0 }}</template>
          </el-table-column>
          <el-table-column label="注册人数" width="100" align="right">
            <template #default="{ row }">{{ row.registerUsers ?? row.registerCount ?? 0 }}</template>
          </el-table-column>
          <el-table-column label="注册转化率" width="115" align="right">
            <template #default="{ row }">
              {{
                formatPct(
                  row.regConversionRate,
                  Number(row.registerUsers ?? row.registerCount ?? 0),
                  Number(row.trialUsers ?? row.trialCount ?? 0)
                )
              }}
            </template>
          </el-table-column>
          <el-table-column label="首充人数" width="100" align="right">
            <template #default="{ row }">
              {{ row.firstDepositUsers ?? row.firstRechargeUsers ?? 0 }}
            </template>
          </el-table-column>
          <el-table-column label="首充转化率" width="115" align="right">
            <template #default="{ row }">
              {{
                formatPct(
                  row.firstDepositConversionRate,
                  Number(row.firstDepositUsers ?? row.firstRechargeUsers ?? 0),
                  Number(row.registerUsers ?? row.registerCount ?? 0)
                )
              }}
            </template>
          </el-table-column>
          <el-table-column label="首充总额" min-width="130" align="right">
            <template #default="{ row }">
              <span class="amount-positive">{{ formatAmount(row.firstDepositAmount) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="投放成本" min-width="120" align="right">
            <template #default="{ row }">{{ formatAmount(row.adCost ?? row.costAmount) }}</template>
          </el-table-column>
          <el-table-column label="ROI%" width="105" align="right">
            <template #default="{ row }">
              <el-tag type="primary" effect="plain">
                {{
                  row.roiPercent !== undefined || row.roi !== undefined
                    ? `${formatAmount(row.roiPercent ?? row.roi)}%`
                    : toDec(row.adCost ?? row.costAmount).gt(0)
                      ? `${toDec(row.firstDepositAmount).minus(toDec(row.adCost ?? row.costAmount)).div(toDec(row.adCost ?? row.costAmount)).mul(100).toFixed(2)}%`
                      : '0.00%'
                }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- Tab 5: 登录活跃与同号排查 -->
      <el-tab-pane label="登录活跃与同号排查" name="login-active">
        <div class="search-bar" style="justify-content: space-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-radio-group v-model="loginDays" @change="loadLoginActiveReport">
              <el-radio-button :value="7">近 7 天</el-radio-button>
              <el-radio-button :value="14">近 14 天</el-radio-button>
              <el-radio-button :value="30">近 30 天</el-radio-button>
            </el-radio-group>
            <el-switch
              v-model="loginExcludeTest"
              active-text="剔除测试号"
              @change="loadLoginActiveReport"
            />
            <el-button
              type="primary"
              :icon="Refresh"
              :loading="loginLoading"
              @click="loadLoginActiveReport"
            >
              刷新数据
            </el-button>
          </div>
          <el-button
            type="success"
            :icon="Download"
            :disabled="loginDailyRows.length === 0"
            @click="handleExportLoginCsv"
          >
            导出 CSV
          </el-button>
        </div>

        <TrendChartCard
          title="每日 DAU 与登录频次趋势"
          subtitle="监测平台活跃波动与异常登录峰值"
          type="line"
          :loading="loginLoading"
          :categories="loginChart.categories"
          :series="loginChart.series"
          :value-formatter="(v) => `${Math.round(v)}`"
          empty-text="暂无登录活跃趋势数据"
        />

        <div class="space-y-4">
          <div class="rounded-lg border border-slate-200 p-4 dark:border-slate-700">
            <h3 class="m-0 mb-3 text-sm font-semibold">每日登录活跃明细</h3>
            <el-table v-loading="loginLoading" :data="loginDailyRows" border stripe>
              <template #empty><el-empty description="暂无每日登录活跃数据" :image-size="60" /></template>
              <el-table-column label="统计日期" width="130" align="center">
                <template #default="{ row }">{{ row.statDate || row.date || '-' }}</template>
              </el-table-column>
              <el-table-column label="DAU 日活" width="120" align="right">
                <template #default="{ row }">
                  <span class="font-semibold text-blue-600 tabular-nums">
                    {{ row.dau ?? row.activeUsers ?? 0 }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="登录总次数" width="120" align="right">
                <template #default="{ row }">{{ row.loginCount ?? 0 }}</template>
              </el-table-column>
              <el-table-column label="人均登录频次" width="130" align="right">
                <template #default="{ row }">
                  {{
                    row.avgLoginFreq !== undefined
                      ? row.avgLoginFreq
                      : Number(row.dau ?? row.activeUsers ?? 0) > 0
                        ? (Number(row.loginCount ?? 0) / Number(row.dau ?? row.activeUsers)).toFixed(2)
                        : '0.00'
                  }}
                </template>
              </el-table-column>
              <el-table-column label="独立设备数" width="120" align="right">
                <template #default="{ row }">{{ row.uniqueDevices ?? '-' }}</template>
              </el-table-column>
              <el-table-column label="独立 IP 数" width="120" align="right">
                <template #default="{ row }">{{ row.uniqueIps ?? '-' }}</template>
              </el-table-column>
            </el-table>
          </div>

          <div class="rounded-lg border border-amber-200 bg-amber-50/40 p-4">
            <div class="mb-3 flex items-center justify-between">
              <h3 class="m-0 text-sm font-semibold text-amber-800">
                同手机号异常关联排查（共 {{ duplicatePhones.length }} 组）
              </h3>
              <span class="text-xs text-slate-500">点击关联账号可打开会员全景档案</span>
            </div>
            <el-table v-loading="loginLoading" :data="duplicatePhones" border stripe>
              <template #empty>
                <el-empty description="未检测到同手机号多账号异常关联" :image-size="60" />
              </template>
              <el-table-column label="手机号" width="180">
                <template #default="{ row }">
                  <span class="font-medium">
                    {{ row.areaCode ? `+${row.areaCode} ` : '' }}{{ row.phone || row.mobile || '-' }}
                  </span>
                </template>
              </el-table-column>
              <el-table-column label="关联账号数" width="110" align="center">
                <template #default="{ row }">
                  <el-tag type="danger">
                    {{ row.accountCount ?? normalizeAccountList(row.accounts).length }} 个
                  </el-tag>
                </template>
              </el-table-column>
              <el-table-column label="关联账号列表" min-width="260">
                <template #default="{ row }">
                  <div class="flex flex-wrap gap-1.5">
                    <el-button
                      v-for="(acc, idx) in normalizeAccountList(row.accounts)"
                      :key="`${acc}-${idx}`"
                      link
                      type="primary"
                      size="small"
                      @click="openMemberDrawer(row.userIds?.[idx] ?? null, acc)"
                    >
                      {{ acc }}
                    </el-button>
                  </div>
                </template>
              </el-table-column>
              <el-table-column label="风险等级" width="100" align="center">
                <template #default="{ row }">
                  <el-tag :type="row.riskLevel === 'HIGH' ? 'danger' : 'warning'" size="small">
                    {{ row.riskLevel === 'HIGH' ? '高风险' : row.riskLevel || '关注' }}
                  </el-tag>
                </template>
              </el-table-column>
            </el-table>
          </div>
        </div>
      </el-tab-pane>
    </el-tabs>

    <MemberQuickDrawer
      v-model="drawerVisible"
      :user-id="drawerUserId"
      :account="drawerAccount"
    />
  </div>
</template>

<style scoped>
.cohort-cell {
  margin: -8px -12px;
  padding: 8px 12px;
  min-height: 44px;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  transition: background-color 0.2s ease;
}

.cohort-subcount {
  font-size: 11px;
  opacity: 0.85;
  margin-top: 2px;
}

.summary-strip {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 16px;
  padding: 10px 14px;
  margin-bottom: 14px;
  border-radius: 6px;
  background-color: #f8fafc;
  border: 1px solid #e2e8f0;
  font-size: 13px;
  color: #334155;
}
</style>
