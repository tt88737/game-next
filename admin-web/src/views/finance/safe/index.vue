<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Coin, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { fetchSafeRecords, settleSafeInterest } from '@/api/safe'
import type { SafeRecord } from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const loading = ref(false)
const settling = ref(false)
const tableData = ref<SafeRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  userId: '',
  memberAccount: '',
  bizNo: '',
  recordType: ''
})

function recordTypeMeta(
  recordType: string
): { text: string; type: 'primary' | 'warning' | 'success' | 'info' } {
  const upper = (recordType || '').toUpperCase()
  if (upper === 'TRANSFER_IN' || upper === 'IN') {
    return { text: '主钱包转入', type: 'primary' }
  }
  if (upper === 'TRANSFER_OUT' || upper === 'OUT') {
    return { text: '转出至主钱包', type: 'warning' }
  }
  if (upper === 'INTEREST' || upper === 'SETTLE_INTEREST') {
    return { text: '日结利息', type: 'success' }
  }
  return { text: recordType || '-', type: 'info' }
}

function isOutType(recordType: string): boolean {
  const upper = (recordType || '').toUpperCase()
  return upper === 'TRANSFER_OUT' || upper === 'OUT'
}

async function loadRecords(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchSafeRecords({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      userId: query.userId.trim() || undefined,
      memberAccount: query.memberAccount.trim() || undefined,
      bizNo: query.bizNo.trim() || undefined,
      recordType: query.recordType || undefined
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
  query.bizNo = ''
  query.recordType = ''
  query.pageNo = 1
  void loadRecords()
}

async function handleSettleInterest(): Promise<void> {
  try {
    await ElMessageBox.confirm(
      '确认立即手动触发今日保险箱日结利息派发吗？（系统按日幂等处理，已结息账户不会重复发放）',
      '手动触发今日结息',
      { confirmButtonText: '确认触发', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }

  settling.value = true
  try {
    const res = await settleSafeInterest()
    if (res && typeof res.settledCount === 'number') {
      const dateTip = res.settledDate ? `（${res.settledDate}）` : ''
      ElMessage.success(
        `今日结息${dateTip}执行完成：共派发 ${res.settledCount} 笔，合计利息 ${formatAmount(res.totalInterest, 2)}`
      )
    } else {
      ElMessage.success('今日保险箱结息已触发完成')
    }
    await loadRecords()
  } finally {
    settling.value = false
  }
}

onMounted(() => {
  void loadRecords()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar" style="justify-content: space-between">
      <div class="search-bar" style="margin-bottom: 0">
        <el-input
          v-model="query.bizNo"
          placeholder="流水单号"
          clearable
          style="width: 190px"
          @keyup.enter="handleSearch"
        />
        <el-input
          v-model="query.userId"
          placeholder="会员ID"
          clearable
          style="width: 130px"
          @keyup.enter="handleSearch"
        />
        <el-input
          v-model="query.memberAccount"
          placeholder="会员账号"
          clearable
          style="width: 160px"
          @keyup.enter="handleSearch"
        />
        <el-select v-model="query.recordType" placeholder="业务类型" clearable style="width: 150px">
          <el-option label="主钱包转入" value="TRANSFER_IN" />
          <el-option label="转出至主钱包" value="TRANSFER_OUT" />
          <el-option label="日结利息" value="INTEREST" />
        </el-select>
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>

      <el-button
        type="warning"
        :icon="Coin"
        :loading="settling"
        @click="handleSettleInterest"
      >
        手动触发今日结息
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="bizNo" label="业务流水号" min-width="190" />
      <el-table-column prop="userId" label="会员ID" width="95" />
      <el-table-column label="会员账号" min-width="125">
        <template #default="{ row }">{{ row.memberAccount || '-' }}</template>
      </el-table-column>
      <el-table-column label="业务类型" width="130" align="center">
        <template #default="{ row }">
          <el-tag :type="recordTypeMeta(row.recordType).type" size="small">
            {{ recordTypeMeta(row.recordType).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="变动金额" width="140" align="right">
        <template #default="{ row }">
          <span :class="isOutType(row.recordType) ? 'amount-negative' : 'amount-positive'">
            {{ isOutType(row.recordType) ? '-' : '+' }}{{ formatAmount(row.amount, 4) }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="变动后余额" width="140" align="right">
        <template #default="{ row }">
          <span class="amount-neutral">{{ formatAmount(row.balanceAfter, 4) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="备注" min-width="160">
        <template #default="{ row }">{{ row.remark || '-' }}</template>
      </el-table-column>
      <el-table-column label="发生时间" width="175">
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
