<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Refresh, Search } from '@element-plus/icons-vue'
import { fetchRebateRecords, formatRatePercent } from '@/api/growth'
import type { RebateRecord } from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<RebateRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  beneficiaryAccount: '',
  fromAccount: '',
  distance: '' as number | ''
})

const DISTANCE_OPTIONS = [
  { label: '1级（直属）', value: 1 },
  { label: '2级', value: 2 },
  { label: '3级', value: 3 },
  { label: '4级', value: 4 },
  { label: '5级', value: 5 },
  { label: '6级', value: 6 }
]

async function loadRebates(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchRebateRecords({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      beneficiaryAccount: query.beneficiaryAccount.trim() || undefined,
      fromAccount: query.fromAccount.trim() || undefined,
      distance: query.distance === '' ? undefined : query.distance
    })
    tableData.value = extractPageList(res)
    total.value = res.total ?? 0
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadRebates()
}

function handleReset(): void {
  query.beneficiaryAccount = ''
  query.fromAccount = ''
  query.distance = ''
  query.pageNo = 1
  void loadRebates()
}

onMounted(() => {
  void loadRebates()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.beneficiaryAccount"
        placeholder="接收人账号"
        clearable
        style="width: 180px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.fromAccount"
        placeholder="来源账号（下级）"
        clearable
        style="width: 180px"
        @keyup.enter="handleSearch"
      />
      <el-select
        v-model="query.distance"
        placeholder="代理层级"
        clearable
        style="width: 150px"
        @change="handleSearch"
      >
        <el-option
          v-for="item in DISTANCE_OPTIONS"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="id" label="记录ID" width="90" />
      <el-table-column label="来源注单号" min-width="175">
        <template #default="{ row }">{{ row.orderNo || '-' }}</template>
      </el-table-column>
      <el-table-column label="接收人账号" min-width="140">
        <template #default="{ row }">
          {{ row.beneficiaryAccount || row.beneficiaryId || '-' }}
        </template>
      </el-table-column>
      <el-table-column label="来源账号" min-width="140">
        <template #default="{ row }">
          {{ row.fromAccount || row.fromUserId || '-' }}
        </template>
      </el-table-column>
      <el-table-column label="代理层级" width="110" align="center">
        <template #default="{ row }">
          <el-tag size="small" type="warning" effect="plain">
            {{ row.distance }} 级
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="游戏类型" width="115" align="center">
        <template #default="{ row }">{{ row.gameKind || '-' }}</template>
      </el-table-column>
      <el-table-column label="有效投注" width="135" align="right">
        <template #default="{ row }">
          <span class="amount-neutral">{{ formatAmount(row.betAmount, 4) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="返佣比例" width="105" align="right">
        <template #default="{ row }">{{ formatRatePercent(row.rebateRate) }}</template>
      </el-table-column>
      <el-table-column label="返佣金额" width="140" align="right">
        <template #default="{ row }">
          <span class="amount-positive">+{{ formatAmount(row.rebateAmount, 4) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default>
          <el-tag type="info" size="small">已累计</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="结算时间" width="175">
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
        @current-change="loadRebates"
        @size-change="loadRebates"
      />
    </div>
  </div>
</template>
