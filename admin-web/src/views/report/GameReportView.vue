<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Download, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import Decimal from 'decimal.js'
import { exportGameReportCsv, fetchGameReport } from '@/api/report'
import TrendChartCard from '@/components/TrendChartCard.vue'
import type { GameReportRecord } from '@/types/api'
import { extractPageList, formatAmount } from '@/utils/format'

const loading = ref(false)
const exporting = ref(false)
const tableData = ref<GameReportRecord[]>([])

function formatDate(d: Date): string {
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

function defaultRange(): [string, string] {
  const end = new Date()
  const start = new Date()
  start.setDate(end.getDate() - 6)
  return [formatDate(start), formatDate(end)]
}

const dateRange = ref<[string, string]>(defaultRange())
const gameType = ref<string>('ALL')
const excludeTest = ref(false)

function getDimensionTypeLabel(row: GameReportRecord): string {
  const raw = (row.gameType || row.dimensionType || '').toUpperCase()
  if (raw === 'LOTTERY') return '彩种'
  if (raw === 'THIRD') return '三方厂商'
  if (raw === 'PROVIDER') return '厂商'
  if (row.lotteryName && !row.providerName) return '彩种'
  if (row.providerName && !row.lotteryName) return '厂商'
  return row.gameType || row.dimensionType || '汇总'
}

function getDimensionName(row: GameReportRecord): string {
  return (
    row.gameName ||
    row.dimensionName ||
    row.lotteryName ||
    row.providerName ||
    row.gameCode ||
    row.dimensionCode ||
    '-'
  )
}

function getBetUsers(row: GameReportRecord): number {
  return Number(row.betUsers ?? row.betUserCount ?? row.playerCount ?? row.userCount ?? 0)
}

function getBetCount(row: GameReportRecord): number {
  return Number(row.betCount ?? row.orderCount ?? 0)
}

function getValidBet(row: GameReportRecord): string | number {
  return row.validBet ?? row.validBetAmount ?? row.betAmount ?? 0
}

function getPayout(row: GameReportRecord): string | number {
  return row.payoutAmount ?? row.winAmount ?? row.prizeAmount ?? 0
}

function getProfit(row: GameReportRecord): string | number {
  if (row.platformProfit !== undefined && row.platformProfit !== null) {
    return row.platformProfit
  }
  if (row.profit !== undefined && row.profit !== null) {
    return row.profit
  }
  if (row.netProfit !== undefined && row.netProfit !== null) {
    return row.netProfit
  }
  try {
    return new Decimal(getValidBet(row) || 0).minus(new Decimal(getPayout(row) || 0)).toFixed(2)
  } catch {
    return '0.00'
  }
}

function formatKillRate(row: GameReportRecord): string {
  const raw = row.killRate ?? row.winRate
  if (raw !== undefined && raw !== null && raw !== '') {
    const str = String(raw).trim()
    if (str.endsWith('%')) return str
    const num = Number(str)
    if (!Number.isNaN(num)) {
      const pct = Math.abs(num) <= 1 ? num * 100 : num
      return `${pct.toFixed(2)}%`
    }
    return str
  }
  try {
    const valid = new Decimal(getValidBet(row) || 0)
    if (valid.lte(0)) return '0.00%'
    const profit = new Decimal(getProfit(row) || 0)
    return `${profit.div(valid).mul(100).toFixed(2)}%`
  } catch {
    return '0.00%'
  }
}

function profitClass(raw: string | number | Decimal): string {
  try {
    const val = raw instanceof Decimal ? raw : new Decimal(raw || 0)
    if (val.gt(0)) return 'amount-positive'
    if (val.lt(0)) return 'amount-negative'
  } catch {
    return ''
  }
  return ''
}

const summary = computed(() => {
  let betUsers = 0
  let betCount = 0
  let validBet = new Decimal(0)
  let payout = new Decimal(0)
  let profit = new Decimal(0)

  for (const row of tableData.value) {
    betUsers += getBetUsers(row)
    betCount += getBetCount(row)
    validBet = validBet.plus(new Decimal(getValidBet(row) || 0))
    payout = payout.plus(new Decimal(getPayout(row) || 0))
    profit = profit.plus(new Decimal(getProfit(row) || 0))
  }

  const killRate = validBet.gt(0) ? `${profit.div(validBet).mul(100).toFixed(2)}%` : '0.00%'

  return {
    betUsers,
    betCount,
    validBet: validBet.toFixed(2),
    payout: payout.toFixed(2),
    profit: profit.toFixed(2),
    profitRaw: profit,
    killRate
  }
})

function buildQueryParams() {
  const [startDate, endDate] = dateRange.value || []
  return {
    startDate: startDate || undefined,
    endDate: endDate || undefined,
    gameType: gameType.value || 'ALL',
    excludeTest: excludeTest.value
  }
}

async function loadGameReport(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchGameReport(buildQueryParams())
    tableData.value = Array.isArray(res) ? res : extractPageList(res)
  } finally {
    loading.value = false
  }
}

async function handleExportCsv(): Promise<void> {
  exporting.value = true
  try {
    const blob = await exportGameReportCsv(buildQueryParams())
    if (blob.type && blob.type.includes('application/json')) {
      const text = await blob.text()
      try {
        const parsed = JSON.parse(text) as { message?: string }
        ElMessage.error(parsed.message || '导出失败')
      } catch {
        ElMessage.error('导出 CSV 失败')
      }
      return
    }
    const url = URL.createObjectURL(blob)
    const link = document.createElement('a')
    const [startDate, endDate] = dateRange.value || ['', '']
    link.href = url
    link.download = `game-report-${startDate || 'all'}_${endDate || 'all'}.csv`
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    URL.revokeObjectURL(url)
    ElMessage.success('CSV 导出成功')
  } catch {
    ElMessage.error('导出 CSV 失败，请稍后重试')
  } finally {
    exporting.value = false
  }
}

function handleReset(): void {
  dateRange.value = defaultRange()
  gameType.value = 'ALL'
  excludeTest.value = false
  void loadGameReport()
}

const chartData = computed(() => {
  const top15 = [...tableData.value]
    .sort((a, b) => Number(getValidBet(b) || 0) - Number(getValidBet(a) || 0))
    .slice(0, 15)
  return {
    categories: top15.map((row) => getDimensionName(row)),
    series: [
      {
        name: '有效投注',
        color: '#2563eb',
        data: top15.map((row) => Number(getValidBet(row) || 0))
      },
      {
        name: '平台盈亏',
        color: '#10b981',
        data: top15.map((row) => Number(getProfit(row) || 0))
      }
    ]
  }
})

onMounted(() => {
  void loadGameReport()
})
</script>

<template>
  <div class="page-card">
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
          style="width: 260px"
        />
        <el-select
          v-model="gameType"
          placeholder="汇总维度"
          style="width: 170px"
          @change="loadGameReport"
        >
          <el-option label="全部（彩种+三方）" value="ALL" />
          <el-option label="自研彩种" value="LOTTERY" />
          <el-option label="三方厂商" value="THIRD" />
        </el-select>
        <el-switch
          v-model="excludeTest"
          active-text="剔除测试账号"
          @change="loadGameReport"
        />
        <el-button type="primary" :icon="Search" @click="loadGameReport">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>
      <el-button
        type="success"
        :icon="Download"
        :loading="exporting"
        @click="handleExportCsv"
      >
        导出 CSV
      </el-button>
    </div>

    <TrendChartCard
      title="各游戏/厂商有效投注与平台盈亏对比"
      subtitle="按有效投注降序展示前 15 项维度"
      type="bar"
      :loading="loading"
      :categories="chartData.categories"
      :series="chartData.series"
      empty-text="当前条件暂无游戏盈亏对比数据"
    />

    <div v-if="tableData.length > 0" class="summary-strip">
      <span>区间汇总：</span>
      <span>投注人数 <b>{{ summary.betUsers }}</b></span>
      <span>注单数 <b>{{ summary.betCount }}</b></span>
      <span>有效投注 <b>{{ summary.validBet }}</b></span>
      <span>派奖金额 <b>{{ summary.payout }}</b></span>
      <span>
        平台盈亏
        <b :class="profitClass(summary.profitRaw)">{{ summary.profit }}</b>
      </span>
      <span>综合杀率 <b>{{ summary.killRate }}</b></span>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <template #empty>
        <el-empty description="当前条件暂无游戏盈亏汇总数据" />
      </template>

      <el-table-column label="维度" width="100" align="center">
        <template #default="{ row }">
          <el-tag
            :type="getDimensionTypeLabel(row) === '彩种' ? 'warning' : 'primary'"
            size="small"
            effect="plain"
          >
            {{ getDimensionTypeLabel(row) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="彩种 / 厂商名称" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">{{ getDimensionName(row) }}</template>
      </el-table-column>
      <el-table-column label="投注人数" width="120" align="right">
        <template #default="{ row }">{{ getBetUsers(row) }}</template>
      </el-table-column>
      <el-table-column label="注单数" width="120" align="right">
        <template #default="{ row }">{{ getBetCount(row) }}</template>
      </el-table-column>
      <el-table-column label="有效投注" min-width="140" align="right">
        <template #default="{ row }">{{ formatAmount(getValidBet(row), 2) }}</template>
      </el-table-column>
      <el-table-column label="派奖金额" min-width="140" align="right">
        <template #default="{ row }">{{ formatAmount(getPayout(row), 2) }}</template>
      </el-table-column>
      <el-table-column label="平台盈亏" min-width="140" align="right">
        <template #default="{ row }">
          <span :class="profitClass(getProfit(row))">
            {{ formatAmount(getProfit(row), 2) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="杀率" width="120" align="right">
        <template #default="{ row }">
          <span :class="profitClass(getProfit(row))">{{ formatKillRate(row) }}</span>
        </template>
      </el-table-column>
    </el-table>
  </div>
</template>
