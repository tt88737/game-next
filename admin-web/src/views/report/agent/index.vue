<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Refresh, Search } from '@element-plus/icons-vue'
import { fetchAgentReport } from '@/api/report'
import type { AgentReportRecord } from '@/types/api'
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

onMounted(() => {
  void loadAgentReport()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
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
