<script setup lang="ts">
import { onActivated, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { Check, Close, CopyDocument, Download, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  approveRechargeOrder,
  batchRechargeAction,
  fetchRechargePage,
  rejectRechargeOrder
} from '@/api/finance'
import BatchResultDialog from '@/components/BatchResultDialog.vue'
import MemberQuickDrawer from '@/components/MemberQuickDrawer.vue'
import { usePendingTodosStore } from '@/stores/pendingTodos'
import type { BatchActionResultVO, RechargeOrder } from '@/types/api'
import { downloadCsvWithAuth } from '@/utils/download'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

defineOptions({ name: 'FinanceRecharge' })

const route = useRoute()
const pendingTodosStore = usePendingTodosStore()
const loading = ref(false)
const exporting = ref(false)
const batchLoading = ref(false)
const actionId = ref<string | number | null>(null)
const tableData = ref<RechargeOrder[]>([])
const total = ref(0)
const selectedRows = ref<RechargeOrder[]>([])
const batchResultVisible = ref(false)
const batchResult = ref<BatchActionResultVO | null>(null)

// 会员全景抽屉
const memberDrawerVisible = ref(false)
const drawerUserId = ref<string | number | null>(null)
const drawerAccount = ref('')

function openMemberDrawer(row: RechargeOrder): void {
  drawerUserId.value = row.userId ?? null
  drawerAccount.value = row.memberAccount || ''
  memberDrawerVisible.value = true
}

async function copyOrderNo(orderNo?: string): Promise<void> {
  if (!orderNo) return
  try {
    await navigator.clipboard.writeText(orderNo)
    ElMessage.success('已复制单号')
  } catch {
    ElMessage.warning('复制失败，请手动复制')
  }
}

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  orderNo: '',
  memberKeyword: '',
  status: '' as number | ''
})

function statusLabel(status: number): { text: string; type: 'warning' | 'success' | 'danger' } {
  if (status === 0) return { text: '待确认', type: 'warning' }
  if (status === 1) return { text: '已入账', type: 'success' }
  return { text: '已驳回', type: 'danger' }
}

async function loadOrders(): Promise<void> {
  loading.value = true
  try {
    const keyword = query.memberKeyword.trim()
    const isNumeric = /^\d+$/.test(keyword)
    const res = await fetchRechargePage({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      orderNo: query.orderNo.trim() || undefined,
      userId: keyword && isNumeric ? keyword : undefined,
      account: keyword && !isNumeric ? keyword : undefined,
      status: query.status === '' ? undefined : query.status
    })
    tableData.value = extractPageList(res)
    total.value = res.total ?? 0
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadOrders()
}

function handleReset(): void {
  query.orderNo = ''
  query.memberKeyword = ''
  query.status = ''
  query.pageNo = 1
  void loadOrders()
}

async function handleApprove(row: RechargeOrder): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认审核通过充值单【${row.orderNo}】（金额 ${formatAmount(row.amount, 4)}）并入账吗？`,
      '充值审核通过',
      { confirmButtonText: '确认入账', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }

  actionId.value = row.id
  try {
    await approveRechargeOrder(row.id, { remark: '后台审核确认入账' })
    ElMessage.success('充值订单已审核通过并入账')
    await loadOrders()
    void pendingTodosStore.refreshOnce()
  } finally {
    actionId.value = null
  }
}

async function handleExportCsv(): Promise<void> {
  exporting.value = true
  try {
    const keyword = query.memberKeyword.trim()
    const isNumeric = /^\d+$/.test(keyword)
    await downloadCsvWithAuth(
      '/admin/finance/recharge/export',
      {
        orderNo: query.orderNo.trim() || undefined,
        userId: keyword && isNumeric ? keyword : undefined,
        account: keyword && !isNumeric ? keyword : undefined,
        status: query.status === '' ? undefined : query.status
      },
      'recharge-orders.csv'
    )
  } finally {
    exporting.value = false
  }
}

function handleSelectionChange(rows: RechargeOrder[]): void {
  selectedRows.value = rows
}

async function handleBatchAction(action: 'APPROVE' | 'REJECT'): Promise<void> {
  const ids = selectedRows.value.map((r) => r.id)
  if (ids.length === 0) {
    ElMessage.warning('请先勾选要操作的充值订单')
    return
  }
  let remark = '后台批量审核确认入账'
  if (action === 'APPROVE') {
    try {
      await ElMessageBox.confirm(
        `确认批量审核通过所选 ${ids.length} 笔充值订单并入账吗？（非待确认状态订单将自动跳过）`,
        '批量确认入账',
        { confirmButtonText: '确认通过', cancelButtonText: '取消', type: 'warning' }
      )
    } catch {
      return
    }
  } else {
    try {
      const { value } = await ElMessageBox.prompt(
        `请输入批量驳回所选 ${ids.length} 笔充值订单的原因（必填）：`,
        '批量驳回充值',
        {
          confirmButtonText: '确认驳回',
          cancelButtonText: '取消',
          inputPlaceholder: '例如：未收到实际转账',
          inputValidator: (val) => (val && val.trim().length > 0 ? true : '驳回原因不能为空')
        }
      )
      remark = value.trim()
    } catch {
      return
    }
  }

  batchLoading.value = true
  try {
    batchResult.value = await batchRechargeAction({ ids, action, remark })
    batchResultVisible.value = true
    selectedRows.value = []
    await loadOrders()
    void pendingTodosStore.refreshOnce()
  } finally {
    batchLoading.value = false
  }
}

async function handleReject(row: RechargeOrder): Promise<void> {
  try {
    const { value } = await ElMessageBox.prompt(
      `请输入驳回充值单【${row.orderNo}】的原因：`,
      '充值审核驳回',
      {
        confirmButtonText: '确认驳回',
        cancelButtonText: '取消',
        inputPlaceholder: '例如：未收到实际转账',
        inputValidator: (val) => (val && val.trim().length > 0 ? true : '驳回原因不能为空')
      }
    )
    actionId.value = row.id
    await rejectRechargeOrder(row.id, { remark: value.trim() })
    ElMessage.success('充值订单已驳回')
    await loadOrders()
    void pendingTodosStore.refreshOnce()
  } catch {
    // 取消或校验未通过
  } finally {
    actionId.value = null
  }
}

function applyRouteStatus(): boolean {
  const rawStatus = route.query.status
  if (typeof rawStatus === 'string' && rawStatus.trim() !== '' && !Number.isNaN(Number(rawStatus))) {
    query.status = Number(rawStatus)
    query.pageNo = 1
    return true
  }
  return false
}

watch(
  () => route.query.status,
  (val) => {
    if (typeof val === 'string' && val.trim() !== '' && !Number.isNaN(Number(val))) {
      query.status = Number(val)
      query.pageNo = 1
      void loadOrders()
    }
  }
)

onMounted(() => {
  applyRouteStatus()
  void loadOrders()
})

onActivated(() => {
  if (applyRouteStatus()) {
    void loadOrders()
  }
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.orderNo"
        placeholder="充值单号"
        clearable
        style="width: 210px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.memberKeyword"
        placeholder="会员ID / 账号"
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.status" placeholder="订单状态" clearable style="width: 135px" @change="handleSearch">
        <el-option label="待确认" :value="0" />
        <el-option label="已入账" :value="1" />
        <el-option label="已驳回" :value="2" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button
        v-perm="'finance:recharge:list'"
        :icon="Download"
        :loading="exporting"
        @click="handleExportCsv"
      >
        导出 CSV
      </el-button>
    </div>

    <div
      v-if="selectedRows.length > 0"
      class="mb-3 flex flex-wrap items-center gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm dark:border-amber-800/60 dark:bg-amber-950/30"
    >
      <span class="text-slate-700 dark:text-slate-200">
        已选 <strong>{{ selectedRows.length }}</strong> 笔订单
      </span>
      <el-button
        v-perm="'finance:recharge:audit'"
        type="success"
        size="small"
        :loading="batchLoading"
        @click="handleBatchAction('APPROVE')"
      >
        批量确认入账
      </el-button>
      <el-button
        v-perm="'finance:recharge:audit'"
        type="danger"
        size="small"
        :loading="batchLoading"
        @click="handleBatchAction('REJECT')"
      >
        批量驳回
      </el-button>
    </div>

    <el-table
      v-loading="loading"
      :data="tableData"
      border
      stripe
      @selection-change="handleSelectionChange"
    >
      <el-table-column type="selection" width="46" align="center" />
      <el-table-column label="充值单号" min-width="150">
        <template #default="{ row }">
          <div class="flex items-center gap-1">
            <span class="truncate" :title="row.orderNo">{{ row.orderNo }}</span>
            <el-button link type="primary" :icon="CopyDocument" @click="copyOrderNo(row.orderNo)" />
          </div>
        </template>
      </el-table-column>
      <el-table-column label="会员账号 / ID" min-width="135">
        <template #default="{ row }">
          <el-button type="primary" link @click="openMemberDrawer(row)">
            {{ row.memberAccount || `会员#${row.userId}` }}
            <span class="ml-1 text-xs opacity-75">(#{{ row.userId }})</span>
          </el-button>
        </template>
      </el-table-column>
      <el-table-column prop="channelName" label="支付渠道" width="110" show-overflow-tooltip />
      <el-table-column label="充值金额" width="115" align="right">
        <template #default="{ row }">
          <span class="amount-positive">{{ formatAmount(row.amount, 2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="85" align="center">
        <template #default="{ row }">
          <el-tag :type="statusLabel(row.status).type" size="small">
            {{ statusLabel(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="110" show-overflow-tooltip>
        <template #default="{ row }">{{ row.remark || '-' }}</template>
      </el-table-column>
      <el-table-column label="申请时间" width="150">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="审核人/时间" width="155" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.auditTime">{{ row.auditBy || '-' }} / {{ formatDateTime(row.auditTime) }}</span>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="130" align="center" fixed="right">
        <template #default="{ row }">
          <template v-if="row.status === 0">
            <el-button
              v-perm="'finance:recharge:audit'"
              type="success"
              link
              :icon="Check"
              :loading="actionId === row.id"
              @click="handleApprove(row)"
            >
              通过
            </el-button>
            <el-button
              v-perm="'finance:recharge:audit'"
              type="danger"
              link
              :icon="Close"
              :loading="actionId === row.id"
              @click="handleReject(row)"
            >
              驳回
            </el-button>
          </template>
          <span v-else style="color: #94a3b8">已完结</span>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadOrders"
        @size-change="loadOrders"
      />
    </div>

    <MemberQuickDrawer
      v-model="memberDrawerVisible"
      :user-id="drawerUserId"
      :account="drawerAccount"
    />

    <BatchResultDialog
      v-model="batchResultVisible"
      title="充值订单批量操作结果"
      :result="batchResult"
    />
  </div>
</template>
