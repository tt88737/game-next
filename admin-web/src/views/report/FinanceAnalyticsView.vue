<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { Download, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import Decimal from 'decimal.js'
import {
  fetchFirstWithdrawReport,
  fetchRewardOverviewReport,
  fetchSafeDailyReport,
  fetchWithdrawTurnoverReport
} from '@/api/report'
import TrendChartCard from '@/components/TrendChartCard.vue'
import type {
  FirstWithdrawReportRecord,
  PageResult,
  RewardOverviewReportRecord,
  SafeDailyReportRecord,
  WithdrawTurnoverReportRecord
} from '@/types/api'
import { exportToCsv } from '@/utils/csv'
import { extractPageList, formatAmount } from '@/utils/format'

type TabKey = 'first-withdraw' | 'withdraw-turnover' | 'reward-overview' | 'safe-daily'

function formatDate(d: Date): string {
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

function defaultRange(): [string, string] {
  const end = new Date()
  const start = new Date()
  start.setDate(end.getDate() - 13)
  return [formatDate(start), formatDate(end)]
}

function getSpanDays(startDate: string, endDate: string): number {
  const start = new Date(`${startDate}T00:00:00`).getTime()
  const end = new Date(`${endDate}T00:00:00`).getTime()
  return Math.floor((end - start) / (24 * 60 * 60 * 1000)) + 1
}

function unwrapList<T>(res: T[] | PageResult<T>): T[] {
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

function formatPct(raw: string | number | null | undefined, fallbackRatio?: Decimal): string {
  if (raw !== null && raw !== undefined && raw !== '') {
    const str = String(raw).trim()
    const num = Number(str.endsWith('%') ? str.slice(0, -1) : str)
    if (!Number.isNaN(num)) {
      const pct = !str.endsWith('%') && num > 0 && num <= 1 ? num * 100 : num
      return `${pct.toFixed(2)}%`
    }
  }
  if (fallbackRatio) {
    return `${fallbackRatio.toFixed(2)}%`
  }
  return '0.00%'
}

const activeTab = ref<TabKey>('first-withdraw')
const dateRange = ref<[string, string]>(defaultRange())
const excludeTest = ref(true)

const loadingMap = reactive<Record<TabKey, boolean>>({
  'first-withdraw': false,
  'withdraw-turnover': false,
  'reward-overview': false,
  'safe-daily': false
})

const loadedMap = reactive<Record<TabKey, boolean>>({
  'first-withdraw': false,
  'withdraw-turnover': false,
  'reward-overview': false,
  'safe-daily': false
})

const firstWithdrawRows = ref<FirstWithdrawReportRecord[]>([])
const withdrawTurnoverRows = ref<WithdrawTurnoverReportRecord[]>([])
const rewardOverviewRows = ref<RewardOverviewReportRecord[]>([])
const safeDailyRows = ref<SafeDailyReportRecord[]>([])

const currentLoading = computed(() => loadingMap[activeTab.value])

function validateRange(): boolean {
  if (!dateRange.value || dateRange.value.length !== 2) {
    ElMessage.warning('请选择查询日期区间')
    return false
  }
  const [startDate, endDate] = dateRange.value
  const spanDays = getSpanDays(startDate, endDate)
  if (spanDays > 90) {
    ElMessage.warning(`查询日期跨度不能超过 90 天（当前选择 ${spanDays} 天）`)
    return false
  }
  return true
}

function buildParams() {
  const [startDate, endDate] = dateRange.value
  return {
    startDate,
    endDate,
    excludeTest: excludeTest.value
  }
}

async function loadTab(tab: TabKey): Promise<void> {
  if (!validateRange()) return
  const params = buildParams()
  loadingMap[tab] = true
  try {
    if (tab === 'first-withdraw') {
      firstWithdrawRows.value = unwrapList(await fetchFirstWithdrawReport(params))
    } else if (tab === 'withdraw-turnover') {
      withdrawTurnoverRows.value = unwrapList(await fetchWithdrawTurnoverReport(params))
    } else if (tab === 'reward-overview') {
      rewardOverviewRows.value = unwrapList(await fetchRewardOverviewReport(params))
    } else if (tab === 'safe-daily') {
      safeDailyRows.value = unwrapList(await fetchSafeDailyReport(params))
    }
    loadedMap[tab] = true
  } finally {
    loadingMap[tab] = false
  }
}

function handleSearch(): void {
  // 重置其他 Tab 的已加载标记，确保切换时同步最新日期与 excludeTest 条件
  const tabs: TabKey[] = ['first-withdraw', 'withdraw-turnover', 'reward-overview', 'safe-daily']
  for (const t of tabs) {
    if (t !== activeTab.value) loadedMap[t] = false
  }
  void loadTab(activeTab.value)
}

function handleReset(): void {
  dateRange.value = defaultRange()
  excludeTest.value = true
  handleSearch()
}

watch(activeTab, (tab) => {
  if (!loadedMap[tab]) {
    void loadTab(tab)
  }
})

// ==================== Tab 1: 首提报表 ====================
const firstWithdrawSummary = computed(() => {
  let firstUsers = 0
  let totalUsers = 0
  let firstAmt = new Decimal(0)
  let totalAmt = new Decimal(0)
  for (const row of firstWithdrawRows.value) {
    firstUsers += Number(row.firstWithdrawUsers ?? row.firstWithdrawCount ?? 0)
    totalUsers += Number(row.totalWithdrawUsers ?? 0)
    firstAmt = firstAmt.plus(toDec(row.firstWithdrawAmount))
    totalAmt = totalAmt.plus(toDec(row.totalWithdrawAmount))
  }
  const ratio = totalAmt.gt(0) ? firstAmt.div(totalAmt).mul(100) : new Decimal(0)
  return {
    firstUsers,
    totalUsers,
    firstAmt: firstAmt.toFixed(2),
    totalAmt: totalAmt.toFixed(2),
    ratio: ratio.toFixed(2)
  }
})

const firstWithdrawChart = computed(() => {
  const sorted = [...firstWithdrawRows.value].sort((a, b) =>
    (a.statDate || a.date || '').localeCompare(b.statDate || b.date || '')
  )
  return {
    categories: sorted.map((r) => r.statDate || r.date || '-'),
    series: [
      {
        name: '首提总额',
        color: '#2563eb',
        data: sorted.map((r) => Number(r.firstWithdrawAmount ?? 0))
      },
      {
        name: '首提人数',
        color: '#10b981',
        data: sorted.map((r) => Number(r.firstWithdrawUsers ?? r.firstWithdrawCount ?? 0))
      }
    ]
  }
})

function resolveFirstWithdrawRatio(row: FirstWithdrawReportRecord): string {
  const first = toDec(row.firstWithdrawAmount)
  const total = toDec(row.totalWithdrawAmount)
  const fallback = total.gt(0) ? first.div(total).mul(100) : new Decimal(0)
  return formatPct(row.firstWithdrawRatio ?? row.ratio, fallback)
}

// ==================== Tab 2: 每日提现与打码 ====================
const withdrawTurnoverSummary = computed(() => {
  let totalCount = 0
  let approvedCount = 0
  let withdrawAmt = new Decimal(0)
  let validBet = new Decimal(0)
  for (const row of withdrawTurnoverRows.value) {
    totalCount += Number(row.withdrawCount ?? row.totalCount ?? 0)
    approvedCount += Number(row.approvedCount ?? row.successCount ?? 0)
    withdrawAmt = withdrawAmt.plus(toDec(row.withdrawAmount))
    validBet = validBet.plus(toDec(row.validBetAmount ?? row.validBet ?? row.turnoverAmount))
  }
  const passRate = totalCount > 0 ? ((approvedCount / totalCount) * 100).toFixed(2) : '0.00'
  return {
    totalCount,
    approvedCount,
    passRate,
    withdrawAmt: withdrawAmt.toFixed(2),
    validBet: validBet.toFixed(2)
  }
})

const withdrawTurnoverChart = computed(() => {
  const sorted = [...withdrawTurnoverRows.value].sort((a, b) =>
    (a.statDate || a.date || '').localeCompare(b.statDate || b.date || '')
  )
  return {
    categories: sorted.map((r) => r.statDate || r.date || '-'),
    series: [
      {
        name: '提现金额',
        color: '#f59e0b',
        data: sorted.map((r) => Number(r.withdrawAmount ?? 0))
      },
      {
        name: '有效打码量',
        color: '#2563eb',
        data: sorted.map((r) => Number(r.validBetAmount ?? r.validBet ?? r.turnoverAmount ?? 0))
      }
    ]
  }
})

function resolvePassRate(row: WithdrawTurnoverReportRecord): string {
  const total = Number(row.withdrawCount ?? row.totalCount ?? 0)
  const ok = Number(row.approvedCount ?? row.successCount ?? 0)
  const fallback = total > 0 ? new Decimal(ok).div(total).mul(100) : new Decimal(0)
  return formatPct(row.passRate ?? row.approveRate, fallback)
}

// ==================== Tab 3: 系统赠送成本总览 ====================
const rewardSummary = computed(() => {
  let activity = new Decimal(0)
  let vip = new Decimal(0)
  let wash = new Decimal(0)
  let rebate = new Decimal(0)
  let discount = new Decimal(0)
  let total = new Decimal(0)
  for (const row of rewardOverviewRows.value) {
    const a = toDec(row.activityAmount ?? row.activityBonus)
    const v = toDec(row.vipAmount ?? row.vipBonus)
    const w = toDec(row.washAmount ?? row.washBonus)
    const rb = toDec(row.rebateAmount ?? row.rebateBonus)
    const d = toDec(row.manualDiscountAmount ?? row.discountAmount)
    const t =
      row.totalRewardAmount !== undefined || row.totalAmount !== undefined
        ? toDec(row.totalRewardAmount ?? row.totalAmount)
        : a.plus(v).plus(w).plus(rb).plus(d)
    activity = activity.plus(a)
    vip = vip.plus(v)
    wash = wash.plus(w)
    rebate = rebate.plus(rb)
    discount = discount.plus(d)
    total = total.plus(t)
  }
  return {
    activity: activity.toFixed(2),
    vip: vip.toFixed(2),
    wash: wash.toFixed(2),
    rebate: rebate.toFixed(2),
    discount: discount.toFixed(2),
    total: total.toFixed(2)
  }
})

function resolveRewardTotal(row: RewardOverviewReportRecord): Decimal {
  if (row.totalRewardAmount !== undefined || row.totalAmount !== undefined) {
    return toDec(row.totalRewardAmount ?? row.totalAmount)
  }
  return toDec(row.activityAmount ?? row.activityBonus)
    .plus(toDec(row.vipAmount ?? row.vipBonus))
    .plus(toDec(row.washAmount ?? row.washBonus))
    .plus(toDec(row.rebateAmount ?? row.rebateBonus))
    .plus(toDec(row.manualDiscountAmount ?? row.discountAmount))
}

function resolveRewardCostRatio(row: RewardOverviewReportRecord): string {
  const total = resolveRewardTotal(row)
  const recharge = toDec(row.rechargeAmount)
  const fallback = recharge.gt(0) ? total.div(recharge).mul(100) : new Decimal(0)
  return formatPct(row.costRatio ?? row.rewardRatio, fallback)
}

const rewardChart = computed(() => {
  const sorted = [...rewardOverviewRows.value].sort((a, b) =>
    (a.statDate || a.date || '').localeCompare(b.statDate || b.date || '')
  )
  return {
    categories: sorted.map((r) => r.statDate || r.date || '-'),
    series: [
      {
        name: '活动彩金',
        color: '#2563eb',
        data: sorted.map((r) => Number(r.activityAmount ?? r.activityBonus ?? 0))
      },
      {
        name: 'VIP礼金',
        color: '#8b5cf6',
        data: sorted.map((r) => Number(r.vipAmount ?? r.vipBonus ?? 0))
      },
      {
        name: '洗码返水',
        color: '#10b981',
        data: sorted.map((r) => Number(r.washAmount ?? r.washBonus ?? 0))
      },
      {
        name: '代理返佣',
        color: '#f59e0b',
        data: sorted.map((r) => Number(r.rebateAmount ?? r.rebateBonus ?? 0))
      },
      {
        name: '优惠赠送',
        color: '#ef4444',
        data: sorted.map((r) => Number(r.manualDiscountAmount ?? r.discountAmount ?? 0))
      }
    ]
  }
})

// ==================== Tab 4: 保险箱日报 ====================
const safeSummary = computed(() => {
  let deposit = new Decimal(0)
  let withdraw = new Decimal(0)
  let interest = new Decimal(0)
  for (const row of safeDailyRows.value) {
    deposit = deposit.plus(toDec(row.depositAmount ?? row.transferInAmount))
    withdraw = withdraw.plus(toDec(row.withdrawAmount ?? row.transferOutAmount))
    interest = interest.plus(toDec(row.interestPaid ?? row.interestAmount))
  }
  const net = deposit.minus(withdraw)
  return {
    deposit: deposit.toFixed(2),
    withdraw: withdraw.toFixed(2),
    net: net.toFixed(2),
    netRaw: net,
    interest: interest.toFixed(2)
  }
})

function resolveSafeNet(row: SafeDailyReportRecord): Decimal {
  if (row.netInflow !== undefined && row.netInflow !== null && row.netInflow !== '') {
    return toDec(row.netInflow)
  }
  return toDec(row.depositAmount ?? row.transferInAmount).minus(
    toDec(row.withdrawAmount ?? row.transferOutAmount)
  )
}

const safeChart = computed(() => {
  const sorted = [...safeDailyRows.value].sort((a, b) =>
    (a.statDate || a.date || '').localeCompare(b.statDate || b.date || '')
  )
  return {
    categories: sorted.map((r) => r.statDate || r.date || '-'),
    series: [
      {
        name: '每日转入',
        color: '#10b981',
        data: sorted.map((r) => Number(r.depositAmount ?? r.transferInAmount ?? 0))
      },
      {
        name: '每日转出',
        color: '#f59e0b',
        data: sorted.map((r) => Number(r.withdrawAmount ?? r.transferOutAmount ?? 0))
      },
      {
        name: '日结派息',
        color: '#2563eb',
        data: sorted.map((r) => Number(r.interestPaid ?? r.interestAmount ?? 0))
      }
    ]
  }
})

// ==================== 导出 CSV ====================
const hasCurrentData = computed(() => {
  if (activeTab.value === 'first-withdraw') return firstWithdrawRows.value.length > 0
  if (activeTab.value === 'withdraw-turnover') return withdrawTurnoverRows.value.length > 0
  if (activeTab.value === 'reward-overview') return rewardOverviewRows.value.length > 0
  return safeDailyRows.value.length > 0
})

function handleExportCsv(): void {
  const [startDate, endDate] = dateRange.value || ['', '']
  const suffix = `${startDate || 'all'}_${endDate || 'all'}`
  if (activeTab.value === 'first-withdraw') {
    if (firstWithdrawRows.value.length === 0) {
      ElMessage.warning('暂无可导出的首提报表数据')
      return
    }
    exportToCsv(
      `first-withdraw-report-${suffix}.csv`,
      ['统计日期', '首提人数', '首提总额', '当日总提现人数', '当日总提现金额', '首提金额占比'],
      firstWithdrawRows.value.map((r) => [
        r.statDate || r.date || '-',
        r.firstWithdrawUsers ?? r.firstWithdrawCount ?? 0,
        formatAmount(r.firstWithdrawAmount),
        r.totalWithdrawUsers ?? 0,
        formatAmount(r.totalWithdrawAmount),
        resolveFirstWithdrawRatio(r)
      ])
    )
    ElMessage.success('首提报表 CSV 导出成功')
    return
  }

  if (activeTab.value === 'withdraw-turnover') {
    if (withdrawTurnoverRows.value.length === 0) {
      ElMessage.warning('暂无可导出的每日提现与打码数据')
      return
    }
    exportToCsv(
      `withdraw-turnover-report-${suffix}.csv`,
      ['统计日期', '提现笔数', '通过笔数', '审核通过率', '提现金额', '有效投注打码量'],
      withdrawTurnoverRows.value.map((r) => [
        r.statDate || r.date || '-',
        r.withdrawCount ?? r.totalCount ?? 0,
        r.approvedCount ?? r.successCount ?? 0,
        resolvePassRate(r),
        formatAmount(r.withdrawAmount),
        formatAmount(r.validBetAmount ?? r.validBet ?? r.turnoverAmount)
      ])
    )
    ElMessage.success('每日提现与打码 CSV 导出成功')
    return
  }

  if (activeTab.value === 'reward-overview') {
    if (rewardOverviewRows.value.length === 0) {
      ElMessage.warning('暂无可导出的系统赠送成本数据')
      return
    }
    exportToCsv(
      `reward-overview-report-${suffix}.csv`,
      ['统计日期', '活动彩金', 'VIP礼金', '洗码返水', '代理返佣', '优惠赠送', '当日赠送总计', '占充值成本比'],
      rewardOverviewRows.value.map((r) => [
        r.statDate || r.date || '-',
        formatAmount(r.activityAmount ?? r.activityBonus),
        formatAmount(r.vipAmount ?? r.vipBonus),
        formatAmount(r.washAmount ?? r.washBonus),
        formatAmount(r.rebateAmount ?? r.rebateBonus),
        formatAmount(r.manualDiscountAmount ?? r.discountAmount),
        resolveRewardTotal(r).toFixed(2),
        resolveRewardCostRatio(r)
      ])
    )
    ElMessage.success('系统赠送成本总览 CSV 导出成功')
    return
  }

  if (safeDailyRows.value.length === 0) {
    ElMessage.warning('暂无可导出的保险箱日报数据')
    return
  }
  exportToCsv(
    `safe-daily-report-${suffix}.csv`,
    ['统计日期', '转入金额', '转出金额', '净流入', '日结派息', '参与人数'],
    safeDailyRows.value.map((r) => [
      r.statDate || r.date || '-',
      formatAmount(r.depositAmount ?? r.transferInAmount),
      formatAmount(r.withdrawAmount ?? r.transferOutAmount),
      resolveSafeNet(r).toFixed(2),
      formatAmount(r.interestPaid ?? r.interestAmount),
      r.activeUsers ?? 0
    ])
  )
  ElMessage.success('保险箱日报 CSV 导出成功')
}

onMounted(() => {
  void loadTab('first-withdraw')
})
</script>

<template>
  <div class="page-card">
    <!-- 顶部全局筛选栏 -->
    <div class="search-bar" style="justify-content: space-between">
      <div class="search-bar" style="margin-bottom: 0">
        <el-date-picker
          v-model="dateRange"
          type="daterange"
          range-separator="至"
          start-placeholder="开始日期"
          end-placeholder="结束日期"
          value-format="YYYY-MM-DD"
          :clearable="false"
          style="width: 280px"
        />
        <el-switch
          v-model="excludeTest"
          active-text="剔除测试账号"
          @change="handleSearch"
        />
        <el-button type="primary" :icon="Search" :loading="currentLoading" @click="handleSearch">
          查询
        </el-button>
        <el-button :icon="Refresh" @click="handleReset">重置近14天</el-button>
      </div>
      <div class="flex items-center gap-2">
        <el-tag type="warning" effect="plain">最多 90 天</el-tag>
        <el-button
          type="success"
          :icon="Download"
          :disabled="!hasCurrentData"
          @click="handleExportCsv"
        >
          导出 CSV
        </el-button>
      </div>
    </div>

    <el-tabs v-model="activeTab">
      <!-- Tab 1: 首提报表 -->
      <el-tab-pane label="首提报表" name="first-withdraw">
        <div class="summary-strip">
          <span>区间汇总：</span>
          <span>首提总人数 <b>{{ firstWithdrawSummary.firstUsers }}</b> 人</span>
          <span>首提总额 <b class="amount-negative">{{ firstWithdrawSummary.firstAmt }}</b></span>
          <span>总提现额 <b>{{ firstWithdrawSummary.totalAmt }}</b></span>
          <span>首提占比 <b class="amount-positive">{{ firstWithdrawSummary.ratio }}%</b></span>
        </div>

        <TrendChartCard
          title="每日首提人数与首提总额趋势"
          subtitle="洞察新用户首次提现资金流出节奏"
          type="bar"
          :loading="loadingMap['first-withdraw']"
          :categories="firstWithdrawChart.categories"
          :series="firstWithdrawChart.series"
          empty-text="当前区间暂无首提统计数据"
        />

        <el-table v-loading="loadingMap['first-withdraw']" :data="firstWithdrawRows" border stripe>
          <template #empty><el-empty description="暂无首提报表数据" /></template>
          <el-table-column label="统计日期" width="130" align="center">
            <template #default="{ row }">{{ row.statDate || row.date || '-' }}</template>
          </el-table-column>
          <el-table-column label="首提人数" width="120" align="right">
            <template #default="{ row }">
              <span class="font-semibold tabular-nums">
                {{ row.firstWithdrawUsers ?? row.firstWithdrawCount ?? 0 }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="首提总额" min-width="150" align="right">
            <template #default="{ row }">
              <span class="amount-negative">{{ formatAmount(row.firstWithdrawAmount) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="当日总提现人数" width="140" align="right">
            <template #default="{ row }">{{ row.totalWithdrawUsers ?? '-' }}</template>
          </el-table-column>
          <el-table-column label="当日总提现金额" min-width="150" align="right">
            <template #default="{ row }">
              <span class="amount-neutral">{{ formatAmount(row.totalWithdrawAmount) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="首提占比" width="130" align="right">
            <template #default="{ row }">
              <el-tag type="primary" effect="plain">{{ resolveFirstWithdrawRatio(row) }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- Tab 2: 每日提现与打码 -->
      <el-tab-pane label="每日提现与打码" name="withdraw-turnover">
        <div class="summary-strip">
          <span>区间汇总：</span>
          <span>提现总笔数 <b>{{ withdrawTurnoverSummary.totalCount }}</b></span>
          <span>通过笔数 <b>{{ withdrawTurnoverSummary.approvedCount }}</b></span>
          <span>综合通过率 <b class="amount-positive">{{ withdrawTurnoverSummary.passRate }}%</b></span>
          <span>提现总额 <b class="amount-negative">{{ withdrawTurnoverSummary.withdrawAmt }}</b></span>
          <span>有效打码量 <b>{{ withdrawTurnoverSummary.validBet }}</b></span>
        </div>

        <TrendChartCard
          title="每日提现金额与有效打码量对比"
          subtitle="用于评估出款风控水位与流水覆盖健康度"
          type="line"
          :loading="loadingMap['withdraw-turnover']"
          :categories="withdrawTurnoverChart.categories"
          :series="withdrawTurnoverChart.series"
          empty-text="当前区间暂无提现与打码数据"
        />

        <el-table
          v-loading="loadingMap['withdraw-turnover']"
          :data="withdrawTurnoverRows"
          border
          stripe
        >
          <template #empty><el-empty description="暂无每日提现与打码数据" /></template>
          <el-table-column label="统计日期" width="130" align="center">
            <template #default="{ row }">{{ row.statDate || row.date || '-' }}</template>
          </el-table-column>
          <el-table-column label="提现笔数" width="110" align="right">
            <template #default="{ row }">{{ row.withdrawCount ?? row.totalCount ?? 0 }}</template>
          </el-table-column>
          <el-table-column label="通过笔数" width="110" align="right">
            <template #default="{ row }">{{ row.approvedCount ?? row.successCount ?? 0 }}</template>
          </el-table-column>
          <el-table-column label="通过率" width="120" align="right">
            <template #default="{ row }">
              <el-tag type="success" effect="plain">{{ resolvePassRate(row) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="提现金额" min-width="150" align="right">
            <template #default="{ row }">
              <span class="amount-negative">{{ formatAmount(row.withdrawAmount) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="有效投注打码" min-width="160" align="right">
            <template #default="{ row }">
              <span class="amount-positive">
                {{ formatAmount(row.validBetAmount ?? row.validBet ?? row.turnoverAmount) }}
              </span>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- Tab 3: 系统赠送成本总览 -->
      <el-tab-pane label="系统赠送成本总览" name="reward-overview">
        <div class="summary-strip">
          <span>区间汇总：</span>
          <span>活动 <b>{{ rewardSummary.activity }}</b></span>
          <span>VIP <b>{{ rewardSummary.vip }}</b></span>
          <span>洗码 <b>{{ rewardSummary.wash }}</b></span>
          <span>返佣 <b>{{ rewardSummary.rebate }}</b></span>
          <span>优惠 <b>{{ rewardSummary.discount }}</b></span>
          <span>赠送总计 <b class="amount-negative">{{ rewardSummary.total }}</b></span>
        </div>

        <TrendChartCard
          title="每日系统彩金赠送成本结构"
          subtitle="按活动、VIP、洗码、返佣与优惠赠送拆解平台支出"
          type="bar"
          :loading="loadingMap['reward-overview']"
          :categories="rewardChart.categories"
          :series="rewardChart.series"
          empty-text="当前区间暂无系统赠送成本数据"
        />

        <el-table v-loading="loadingMap['reward-overview']" :data="rewardOverviewRows" border stripe>
          <template #empty><el-empty description="暂无系统赠送成本数据" /></template>
          <el-table-column label="统计日期" width="125" align="center" fixed="left">
            <template #default="{ row }">{{ row.statDate || row.date || '-' }}</template>
          </el-table-column>
          <el-table-column label="活动彩金" min-width="120" align="right">
            <template #default="{ row }">
              {{ formatAmount(row.activityAmount ?? row.activityBonus) }}
            </template>
          </el-table-column>
          <el-table-column label="VIP 礼金" min-width="120" align="right">
            <template #default="{ row }">
              {{ formatAmount(row.vipAmount ?? row.vipBonus) }}
            </template>
          </el-table-column>
          <el-table-column label="洗码返水" min-width="120" align="right">
            <template #default="{ row }">
              {{ formatAmount(row.washAmount ?? row.washBonus) }}
            </template>
          </el-table-column>
          <el-table-column label="代理返佣" min-width="120" align="right">
            <template #default="{ row }">
              {{ formatAmount(row.rebateAmount ?? row.rebateBonus) }}
            </template>
          </el-table-column>
          <el-table-column label="优惠赠送" min-width="120" align="right">
            <template #default="{ row }">
              {{ formatAmount(row.manualDiscountAmount ?? row.discountAmount) }}
            </template>
          </el-table-column>
          <el-table-column label="赠送总计" min-width="135" align="right">
            <template #default="{ row }">
              <span class="amount-negative font-semibold">{{ resolveRewardTotal(row).toFixed(2) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="占充值比" width="115" align="right">
            <template #default="{ row }">
              <el-tag type="warning" effect="plain">{{ resolveRewardCostRatio(row) }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <!-- Tab 4: 保险箱日报 -->
      <el-tab-pane label="保险箱日报" name="safe-daily">
        <div class="summary-strip">
          <span>区间汇总：</span>
          <span>累计转入 <b class="amount-positive">{{ safeSummary.deposit }}</b></span>
          <span>累计转出 <b class="amount-negative">{{ safeSummary.withdraw }}</b></span>
          <span>
            净流入
            <b :class="safeSummary.netRaw.gte(0) ? 'amount-positive' : 'amount-negative'">
              {{ safeSummary.net }}
            </b>
          </span>
          <span>累计派息 <b>{{ safeSummary.interest }}</b></span>
        </div>

        <TrendChartCard
          title="保险箱每日转入 / 转出 / 派息趋势"
          subtitle="监控平台留存资金池变化与利息成本"
          type="line"
          :loading="loadingMap['safe-daily']"
          :categories="safeChart.categories"
          :series="safeChart.series"
          empty-text="当前区间暂无保险箱日报数据"
        />

        <el-table v-loading="loadingMap['safe-daily']" :data="safeDailyRows" border stripe>
          <template #empty><el-empty description="暂无保险箱日报数据" /></template>
          <el-table-column label="统计日期" width="130" align="center">
            <template #default="{ row }">{{ row.statDate || row.date || '-' }}</template>
          </el-table-column>
          <el-table-column label="转入金额" min-width="150" align="right">
            <template #default="{ row }">
              <span class="amount-positive">
                {{ formatAmount(row.depositAmount ?? row.transferInAmount) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="转出金额" min-width="150" align="right">
            <template #default="{ row }">
              <span class="amount-negative">
                {{ formatAmount(row.withdrawAmount ?? row.transferOutAmount) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="净流入" min-width="150" align="right">
            <template #default="{ row }">
              <span :class="resolveSafeNet(row).gte(0) ? 'amount-positive' : 'amount-negative'">
                {{ resolveSafeNet(row).toFixed(2) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="日结派息" min-width="140" align="right">
            <template #default="{ row }">
              <span class="amount-neutral">{{ formatAmount(row.interestPaid ?? row.interestAmount) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="活跃人数" width="120" align="right">
            <template #default="{ row }">{{ row.activeUsers ?? '-' }}</template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<style scoped>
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
