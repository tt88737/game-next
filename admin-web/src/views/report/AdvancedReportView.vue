<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Refresh } from '@element-plus/icons-vue'
import Decimal from 'decimal.js'
import { fetchAdvancedReport } from '@/api/report'
import type {
  AdvancedReportResponse,
  AdvancedRetentionSummary,
  AdvancedSafeDailyRecord
} from '@/types/api'
import { formatAmount } from '@/utils/format'

interface DepositTierRow {
  tierLabel: string
  userCount: number
  totalAmount: string | number
}

const loading = ref(false)
const days = ref<number>(7)
const reportData = ref<AdvancedReportResponse>({})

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

async function loadReport(): Promise<void> {
  loading.value = true
  try {
    reportData.value = await fetchAdvancedReport(days.value)
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  void loadReport()
})
</script>

<template>
  <div v-loading="loading" class="space-y-4">
    <!-- 顶部筛选栏 -->
    <div class="page-card">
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
    </div>

    <!-- 模块一：会员活跃留存概览 -->
    <div class="page-card">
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
    <div class="page-card">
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
    <div class="page-card">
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
</template>
