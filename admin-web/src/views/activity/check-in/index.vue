<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Refresh, Search } from '@element-plus/icons-vue'
import { fetchCheckInRecords } from '@/api/activity'
import type { CheckInRecord } from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<CheckInRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  userId: '',
  memberAccount: '',
  periodKey: ''
})

async function loadRecords(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchCheckInRecords({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      userId: query.userId.trim() || undefined,
      memberAccount: query.memberAccount.trim() || undefined,
      periodKey: query.periodKey || undefined
    })
    tableData.value = extractPageList(res)
    total.value = res.total ?? 0
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadRecords()
}

function handleReset(): void {
  query.userId = ''
  query.memberAccount = ''
  query.periodKey = ''
  query.pageNo = 1
  void loadRecords()
}

onMounted(() => {
  void loadRecords()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.userId"
        placeholder="会员ID"
        clearable
        style="width: 140px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.memberAccount"
        placeholder="会员账号"
        clearable
        style="width: 180px"
        @keyup.enter="handleSearch"
      />
      <el-date-picker
        v-model="query.periodKey"
        type="date"
        value-format="YYYY-MM-DD"
        placeholder="签到日期"
        clearable
        style="width: 160px"
      />
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column label="业务单号 / ID" min-width="180">
        <template #default="{ row }">{{ row.bizNo || row.orderNo || row.id }}</template>
      </el-table-column>
      <el-table-column prop="userId" label="会员ID" width="100" />
      <el-table-column label="会员账号" min-width="130">
        <template #default="{ row }">{{ row.memberAccount || '-' }}</template>
      </el-table-column>
      <el-table-column label="签到日期" width="125">
        <template #default="{ row }">{{ row.periodKey || '-' }}</template>
      </el-table-column>
      <el-table-column label="连续签到阶梯" width="130" align="center">
        <template #default="{ row }">
          <el-tag size="small" type="warning">
            第 {{ row.gearNo ?? '-' }} 天
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="签到奖励" width="140" align="right">
        <template #default="{ row }">
          <span class="amount-positive">+{{ formatAmount(row.rewardAmount, 2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="签到时间" width="175">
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
        @current-change="loadRecords"
        @size-change="loadRecords"
      />
    </div>
  </div>
</template>
