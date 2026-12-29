<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Download, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import Decimal from 'decimal.js'
import { fetchDailyReport } from '@/api/report'
import TrendChartCard from '@/components/TrendChartCard.vue'
import type { DailyReportRecord } from '@/types/api'
import { exportToCsv } from '@/utils/csv'
import { extractPageList, formatAmount } from '@/utils/format'

const loading = ref(false)
const tableData = ref<DailyReportRecord[]>([])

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
const excludeTest = ref(false)

function getSpanDays(startDate: string, endDate: string): number {
  const start = new Date(`${startDate}T00:00:00`).getTime()
  const end = new Date(`${endDate}T00:00:00`).getTime()
  return Math.floor((end - start) / (24 * 60 * 60 * 1000)) + 1
}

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

const summary = computed(() => {
  let registerCount = 0
  let recharge = new Decimal(0)
  let withdraw = new Decimal(0)
  let validBet = new Decimal(0)
  let payout = new Decimal(0)
  let netProfit = new Decimal(0)

  for (const row of tableData.value) {
    registerCount += Number(row.registerCount ?? row.newMemberCount ?? row.memberCount ?? 0)
    recharge = recharge.plus(new Decimal(row.rechargeAmount || 0))
    withdraw = withdraw.plus(new Decimal(row.withdrawAmount || 0))
    validBet = validBet.plus(new Decimal(row.validBet ?? row.validBetAmount ?? row.betAmount ?? 0))
    payout = payout.plus(new Decimal(row.winAmount ?? row.payoutAmount ?? 0))
    netProfit = netProfit.plus(new Decimal(row.netProfit || 0))
  }

  return {
    registerCount,
    recharge: recharge.toFixed(2),
    withdraw: withdraw.toFixed(2),
    validBet: validBet.toFixed(2),
    payout: payout.toFixed(2),
    netProfit: netProfit.toFixed(2),
    netProfitRaw: netProfit
  }
})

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

async function loadDailyReport(): Promise<void> {
  if (!validateRange()) return
  const [startDate, endDate] = dateRange.value
  loading.value = true
  try {
    const res = await fetchDailyReport({
      startDate,
      endDate,
      excludeTest: excludeTest.value
    })
    if (Array.isArray(res)) {
      tableData.value = res
    } else {
      tableData.value = extractPageList(res)
    }
  } finally {
    loading.value = false
  }
}

function handleReset(): void {
  dateRange.value = defaultRange()
  excludeTest.value = false
  void loadDailyReport()
}

const chartData = computed(() => {
  const sorted = [...tableData.value].sort((a, b) => {
    const da = a.statDate || a.reportDate || a.date || ''
    const db = b.statDate || b.reportDate || b.date || ''
    return da.localeCompare(db)
  })
  return {
    categories: sorted.map((row) => row.statDate || row.reportDate || row.date || '-'),
    series: [
      {
        name: '充值总额',
        color: '#10b981',
        data: sorted.map((row) => Number(row.rechargeAmount || 0))
      },
      {
        name: '提现总额',
        color: '#f59e0b',
        data: sorted.map((row) => Number(row.withdrawAmount || 0))
      },
      {
        name: '平台净盈亏',
        color: '#2563eb',
        data: sorted.map((row) => Number(row.netProfit || 0))
      }
    ]
  }
})

function handleExportCsv(): void {
  if (tableData.value.length === 0) {
    ElMessage.warning('暂无可导出的运营日报数据')
    return
  }
  const [startDate, endDate] = dateRange.value || ['', '']
  const headers = ['统计日期', '新增注册', '充值总额', '提现总额', '有效投注', '派彩总额', '平台净盈亏']
  const rows = tableData.value.map((row) => [
    row.statDate || row.reportDate || row.date || '-',
    row.registerCount ?? row.newMemberCount ?? row.memberCount ?? 0,
    formatAmount(row.rechargeAmount, 2),
    formatAmount(row.withdrawAmount, 2),
    formatAmount(row.validBet ?? row.validBetAmount ?? row.betAmount, 2),
    formatAmount(row.winAmount ?? row.payoutAmount, 2),
    formatAmount(row.netProfit, 2)
  ])
  exportToCsv(`daily-report-${startDate || 'all'}_${endDate || 'all'}.csv`, headers, rows)
  ElMessage.success('运营日报 CSV 导出成功')
}

onMounted(() => {
  void loadDailyReport()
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
          style="width: 280px"
        />
        <el-switch
          v-model="excludeTest"
          active-text="剔除测试账号"
          @change="loadDailyReport"
        />
        <el-button type="primary" :icon="Search" @click="loadDailyReport">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置近7天</el-button>
      </div>
      <div class="flex items-center gap-2">
        <el-tag type="warning" effect="plain">查询日期跨度限制：最多 90 天</el-tag>
        <el-button
          type="success"
          :icon="Download"
          :disabled="tableData.length === 0"
          @click="handleExportCsv"
        >
          导出 CSV
        </el-button>
      </div>
    </div>

    <TrendChartCard
      title="充提金额与平台净盈亏趋势"
      subtitle="按日对比充值、提现与净盈亏走势"
      type="line"
      :loading="loading"
      :categories="chartData.categories"
      :series="chartData.series"
      empty-text="当前日期区间暂无趋势数据"
    />

    <div v-if="tableData.length > 0" class="summary-strip">
      <span>区间汇总：</span>
      <span>注册 <b>{{ summary.registerCount }}</b> 人</span>
      <span>充值 <b class="amount-positive">{{ summary.recharge }}</b></span>
      <span>提现 <b class="amount-negative">{{ summary.withdraw }}</b></span>
      <span>有效投注 <b>{{ summary.validBet }}</b></span>
      <span>派彩 <b>{{ summary.payout }}</b></span>
      <span>
        净盈亏
        <b :class="profitClass(summary.netProfitRaw)">{{ summary.netProfit }}</b>
      </span>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <template #empty>
        <el-empty description="当前日期区间暂无运营日报数据" />
      </template>

      <el-table-column label="统计日期" width="130" align="center">
        <template #default="{ row }">{{ row.statDate || row.reportDate || row.date || '-' }}</template>
      </el-table-column>
      <el-table-column label="新增注册" width="110" align="right">
        <template #default="{ row }">
          {{ row.registerCount ?? row.newMemberCount ?? row.memberCount ?? 0 }}
        </template>
      </el-table-column>
      <el-table-column label="充值总额" min-width="140" align="right">
        <template #default="{ row }">
          <span class="amount-positive">{{ formatAmount(row.rechargeAmount, 2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="提现总额" min-width="140" align="right">
        <template #default="{ row }">
          <span class="amount-negative">{{ formatAmount(row.withdrawAmount, 2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="有效投注" min-width="140" align="right">
        <template #default="{ row }">
          <span class="amount-neutral">
            {{ formatAmount(row.validBet ?? row.validBetAmount ?? row.betAmount, 2) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="派彩总额" min-width="140" align="right">
        <template #default="{ row }">
          <span class="amount-neutral">{{ formatAmount(row.winAmount ?? row.payoutAmount, 2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="平台净盈亏" min-width="150" align="right">
        <template #default="{ row }">
          <span :class="profitClass(row.netProfit)">
            {{ formatAmount(row.netProfit, 2) }}
          </span>
        </template>
      </el-table-column>
    </el-table>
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
