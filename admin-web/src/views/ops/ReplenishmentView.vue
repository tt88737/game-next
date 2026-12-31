<script setup lang="ts">
import { computed, onActivated, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import Decimal from 'decimal.js'
import { Check, Close, CopyDocument, Delete, Download, Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import BatchResultDialog from '@/components/BatchResultDialog.vue'
import MemberQuickDrawer from '@/components/MemberQuickDrawer.vue'
import {
  auditReplenishment,
  batchAuditReplenishments,
  createReplenishment,
  deleteWorkOrderConfig,
  fetchReplenishments,
  fetchWorkOrderConfigs,
  saveWorkOrderConfig,
  type ReplenishmentPageResponse
} from '@/api/ops'
import { usePendingTodosStore } from '@/stores/pendingTodos'
import type {
  BatchActionResultVO,
  OpsReplenishmentRecord,
  OpsWorkOrderConfigRecord,
  PageResult
} from '@/types/api'
import { downloadCsvWithAuth } from '@/utils/download'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

defineOptions({ name: 'OpsReplenishment' })

const route = useRoute()
const pendingTodosStore = usePendingTodosStore()
const activeTab = ref<'replenish' | 'workorder'>('replenish')

// 会员全景抽屉
const memberDrawerVisible = ref(false)
const drawerUserId = ref<string | number | null>(null)
const drawerAccount = ref('')

function openMemberDrawer(row: OpsReplenishmentRecord): void {
  drawerUserId.value = row.userId ?? null
  drawerAccount.value = row.username || ''
  memberDrawerVisible.value = true
}

async function copyText(text?: string | null): Promise<void> {
  if (!text) return
  try {
    await navigator.clipboard.writeText(String(text))
    ElMessage.success('已复制单号')
  } catch {
    ElMessage.warning('复制失败，请手动复制')
  }
}

// ==================== Tab 1: UTR 掉单补单审核 ====================
const repLoading = ref(false)
const repExporting = ref(false)
const repBatchLoading = ref(false)
const repList = ref<OpsReplenishmentRecord[]>([])
const repTotal = ref(0)
const selectedRepRows = ref<OpsReplenishmentRecord[]>([])
const batchResultVisible = ref(false)
const batchResult = ref<BatchActionResultVO | null>(null)
const summaryState = reactive({
  pendingCount: 0,
  approvedAmount: '0.00',
  todayCount: 0
})

const repQuery = reactive({
  pageNo: 1,
  pageSize: 15,
  utrNo: '',
  account: '',
  status: ''
})

function repStatusMeta(status?: string | number): { text: string; type: 'warning' | 'success' | 'danger' | 'info' } {
  const normalized = status !== undefined && status !== null ? String(status).trim().toUpperCase() : ''
  if (normalized === 'APPROVED' || normalized === '1') return { text: '已通过', type: 'success' }
  if (normalized === 'REJECTED' || normalized === '2') return { text: '已驳回', type: 'danger' }
  if (normalized === 'PENDING' || normalized === '0') return { text: '待审核', type: 'warning' }
  return { text: normalized || '-', type: 'info' }
}

function isPendingStatus(status?: string | number): boolean {
  const normalized = status !== undefined && status !== null ? String(status).trim().toUpperCase() : ''
  return normalized === 'PENDING' || normalized === '0'
}

async function loadReplenishments(): Promise<void> {
  repLoading.value = true
  try {
    const res = await fetchReplenishments({
      pageNo: repQuery.pageNo,
      pageSize: repQuery.pageSize,
      utrNo: repQuery.utrNo.trim() || undefined,
      account: repQuery.account.trim() || undefined,
      status: repQuery.status || undefined
    })
    let list: OpsReplenishmentRecord[] = []
    if (Array.isArray(res)) {
      list = res
      repList.value = list
      repTotal.value = list.length
    } else {
      const pageRes = res as ReplenishmentPageResponse
      list = extractPageList(pageRes)
      repList.value = list
      repTotal.value = pageRes.total ?? list.length

      const summary = pageRes.summary
      if (
        summary ||
        pageRes.pendingCount !== undefined ||
        pageRes.approvedAmount !== undefined ||
        pageRes.approvedTotalAmount !== undefined
      ) {
        summaryState.pendingCount = Number(summary?.pendingCount ?? pageRes.pendingCount ?? 0)
        summaryState.approvedAmount = formatAmount(
          summary?.approvedAmount ??
            summary?.approvedTotalAmount ??
            pageRes.approvedAmount ??
            pageRes.approvedTotalAmount ??
            0
        )
        summaryState.todayCount = Number(summary?.todayCount ?? pageRes.todayCount ?? 0)
        return
      }
    }
    // 兜底汇总当前页统计
    summaryState.pendingCount = list.filter((item) => item.status === 'PENDING').length
    summaryState.approvedAmount = list
      .filter((item) => item.status === 'APPROVED')
      .reduce((acc, item) => acc.plus(new Decimal(item.amount || 0)), new Decimal(0))
      .toFixed(2)
    const todayPrefix = new Date().toISOString().slice(0, 10)
    summaryState.todayCount = list.filter((item) =>
      String(item.createTime || '').startsWith(todayPrefix)
    ).length
  } finally {
    repLoading.value = false
  }
}

function handleRepSearch(): void {
  repQuery.pageNo = 1
  void loadReplenishments()
}

function handleRepReset(): void {
  repQuery.utrNo = ''
  repQuery.account = ''
  repQuery.status = ''
  repQuery.pageNo = 1
  void loadReplenishments()
}

async function handleExportRepCsv(): Promise<void> {
  repExporting.value = true
  try {
    await downloadCsvWithAuth(
      '/admin/ops/replenishments/export',
      {
        utrNo: repQuery.utrNo.trim() || undefined,
        username: repQuery.account.trim() || undefined,
        status: repQuery.status || undefined
      },
      'replenishments.csv'
    )
  } finally {
    repExporting.value = false
  }
}

function handleRepSelectionChange(rows: OpsReplenishmentRecord[]): void {
  selectedRepRows.value = rows
}

async function handleBatchAuditRep(action: 'APPROVE' | 'REJECT'): Promise<void> {
  const ids = selectedRepRows.value.map((r) => r.id)
  if (ids.length === 0) {
    ElMessage.warning('请先勾选要审核的补单申请')
    return
  }
  let remark = '批量审核通过'
  if (action === 'APPROVE') {
    try {
      await ElMessageBox.confirm(
        `确认批量审核通过所选 ${ids.length} 笔补单申请并入账吗？（非待审核状态将自动跳过）`,
        '批量通过补单',
        { confirmButtonText: '确认通过', cancelButtonText: '取消', type: 'warning' }
      )
    } catch {
      return
    }
  } else {
    try {
      const { value } = await ElMessageBox.prompt(
        `请输入批量驳回所选 ${ids.length} 笔补单申请的原因（必填）：`,
        '批量驳回补单',
        {
          confirmButtonText: '确认驳回',
          cancelButtonText: '取消',
          inputPlaceholder: '例如：UTR 流水核验无此笔到账',
          inputValidator: (val) => (val && val.trim().length > 0 ? true : '驳回原因不能为空')
        }
      )
      remark = value.trim()
    } catch {
      return
    }
  }
  repBatchLoading.value = true
  try {
    batchResult.value = await batchAuditReplenishments({ ids, action, auditRemark: remark })
    batchResultVisible.value = true
    selectedRepRows.value = []
    await loadReplenishments()
    void pendingTodosStore.refreshOnce()
  } finally {
    repBatchLoading.value = false
  }
}

// 新建补单弹窗
const createDialogVisible = ref(false)
const createSubmitting = ref(false)
const createFormRef = ref<FormInstance>()
const createForm = reactive({
  account: '',
  utrNo: '',
  channelCode: '',
  rechargeOrderNo: '',
  amount: 100,
  proofUrl: ''
})

const createRules: FormRules = {
  account: [{ required: true, message: '请输入会员账号或 ID', trigger: 'blur' }],
  utrNo: [{ required: true, message: '请输入 UTR / 三方支付流水号', trigger: 'blur' }],
  amount: [
    { required: true, message: '请输入补单金额', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) <= 0) {
          callback(new Error('补单金额必须大于 0'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ]
}

function openCreateReplenish(): void {
  createForm.account = ''
  createForm.utrNo = ''
  createForm.channelCode = ''
  createForm.rechargeOrderNo = ''
  createForm.amount = 100
  createForm.proofUrl = ''
  createDialogVisible.value = true
  createFormRef.value?.clearValidate()
}

async function submitCreateReplenish(): Promise<void> {
  if (!createFormRef.value) return
  const valid = await createFormRef.value.validate().catch(() => false)
  if (!valid) return

  createSubmitting.value = true
  try {
    const accountStr = createForm.account.trim()
    const isNumeric = /^\d+$/.test(accountStr)
    await createReplenishment({
      account: accountStr,
      userId: isNumeric ? Number(accountStr) : undefined,
      utrNo: createForm.utrNo.trim(),
      channelCode: createForm.channelCode.trim() || undefined,
      rechargeOrderNo: createForm.rechargeOrderNo.trim() || undefined,
      amount: Number(createForm.amount),
      proofUrl: createForm.proofUrl.trim() || undefined
    })
    ElMessage.success('补单申请已提交')
    createDialogVisible.value = false
    await loadReplenishments()
  } finally {
    createSubmitting.value = false
  }
}

// 审核弹窗
const auditDialogVisible = ref(false)
const auditSubmitting = ref(false)
const auditTarget = ref<OpsReplenishmentRecord | null>(null)
const auditForm = reactive({
  action: 'APPROVE' as 'APPROVE' | 'REJECT',
  remark: ''
})

const auditDialogTitle = computed(() =>
  auditForm.action === 'APPROVE' ? '审核通过补单申请' : '驳回补单申请'
)

function openAuditDialog(row: OpsReplenishmentRecord, action: 'APPROVE' | 'REJECT'): void {
  auditTarget.value = row
  auditForm.action = action
  auditForm.remark = ''
  auditDialogVisible.value = true
}

async function submitAudit(): Promise<void> {
  if (!auditTarget.value) return
  if (auditForm.action === 'REJECT' && !auditForm.remark.trim()) {
    ElMessage.warning('驳回时请填写审核备注原因')
    return
  }
  auditSubmitting.value = true
  try {
    await auditReplenishment(auditTarget.value.id, {
      action: auditForm.action,
      auditRemark: auditForm.remark.trim() || undefined
    })
    ElMessage.success(auditForm.action === 'APPROVE' ? '已审核通过并入账' : '已驳回该补单申请')
    auditDialogVisible.value = false
    await loadReplenishments()
    void pendingTodosStore.refreshOnce()
  } finally {
    auditSubmitting.value = false
  }
}

// ==================== Tab 2: 工单分类与 SLA 配置 ====================
const cfgLoading = ref(false)
const cfgList = ref<OpsWorkOrderConfigRecord[]>([])
const cfgLoadedOnce = ref(false)
const cfgDialogVisible = ref(false)
const cfgSubmitting = ref(false)
const cfgIsEdit = ref(false)
const cfgFormRef = ref<FormInstance>()

const cfgForm = reactive({
  id: undefined as string | number | undefined,
  categoryCode: '',
  categoryName: '',
  slaMinutes: 30,
  autoReply: '',
  sortOrder: 0,
  status: 1
})

const cfgRules: FormRules = {
  categoryCode: [{ required: true, message: '请输入分类编码', trigger: 'blur' }],
  categoryName: [{ required: true, message: '请输入分类名称', trigger: 'blur' }],
  slaMinutes: [{ required: true, message: '请输入 SLA 时限', trigger: 'change' }]
}

async function loadWorkOrderConfigs(): Promise<void> {
  cfgLoading.value = true
  try {
    const res = await fetchWorkOrderConfigs()
    cfgList.value = Array.isArray(res)
      ? res
      : extractPageList(res as PageResult<OpsWorkOrderConfigRecord>)
    cfgLoadedOnce.value = true
  } finally {
    cfgLoading.value = false
  }
}

function openCreateConfig(): void {
  cfgIsEdit.value = false
  cfgForm.id = undefined
  cfgForm.categoryCode = ''
  cfgForm.categoryName = ''
  cfgForm.slaMinutes = 30
  cfgForm.autoReply = ''
  cfgForm.sortOrder = 0
  cfgForm.status = 1
  cfgDialogVisible.value = true
  cfgFormRef.value?.clearValidate()
}

function openEditConfig(row: OpsWorkOrderConfigRecord): void {
  cfgIsEdit.value = true
  cfgForm.id = row.id
  cfgForm.categoryCode = row.categoryCode
  cfgForm.categoryName = row.categoryName
  cfgForm.slaMinutes = row.slaMinutes
  cfgForm.autoReply = row.autoReply
  cfgForm.sortOrder = row.sortOrder
  cfgForm.status = row.status
  cfgDialogVisible.value = true
  cfgFormRef.value?.clearValidate()
}

async function submitConfig(): Promise<void> {
  if (!cfgFormRef.value) return
  const valid = await cfgFormRef.value.validate().catch(() => false)
  if (!valid) return

  cfgSubmitting.value = true
  try {
    await saveWorkOrderConfig({
      id: cfgIsEdit.value ? cfgForm.id : undefined,
      categoryCode: cfgForm.categoryCode.trim(),
      categoryName: cfgForm.categoryName.trim(),
      slaMinutes: Number(cfgForm.slaMinutes),
      autoReply: cfgForm.autoReply.trim(),
      sortOrder: Number(cfgForm.sortOrder),
      status: cfgForm.status
    })
    ElMessage.success(cfgIsEdit.value ? '工单分类配置已更新' : '工单分类配置已新增')
    cfgDialogVisible.value = false
    await loadWorkOrderConfigs()
  } finally {
    cfgSubmitting.value = false
  }
}

async function handleDeleteConfig(row: OpsWorkOrderConfigRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认删除工单分类「${row.categoryName}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消'
    })
    await deleteWorkOrderConfig(row.id)
    ElMessage.success('工单分类已删除')
    await loadWorkOrderConfigs()
  } catch (error) {
    if (error !== 'cancel') {
      return
    }
  }
}

function handleTabChange(name: string | number): void {
  if (name === 'workorder' && !cfgLoadedOnce.value) {
    void loadWorkOrderConfigs()
  }
}

function applyRouteStatus(): boolean {
  const rawStatus = route.query.status
  if (typeof rawStatus === 'string' && rawStatus.trim() !== '') {
    const normalized = rawStatus.trim().toUpperCase()
    repQuery.status = normalized
    repQuery.pageNo = 1
    return true
  }
  return false
}

watch(
  () => route.query.status,
  (val) => {
    if (typeof val === 'string' && val.trim() !== '') {
      repQuery.status = val.trim().toUpperCase()
      repQuery.pageNo = 1
      void loadReplenishments()
    }
  }
)

onMounted(() => {
  applyRouteStatus()
  void loadReplenishments()
})

onActivated(() => {
  if (applyRouteStatus()) {
    void loadReplenishments()
  }
})
</script>

<template>
  <div class="space-y-4">
    <div class="grid grid-cols-1 gap-4 md:grid-cols-3">
      <div class="page-card flex flex-col justify-between">
        <span class="text-xs text-slate-500">待处理补单数</span>
        <span class="mt-2 text-2xl font-bold text-amber-600">{{ summaryState.pendingCount }}</span>
      </div>
      <div class="page-card flex flex-col justify-between">
        <span class="text-xs text-slate-500">累计已补单金额</span>
        <span class="mt-2 text-2xl font-bold text-emerald-600">{{ summaryState.approvedAmount }}</span>
      </div>
      <div class="page-card flex flex-col justify-between">
        <span class="text-xs text-slate-500">今日补单数</span>
        <span class="mt-2 text-2xl font-bold text-indigo-600">{{ summaryState.todayCount }}</span>
      </div>
    </div>

    <div class="page-card">
      <el-tabs v-model="activeTab" @tab-change="handleTabChange">
        <el-tab-pane label="UTR 掉单补单审核" name="replenish">
          <div class="search-bar">
            <el-input
              v-model="repQuery.utrNo"
              placeholder="UTR / 支付流水号"
              clearable
              style="width: 190px"
              @keyup.enter="handleRepSearch"
            />
            <el-input
              v-model="repQuery.account"
              placeholder="会员账号 / ID"
              clearable
              style="width: 150px"
              @keyup.enter="handleRepSearch"
            />
            <el-select
              v-model="repQuery.status"
              placeholder="审核状态"
              clearable
              style="width: 140px"
              @change="handleRepSearch"
            >
              <el-option label="待审核 (PENDING)" value="PENDING" />
              <el-option label="已通过 (APPROVED)" value="APPROVED" />
              <el-option label="已驳回 (REJECTED)" value="REJECTED" />
            </el-select>
            <el-button type="primary" :icon="Search" @click="handleRepSearch">查询</el-button>
            <el-button :icon="Refresh" @click="handleRepReset">重置</el-button>
            <el-button
              v-perm="'ops:replenish:create'"
              type="success"
              :icon="Plus"
              @click="openCreateReplenish"
            >
              新建补单申请
            </el-button>
            <el-button
              v-perm="'ops:replenish:list'"
              :icon="Download"
              :loading="repExporting"
              @click="handleExportRepCsv"
            >
              导出 CSV
            </el-button>
          </div>

          <div
            v-if="selectedRepRows.length > 0"
            class="mb-3 flex flex-wrap items-center gap-2 rounded-lg border border-amber-200 bg-amber-50 px-3 py-2 text-sm dark:border-amber-800/60 dark:bg-amber-950/30"
          >
            <span class="text-slate-700 dark:text-slate-200">
              已选 <strong>{{ selectedRepRows.length }}</strong> 笔补单
            </span>
            <el-button
              v-perm="'ops:replenish:audit'"
              type="success"
              size="small"
              :loading="repBatchLoading"
              @click="handleBatchAuditRep('APPROVE')"
            >
              批量通过
            </el-button>
            <el-button
              v-perm="'ops:replenish:audit'"
              type="danger"
              size="small"
              :loading="repBatchLoading"
              @click="handleBatchAuditRep('REJECT')"
            >
              批量驳回
            </el-button>
          </div>

          <el-table
            v-loading="repLoading"
            :data="repList"
            border
            stripe
            @selection-change="handleRepSelectionChange"
          >
            <el-table-column type="selection" width="46" align="center" />
            <el-table-column label="补单单号" min-width="135">
              <template #default="{ row }">
                <div class="flex items-center gap-1">
                  <span class="truncate" :title="row.replenishNo">{{ row.replenishNo }}</span>
                  <el-button
                    v-if="row.replenishNo"
                    link
                    type="primary"
                    :icon="CopyDocument"
                    @click="copyText(row.replenishNo)"
                  />
                </div>
              </template>
            </el-table-column>
            <el-table-column label="支付流水号" min-width="125">
              <template #default="{ row }">
                <div class="flex items-center gap-1">
                  <span class="truncate" :title="row.utrNo">{{ row.utrNo || '-' }}</span>
                  <el-button
                    v-if="row.utrNo"
                    link
                    type="primary"
                    :icon="CopyDocument"
                    @click="copyText(row.utrNo)"
                  />
                </div>
              </template>
            </el-table-column>
            <el-table-column label="会员账号 / ID" min-width="130">
              <template #default="{ row }">
                <el-button type="primary" link @click="openMemberDrawer(row)">
                  {{ row.username || `会员#${row.userId}` }}
                  <span class="ml-1 text-xs opacity-75">(#{{ row.userId }})</span>
                </el-button>
              </template>
            </el-table-column>
            <el-table-column label="通道" width="95" show-overflow-tooltip>
              <template #default="{ row }">{{ row.channelCode || (row as unknown as { channelName?: string }).channelName || '-' }}</template>
            </el-table-column>
            <el-table-column label="补单金额" width="105" align="right">
              <template #default="{ row }">
                <span class="font-semibold text-emerald-600">{{ formatAmount(row.amount) }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="88" align="center">
              <template #default="{ row }">
                <el-tag :type="repStatusMeta(row.status).type" size="small">
                  {{ repStatusMeta(row.status).text }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="submitBy" label="提交人" width="85" show-overflow-tooltip />
            <el-table-column prop="auditRemark" label="审核备注" min-width="100" show-overflow-tooltip>
              <template #default="{ row }">{{ row.auditRemark || '-' }}</template>
            </el-table-column>
            <el-table-column label="申请时间" width="150">
              <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
            </el-table-column>
            <el-table-column label="操作" width="125" align="center" fixed="right">
              <template #default="{ row }">
                <template v-if="isPendingStatus(row.status)">
                  <el-button
                    v-perm="'ops:replenish:audit'"
                    type="success"
                    link
                    :icon="Check"
                    @click="openAuditDialog(row, 'APPROVE')"
                  >
                    通过
                  </el-button>
                  <el-button
                    v-perm="'ops:replenish:audit'"
                    type="danger"
                    link
                    :icon="Close"
                    @click="openAuditDialog(row, 'REJECT')"
                  >
                    驳回
                  </el-button>
                </template>
                <span v-else class="text-xs text-slate-400">已处理</span>
              </template>
            </el-table-column>
          </el-table>

          <div class="pagination-bar">
            <el-pagination
              v-model:current-page="repQuery.pageNo"
              v-model:page-size="repQuery.pageSize"
              :total="repTotal"
              :page-sizes="[15, 30, 50]"
              layout="total, sizes, prev, pager, next"
              @current-change="loadReplenishments"
              @size-change="handleRepSearch"
            />
          </div>
        </el-tab-pane>

        <el-tab-pane label="工单分类与 SLA 配置" name="workorder">
          <div class="search-bar">
            <el-button
              v-perm="'ops:workordercfg:save'"
              type="primary"
              :icon="Plus"
              @click="openCreateConfig"
            >
              新增工单分类
            </el-button>
            <el-button :icon="Refresh" @click="loadWorkOrderConfigs">刷新</el-button>
          </div>

          <el-table v-loading="cfgLoading" :data="cfgList" border stripe>
            <el-table-column prop="categoryCode" label="分类编码" width="150" />
            <el-table-column prop="categoryName" label="分类名称" min-width="150" />
            <el-table-column label="SLA 响应时限" width="130" align="center">
              <template #default="{ row }">{{ row.slaMinutes }} 分钟</template>
            </el-table-column>
            <el-table-column prop="autoReply" label="自动回复话术" min-width="260" show-overflow-tooltip />
            <el-table-column prop="sortOrder" label="排序" width="80" align="center" />
            <el-table-column label="状态" width="90" align="center">
              <template #default="{ row }">
                <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
                  {{ row.status === 1 ? '启用' : '停用' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="140" fixed="right" align="center">
              <template #default="{ row }">
                <el-button
                  v-perm="'ops:workordercfg:save'"
                  type="primary"
                  link
                  :icon="Edit"
                  @click="openEditConfig(row)"
                >
                  编辑
                </el-button>
                <el-button
                  v-perm="'ops:workordercfg:save'"
                  type="danger"
                  link
                  :icon="Delete"
                  @click="handleDeleteConfig(row)"
                >
                  删除
                </el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <el-dialog v-model="createDialogVisible" title="新建 UTR 掉单补单申请" width="520px" destroy-on-close>
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-width="115px">
        <el-form-item label="会员账号 / ID" prop="account">
          <el-input v-model="createForm.account" placeholder="请输入会员账号或会员 ID" />
        </el-form-item>
        <el-form-item label="UTR 流水号" prop="utrNo">
          <el-input v-model="createForm.utrNo" placeholder="请输入 UTR / 三方支付流水号" />
        </el-form-item>
        <el-form-item label="补单金额" prop="amount">
          <el-input-number v-model="createForm.amount" :min="0.01" :precision="2" style="width: 100%" />
        </el-form-item>
        <el-form-item label="支付通道编码">
          <el-input v-model="createForm.channelCode" placeholder="可选，如 UPI_PAY" />
        </el-form-item>
        <el-form-item label="关联充值单号">
          <el-input v-model="createForm.rechargeOrderNo" placeholder="可选" />
        </el-form-item>
        <el-form-item label="凭证截图 URL">
          <el-input v-model="createForm.proofUrl" placeholder="可选，输入凭证图片地址" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="createSubmitting" @click="submitCreateReplenish">
          提交申请
        </el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="auditDialogVisible" :title="auditDialogTitle" width="460px" destroy-on-close>
      <el-form label-width="90px">
        <el-form-item label="补单单号">
          <span>{{ auditTarget?.replenishNo }}</span>
        </el-form-item>
        <el-form-item label="补单金额">
          <span class="font-semibold text-emerald-600">{{ formatAmount(auditTarget?.amount) }}</span>
        </el-form-item>
        <el-form-item label="审核备注">
          <el-input
            v-model="auditForm.remark"
            type="textarea"
            :rows="3"
            :placeholder="auditForm.action === 'REJECT' ? '请填写驳回原因（必填）' : '可选，填写核实备注'"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="auditDialogVisible = false">取消</el-button>
        <el-button
          :type="auditForm.action === 'APPROVE' ? 'success' : 'danger'"
          :loading="auditSubmitting"
          @click="submitAudit"
        >
          确认{{ auditForm.action === 'APPROVE' ? '通过' : '驳回' }}
        </el-button>
      </template>
    </el-dialog>

    <el-dialog
      v-model="cfgDialogVisible"
      :title="cfgIsEdit ? '编辑工单分类与 SLA' : '新增工单分类与 SLA'"
      width="540px"
      destroy-on-close
    >
      <el-form ref="cfgFormRef" :model="cfgForm" :rules="cfgRules" label-width="115px">
        <el-form-item label="分类编码" prop="categoryCode">
          <el-input v-model="cfgForm.categoryCode" :disabled="cfgIsEdit" placeholder="如 RECHARGE_UTR" />
        </el-form-item>
        <el-form-item label="分类名称" prop="categoryName">
          <el-input v-model="cfgForm.categoryName" placeholder="如 充值掉单/UTR核实" />
        </el-form-item>
        <el-form-item label="SLA 时限(分钟)" prop="slaMinutes">
          <el-input-number v-model="cfgForm.slaMinutes" :min="1" :max="1440" style="width: 180px" />
        </el-form-item>
        <el-form-item label="自动回复话术">
          <el-input
            v-model="cfgForm.autoReply"
            type="textarea"
            :rows="3"
            placeholder="玩家提交该类工单后自动回复的安抚话术"
          />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="cfgForm.sortOrder" :min="0" style="width: 180px" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="cfgForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="cfgDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="cfgSubmitting" @click="submitConfig">保存</el-button>
      </template>
    </el-dialog>
    <MemberQuickDrawer
      v-model="memberDrawerVisible"
      :user-id="drawerUserId"
      :account="drawerAccount"
    />

    <BatchResultDialog
      v-model="batchResultVisible"
      title="补单批量审核结果"
      :result="batchResult"
    />
  </div>
</template>
