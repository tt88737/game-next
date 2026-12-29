<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { Refresh, Search } from '@element-plus/icons-vue'
import Decimal from 'decimal.js'
import { fetchAdvancedReport, fetchCohortReport } from '@/api/report'
import type {
  AdvancedReportResponse,
  AdvancedRetentionSummary,
  AdvancedSafeDailyRecord,
  CohortRetentionRecord,
  PageResult
} from '@/types/api'
import { extractPageList, formatAmount } from '@/utils/format'

interface DepositTierRow {
  tierLabel: string
  userCount: number
  totalAmount: string | number
}

const activeTab = ref<'overview' | 'cohort'>('overview')

const loading = ref(false)
const days = ref<number>(7)
const reportData = ref<AdvancedReportResponse>({})

// Cohort 留存矩阵状态
const cohortLoading = ref(false)
const cohortDays = ref<number>(14)
const cohortChannelCode = ref('')
const cohortRows = ref<CohortRetentionRecord[]>([])
const cohortLoaded = ref(false)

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

watch(activeTab, (tab) => {
  if (tab === 'cohort' && !cohortLoaded.value) {
    void loadCohortReport()
  }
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
    </el-tabs>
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
</style>
