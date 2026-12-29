<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Refresh, Search } from '@element-plus/icons-vue'
import { fetchWashRecords, formatRatePercent } from '@/api/growth'
import type { WashRecord } from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<WashRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  memberAccount: ''
})

async function loadWashRecords(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchWashRecords({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      memberAccount: query.memberAccount.trim() || undefined
    })
    tableData.value = extractPageList(res)
    total.value = res.total ?? 0
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadWashRecords()
}

function handleReset(): void {
  query.memberAccount = ''
  query.pageNo = 1
  void loadWashRecords()
}

onMounted(() => {
  void loadWashRecords()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.memberAccount"
        placeholder="会员账号"
        clearable
        style="width: 200px"
        @keyup.enter="handleSearch"
      />
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column label="领取单号 / ID" min-width="170">
        <template #default="{ row }">{{ row.orderNo || row.id }}</template>
      </el-table-column>
      <el-table-column label="会员账号" min-width="140">
        <template #default="{ row }">{{ row.memberAccount || row.userId || '-' }}</template>
      </el-table-column>
      <el-table-column label="VIP 等级" width="110" align="center">
        <template #default="{ row }">
          <el-tag size="small" type="warning">VIP {{ row.vipLevel }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="洗码投注额" width="150" align="right">
        <template #default="{ row }">
          <span class="amount-neutral">{{ formatAmount(row.betAmount, 4) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="洗码比例" width="110" align="right">
        <template #default="{ row }">{{ formatRatePercent(row.washRate) }}</template>
      </el-table-column>
      <el-table-column label="洗码返水金额" width="150" align="right">
        <template #default="{ row }">
          <span class="amount-positive">+{{ formatAmount(row.washAmount, 4) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default>
          <el-tag type="success" size="small">已入账</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="领取时间" width="175">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[15, 30, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadWashRecords"
        @size-change="loadWashRecords"
      />
    </div>
  </div>
</template>
