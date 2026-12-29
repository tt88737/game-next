<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Refresh, Search, View } from '@element-plus/icons-vue'
import { fetchFinanceNotifyLogs } from '@/api/finance'
import type { FinanceGatewayNotifyLogRecord, PageResult } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<FinanceGatewayNotifyLogRecord[]>([])
const total = ref(0)

const detailVisible = ref(false)
const currentDetail = ref<FinanceGatewayNotifyLogRecord | null>(null)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  bizType: '',
  channelCode: '',
  orderNo: '',
  thirdPartyOrderNo: '',
  verifyStatus: '' as number | ''
})

function verifyStatusMeta(status?: number | null): { text: string; type: 'info' | 'success' | 'danger' | 'warning' } {
  if (status === 1) return { text: '验签通过', type: 'success' }
  if (status === 2) return { text: '验签失败', type: 'danger' }
  if (status === 3) return { text: '重复通知', type: 'warning' }
  if (status === 4) return { text: '金额不符', type: 'danger' }
  return { text: '待验签', type: 'info' }
}

function processStatusMeta(status?: number | null): { text: string; type: 'info' | 'success' | 'danger' } {
  if (status === 1) return { text: '处理成功', type: 'success' }
  if (status === 2) return { text: '处理失败', type: 'danger' }
  return { text: '未处理', type: 'info' }
}

async function loadLogs(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchFinanceNotifyLogs({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      bizType: query.bizType || undefined,
      channelCode: query.channelCode.trim() || undefined,
      orderNo: query.orderNo.trim() || undefined,
      thirdPartyOrderNo: query.thirdPartyOrderNo.trim() || undefined,
      verifyStatus: query.verifyStatus === '' ? undefined : query.verifyStatus
    })
    if (Array.isArray(res)) {
      tableData.value = res
      total.value = res.length
    } else {
      const pageRes = res as PageResult<FinanceGatewayNotifyLogRecord>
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
  query.bizType = ''
  query.channelCode = ''
  query.orderNo = ''
  query.thirdPartyOrderNo = ''
  query.verifyStatus = ''
  query.pageNo = 1
  void loadLogs()
}

function openDetail(row: FinanceGatewayNotifyLogRecord): void {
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
      <el-select v-model="query.bizType" placeholder="业务类型" clearable style="width: 130px" @change="handleSearch">
        <el-option label="充值 (RECHARGE)" value="RECHARGE" />
        <el-option label="代付 (WITHDRAW)" value="WITHDRAW" />
      </el-select>
      <el-input
        v-model="query.channelCode"
        placeholder="通道编码"
        clearable
        style="width: 150px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.orderNo"
        placeholder="平台订单号"
        clearable
        style="width: 190px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.thirdPartyOrderNo"
        placeholder="三方流水号"
        clearable
        style="width: 190px"
        @keyup.enter="handleSearch"
      />
      <el-select
        v-model="query.verifyStatus"
        placeholder="验签状态"
        clearable
        style="width: 135px"
        @change="handleSearch"
      >
        <el-option label="待验签 (0)" :value="0" />
        <el-option label="验签通过 (1)" :value="1" />
        <el-option label="验签失败 (2)" :value="2" />
        <el-option label="重复通知 (3)" :value="3" />
        <el-option label="金额不符 (4)" :value="4" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="notifyId" label="通知 ID" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">{{ row.notifyId || '-' }}</template>
      </el-table-column>
      <el-table-column label="业务类型" width="110" align="center">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ row.bizType || '-' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="channelCode" label="通道编码" width="130" show-overflow-tooltip>
        <template #default="{ row }">{{ row.channelCode || '-' }}</template>
      </el-table-column>
      <el-table-column prop="orderNo" label="平台订单号" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">{{ row.orderNo || '-' }}</template>
      </el-table-column>
      <el-table-column prop="thirdPartyOrderNo" label="三方流水号" min-width="170" show-overflow-tooltip>
        <template #default="{ row }">{{ row.thirdPartyOrderNo || '-' }}</template>
      </el-table-column>
      <el-table-column prop="clientIp" label="来源 IP" width="135" show-overflow-tooltip>
        <template #default="{ row }">{{ row.clientIp || '-' }}</template>
      </el-table-column>
      <el-table-column label="验签状态" width="105" align="center">
        <template #default="{ row }">
          <el-tag :type="verifyStatusMeta(row.verifyStatus).type" size="small">
            {{ verifyStatusMeta(row.verifyStatus).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="处理状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="processStatusMeta(row.processStatus).type" size="small">
            {{ processStatusMeta(row.processStatus).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="errorMsg" label="错误信息" min-width="170" show-overflow-tooltip>
        <template #default="{ row }">
          <span :class="{ 'text-rose-600': Boolean(row.errorMsg) }">{{ row.errorMsg || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="回调时间" width="170">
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

    <el-dialog v-model="detailVisible" title="三方回调报文详情" width="680px" destroy-on-close>
      <el-descriptions v-if="currentDetail" :column="2" border size="small">
        <el-descriptions-item label="通知 ID">{{ currentDetail.notifyId || '-' }}</el-descriptions-item>
        <el-descriptions-item label="通道编码">{{ currentDetail.channelCode || '-' }}</el-descriptions-item>
        <el-descriptions-item label="平台订单号">{{ currentDetail.orderNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="三方流水号">{{ currentDetail.thirdPartyOrderNo || '-' }}</el-descriptions-item>
        <el-descriptions-item label="来源 IP">{{ currentDetail.clientIp || '-' }}</el-descriptions-item>
        <el-descriptions-item label="回调时间">{{ formatDateTime(currentDetail.createTime) }}</el-descriptions-item>
        <el-descriptions-item label="请求头 (脱敏)" :span="2">
          <pre class="max-h-36 overflow-auto whitespace-pre-wrap break-all text-xs">{{ currentDetail.requestHeaders || '-' }}</pre>
        </el-descriptions-item>
        <el-descriptions-item label="原始请求报文" :span="2">
          <pre class="max-h-48 overflow-auto whitespace-pre-wrap break-all text-xs">{{ currentDetail.requestBody || '-' }}</pre>
        </el-descriptions-item>
        <el-descriptions-item label="响应内容" :span="2">
          <pre class="max-h-32 overflow-auto whitespace-pre-wrap break-all text-xs">{{ currentDetail.responseBody || '-' }}</pre>
        </el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>
  </div>
</template>
