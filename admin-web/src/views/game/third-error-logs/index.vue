<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Refresh, Search, View } from '@element-plus/icons-vue'
import { fetchThirdErrorLogs } from '@/api/game'
import type { PageResult, ThirdApiErrorLogRecord } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<ThirdApiErrorLogRecord[]>([])
const total = ref(0)

const detailVisible = ref(false)
const currentDetail = ref<ThirdApiErrorLogRecord | null>(null)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  providerCode: '',
  direction: '',
  apiAction: '',
  roundOrderNo: '',
  userId: ''
})

async function loadLogs(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchThirdErrorLogs({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      providerCode: query.providerCode.trim() || undefined,
      direction: query.direction || undefined,
      apiAction: query.apiAction.trim() || undefined,
      roundOrderNo: query.roundOrderNo.trim() || undefined,
      userId: query.userId.trim() || undefined
    })
    if (Array.isArray(res)) {
      tableData.value = res
      total.value = res.length
    } else {
      const pageRes = res as PageResult<ThirdApiErrorLogRecord>
      tableData.value = extractPageList(pageRes)
      total.value = pageRes.total ?? tableData.value.length
    }
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadLogs()
}

function handleReset(): void {
  query.providerCode = ''
  query.direction = ''
  query.apiAction = ''
  query.roundOrderNo = ''
  query.userId = ''
  query.pageNo = 1
  void loadLogs()
}

function openDetail(row: ThirdApiErrorLogRecord): void {
  currentDetail.value = row
  detailVisible.value = true
}

onMounted(() => {
  void loadLogs()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.providerCode"
        placeholder="厂商编码 (如 PG)"
        clearable
        style="width: 150px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.direction" placeholder="调用方向" clearable style="width: 150px" @change="handleSearch">
        <el-option label="出站 (OUTBOUND)" value="OUTBOUND" />
        <el-option label="入站回调 (INBOUND)" value="INBOUND" />
      </el-select>
      <el-input
        v-model="query.apiAction"
        placeholder="动作 (如 launch/bet)"
        clearable
        style="width: 160px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.roundOrderNo"
        placeholder="局单号"
        clearable
        style="width: 180px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.userId"
        placeholder="会员 ID"
        clearable
        style="width: 130px"
        @keyup.enter="handleSearch"
      />
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="providerCode" label="厂商" width="110">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ row.providerCode }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="方向" width="115" align="center">
        <template #default="{ row }">
          <el-tag :type="row.direction === 'INBOUND' ? 'warning' : 'primary'" size="small">
            {{ row.direction || '-' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="apiAction" label="接口动作" width="130" show-overflow-tooltip />
      <el-table-column prop="httpStatus" label="HTTP 状态" width="95" align="center">
        <template #default="{ row }">{{ row.httpStatus ?? '-' }}</template>
      </el-table-column>
      <el-table-column prop="errorCode" label="错误码" width="120" show-overflow-tooltip>
        <template #default="{ row }">{{ row.errorCode || '-' }}</template>
      </el-table-column>
      <el-table-column prop="errorMsg" label="错误信息" min-width="200" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="text-rose-600">{{ row.errorMsg || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column prop="roundOrderNo" label="局单号" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">{{ row.roundOrderNo || '-' }}</template>
      </el-table-column>
      <el-table-column label="耗时" width="90" align="right">
        <template #default="{ row }">
          {{ row.latencyMs !== null && row.latencyMs !== undefined ? `${row.latencyMs}ms` : '-' }}
        </template>
      </el-table-column>
      <el-table-column label="记录时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="90" fixed="right" align="center">
        <template #default="{ row }">
          <el-button type="primary" link :icon="View" @click="openDetail(row)">详情</el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[15, 30, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadLogs"
        @size-change="handleSearch"
      />
    </div>

    <el-dialog v-model="detailVisible" title="三方 API 故障详情" width="680px" destroy-on-close>
      <el-descriptions v-if="currentDetail" :column="2" border size="small">
        <el-descriptions-item label="厂商">{{ currentDetail.providerCode }}</el-descriptions-item>
        <el-descriptions-item label="方向 / 动作">{{ currentDetail.direction }} / {{ currentDetail.apiAction }}</el-descriptions-item>
        <el-descriptions-item label="Trace ID">{{ currentDetail.traceId || '-' }}</el-descriptions-item>
        <el-descriptions-item label="会员 ID">{{ currentDetail.userId ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="局单号">{{ currentDetail.roundOrderNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="耗时 / HTTP">{{ currentDetail.latencyMs ?? '-' }}ms / {{ currentDetail.httpStatus ?? '-' }}</el-descriptions-item>
        <el-descriptions-item label="请求 URL" :span="2">
          <span class="break-all text-xs">{{ currentDetail.requestUrl || '-' }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="错误信息" :span="2">
          <span class="text-rose-600">{{ currentDetail.errorCode ? `[${currentDetail.errorCode}] ` : '' }}{{ currentDetail.errorMsg || '-' }}</span>
        </el-descriptions-item>
        <el-descriptions-item label="请求报文 (脱敏)" :span="2">
          <pre class="max-h-40 overflow-auto whitespace-pre-wrap break-all text-xs">{{ currentDetail.requestBody || '-' }}</pre>
        </el-descriptions-item>
        <el-descriptions-item label="响应报文" :span="2">
          <pre class="max-h-40 overflow-auto whitespace-pre-wrap break-all text-xs">{{ currentDetail.responseBody || '-' }}</pre>
        </el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>
