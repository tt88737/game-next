<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Download, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { fetchAgentReport } from '@/api/report'
import TrendChartCard from '@/components/TrendChartCard.vue'
import type { AgentReportRecord } from '@/types/api'
import { exportToCsv } from '@/utils/csv'
import { extractPageList, formatAmount } from '@/utils/format'

const loading = ref(false)
const tableData = ref<AgentReportRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  account: ''
})

async function loadAgentReport(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchAgentReport({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      account: query.account.trim() || undefined
    })
    tableData.value = extractPageList(res)
    total.value = res.total ?? 0
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadAgentReport()
}

function handleReset(): void {
  query.account = ''
  query.pageNo = 1
  void loadAgentReport()
}

function getTeamValidBet(row: AgentReportRecord): number {
  return Number(row.teamValidBet ?? row.teamValidBetAmount ?? row.teamBetAmount ?? row.validBetAmount ?? 0)
}

function getEarnedRebate(row: AgentReportRecord): number {
  return Number(row.totalEarnedRebate ?? row.totalRebateAmount ?? row.rebateAmount ?? 0)
}

const chartData = computed(() => {
  const top10 = [...tableData.value]
    .sort((a, b) => getEarnedRebate(b) - getEarnedRebate(a) || getTeamValidBet(b) - getTeamValidBet(a))
    .slice(0, 10)
  return {
    categories: top10.map((row) => row.account || row.agentAccount || `代理#${row.userId ?? row.agentId ?? '-'}`),
    series: [
      {
        name: '团队有效投注',
        color: '#2563eb',
        data: top10.map((row) => getTeamValidBet(row))
      },
      {
        name: '累计返佣金额',
        color: '#10b981',
        data: top10.map((row) => getEarnedRebate(row))
      }
    ]
  }
})

function handleExportCsv(): void {
  if (tableData.value.length === 0) {
    ElMessage.warning('暂无可导出的代理业绩数据')
    return
  }
  const headers = ['代理ID', '代理账号', '邀请码', 'VIP等级', '团队下级人数', '团队有效投注', '累计返佣金额']
  const rows = tableData.value.map((row) => [
    row.userId ?? row.agentId ?? '-',
    row.account || row.agentAccount || '-',
    row.inviteCode || '-',
    row.vipLevel !== undefined && row.vipLevel !== null ? `VIP ${row.vipLevel}` : '-',
    row.subCount ?? row.subordinateCount ?? row.teamCount ?? 0,
    formatAmount(getTeamValidBet(row), 2),
    formatAmount(getEarnedRebate(row), 4)
  ])
  exportToCsv(`agent-report-page${query.pageNo}.csv`, headers, rows)
  ElMessage.success('代理业绩报表 CSV 导出成功')
}

onMounted(() => {
  void loadAgentReport()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar" style="justify-content: space-between">
      <div class="search-bar" style="margin-bottom: 0">
        <el-input
          v-model="query.account"
          placeholder="代理账号"
          clearable
          style="width: 220px"
          @keyup.enter="handleSearch"
        />
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>
      <el-button
        type="success"
        :icon="Download"
        :disabled="tableData.length === 0"
        @click="handleExportCsv"
      >
        导出 CSV
      </el-button>
    </div>

    <TrendChartCard
      title="Top 10 代理返佣与业绩对比"
      subtitle="当前页按累计返佣降序展示前 10 名代理"
      type="bar"
      :loading="loading"
      :categories="chartData.categories"
      :series="chartData.series"
      empty-text="暂无代理业绩对比数据"
    />

    <el-table v-loading="loading" :data="tableData" border stripe>
      <template #empty>
        <el-empty description="暂无代理业绩报表数据" />
      </template>

      <el-table-column label="代理ID" width="100" align="center">
        <template #default="{ row }">{{ row.userId ?? row.agentId ?? '-' }}</template>
      </el-table-column>
      <el-table-column label="代理账号" min-width="160">
        <template #default="{ row }">{{ row.account || row.agentAccount || '-' }}</template>
      </el-table-column>
      <el-table-column label="邀请码 / VIP" min-width="160">
        <template #default="{ row }">
          <span>{{ row.inviteCode || '-' }}</span>
          <el-tag v-if="row.vipLevel !== undefined && row.vipLevel !== null" size="small" type="warning" style="margin-left: 8px">
            VIP {{ row.vipLevel }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="团队下级人数" width="140" align="right">
        <template #default="{ row }">
          {{ row.subCount ?? row.subordinateCount ?? row.teamCount ?? 0 }}
        </template>
      </el-table-column>
      <el-table-column label="团队有效投注" min-width="160" align="right">
        <template #default="{ row }">
          <span class="amount-neutral">
            {{ formatAmount(row.teamValidBet ?? row.teamValidBetAmount ?? row.teamBetAmount ?? row.validBetAmount, 2) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="累计返佣金额" min-width="160" align="right">
        <template #default="{ row }">
          <span class="amount-positive">
            {{ formatAmount(row.totalEarnedRebate ?? row.totalRebateAmount ?? row.rebateAmount, 4) }}
          </span>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[15, 30, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadAgentReport"
        @size-change="loadAgentReport"
      />
    </div>
  </div>
</template>
