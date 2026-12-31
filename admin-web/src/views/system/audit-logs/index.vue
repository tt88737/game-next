<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  Document,
  Download,
  Lock,
  Refresh,
  RefreshLeft,
  Search,
  View
} from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { fetchAdminProfile } from '@/api/auth'
import { fetchAuditLogDiff, fetchSystemAuditLogs, rollbackAuditLog } from '@/api/system'
import { useAuthStore } from '@/stores/auth'
import type {
  AdminProfileRecord,
  AuditDiffField,
  SysAuditLogDiffVO,
  SysAuditLogRecord
} from '@/types/api'
import { downloadCsvWithAuth } from '@/utils/download'
import { extractPageList, formatDateTime } from '@/utils/format'

const router = useRouter()
const authStore = useAuthStore()

const loading = ref(false)
const exporting = ref(false)
const tableData = ref<SysAuditLogRecord[]>([])
const total = ref(0)
const adminProfile = ref<AdminProfileRecord | null>(null)

const isSuperAdmin = computed(() => {
  const roleCodes = adminProfile.value?.roleCodes ?? authStore.userInfo?.roles ?? []
  return roleCodes.includes('SUPER_ADMIN')
})

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  operatorName: '',
  module: '',
  status: '' as number | '',
  targetType: '',
  hasSnapshot: '' as boolean | ''
})

const moduleOptions = [
  { label: '系统管理', value: '系统管理' },
  { label: '认证中心', value: '认证中心' },
  { label: '财务管理', value: '财务管理' },
  { label: '游戏管理', value: '游戏管理' },
  { label: '活动管理', value: '活动管理' }
]

const statusOptions = [
  { label: '全部状态', value: '' },
  { label: '成功', value: 1 },
  { label: '失败', value: 0 }
]

const targetTypeOptions = [
  { label: '站点白标配置 (SITE_CONFIG)', value: 'SITE_CONFIG' },
  { label: '系统参数 (SYS_CONFIG)', value: 'SYS_CONFIG' },
  { label: '彩票玩法赔率 (GAME_PLAY_ODDS)', value: 'GAME_PLAY_ODDS' },
  { label: '支付通道与熔断 (PAY_CHANNEL)', value: 'PAY_CHANNEL' },
  { label: '首损返现活动 (ACTIVITY_FIRST_LOSS)', value: 'ACTIVITY_FIRST_LOSS' }
]

const snapshotFilterOptions = [
  { label: '全部快照', value: '' },
  { label: '仅含快照', value: true },
  { label: '无快照', value: false }
]

const detailVisible = ref(false)
const currentRecord = ref<SysAuditLogRecord | null>(null)

const diffVisible = ref(false)
const diffLoading = ref(false)
const diffTargetRow = ref<SysAuditLogRecord | null>(null)
const diffData = ref<SysAuditLogDiffVO | null>(null)
const showUnchangedFields = ref(false)

const rollbackVisible = ref(false)
const rollbackSubmitting = ref(false)
const rollbackForm = reactive({
  reason: '',
  totpCode: ''
})

const requireTotpForRollback = computed(() => {
  return Boolean(adminProfile.value?.require2faHighRisk)
})

const shouldShowTotpInput = computed(() => {
  return Boolean(adminProfile.value?.require2faHighRisk || adminProfile.value?.totpEnabled)
})

const needBindTotpBeforeRollback = computed(() => {
  return Boolean(adminProfile.value?.require2faHighRisk && !adminProfile.value?.totpEnabled)
})

const formattedParams = computed(() => {
  const raw = currentRecord.value?.requestParams
  if (!raw) return '无请求参数'
  try {
    const parsed: unknown = JSON.parse(raw)
    return JSON.stringify(parsed, null, 2)
  } catch {
    return raw
  }
})

function isMaskedPlaceholder(value: unknown): boolean {
  if (typeof value !== 'string') return false
  const trimmed = value.trim()
  return trimmed === '***' || trimmed.includes('****')
}

function formatDiffValue(value: unknown): string {
  if (value === undefined) return '（不存在）'
  if (value === null) return 'null'
  if (typeof value === 'string') return value
  try {
    return JSON.stringify(value)
  } catch {
    return String(value)
  }
}

function flattenJsonObject(
  input: unknown,
  prefix = '',
  out: Record<string, unknown> = {}
): Record<string, unknown> {
  if (input === null || input === undefined) {
    if (prefix) out[prefix] = input
    return out
  }
  if (Array.isArray(input)) {
    if (prefix) out[prefix] = input
    return out
  }
  if (typeof input === 'object') {
    const obj = input as Record<string, unknown>
    const keys = Object.keys(obj)
    if (keys.length === 0 && prefix) {
      out[prefix] = {}
      return out
    }
    for (const key of keys) {
      const nextKey = prefix ? `${prefix}.${key}` : key
      flattenJsonObject(obj[key], nextKey, out)
    }
    return out
  }
  if (prefix) {
    out[prefix] = input
  }
  return out
}

function safeParseJson(raw?: string | null): unknown {
  if (!raw) return null
  try {
    return JSON.parse(raw)
  } catch {
    return raw
  }
}

interface NormalizedDiffRow {
  field: string
  beforeText: string
  afterText: string
  changeType: 'ADDED' | 'REMOVED' | 'MODIFIED' | 'UNCHANGED'
  masked: boolean
}

const preservedSecretKeys = computed<string[]>(() => {
  const keys = diffData.value?.preservedSecretKeys ?? diffData.value?.preservedSecretFields ?? []
  return Array.isArray(keys) ? keys : []
})

const normalizedDiffRows = computed<NormalizedDiffRow[]>(() => {
  const data = diffData.value
  if (!data) return []

  const secretSet = new Set(preservedSecretKeys.value)
  const rawList: AuditDiffField[] = Array.isArray(data.diffs)
    ? data.diffs
    : Array.isArray(data.fields)
      ? data.fields
      : []

  let rows: NormalizedDiffRow[] = []

  if (rawList.length > 0) {
    rows = rawList.map((item) => {
      const field = item.field || item.path || '-'
      const beforeVal = item.beforeValue !== undefined ? item.beforeValue : item.before
      const afterVal = item.afterValue !== undefined ? item.afterValue : item.after
      const beforeText = formatDiffValue(beforeVal)
      const afterText = formatDiffValue(afterVal)
      const masked = Boolean(
        item.maskedSecret ||
          item.masked ||
          item.isSecret ||
          secretSet.has(field) ||
          isMaskedPlaceholder(beforeVal) ||
          isMaskedPlaceholder(afterVal)
      )
      let changeType: NormalizedDiffRow['changeType'] = 'MODIFIED'
      const rawType = (item.changeType || '').toUpperCase()
      if (rawType === 'ADDED' || rawType === 'REMOVED' || rawType === 'MODIFIED' || rawType === 'UNCHANGED') {
        changeType = rawType
      } else if (beforeVal === undefined && afterVal !== undefined) {
        changeType = 'ADDED'
      } else if (beforeVal !== undefined && afterVal === undefined) {
        changeType = 'REMOVED'
      } else if (beforeText === afterText) {
        changeType = 'UNCHANGED'
      }
      return { field, beforeText, afterText, changeType, masked }
    })
  } else if (data.beforeJson || data.afterJson) {
    const beforeMap = flattenJsonObject(safeParseJson(data.beforeJson))
    const afterMap = flattenJsonObject(safeParseJson(data.afterJson))
    const allKeys = Array.from(new Set([...Object.keys(beforeMap), ...Object.keys(afterMap)])).sort()
    rows = allKeys.map((field) => {
      const hasBefore = Object.prototype.hasOwnProperty.call(beforeMap, field)
      const hasAfter = Object.prototype.hasOwnProperty.call(afterMap, field)
      const beforeVal = hasBefore ? beforeMap[field] : undefined
      const afterVal = hasAfter ? afterMap[field] : undefined
      const beforeText = formatDiffValue(beforeVal)
      const afterText = formatDiffValue(afterVal)
      const masked = Boolean(
        secretSet.has(field) || isMaskedPlaceholder(beforeVal) || isMaskedPlaceholder(afterVal)
      )
      let changeType: NormalizedDiffRow['changeType'] = 'UNCHANGED'
      if (!hasBefore && hasAfter) {
        changeType = 'ADDED'
      } else if (hasBefore && !hasAfter) {
        changeType = 'REMOVED'
      } else if (beforeText !== afterText) {
        changeType = 'MODIFIED'
      }
      return { field, beforeText, afterText, changeType, masked }
    })
  }

  if (showUnchangedFields.value) {
    return rows
  }
  const changed = rows.filter((r) => r.changeType !== 'UNCHANGED' || r.masked)
  return changed.length > 0 ? changed : rows
})

function methodTagType(method?: string | null): 'info' | 'success' | 'warning' | 'danger' | 'primary' {
  switch ((method || '').toUpperCase()) {
    case 'POST':
      return 'success'
    case 'PUT':
    case 'PATCH':
      return 'warning'
    case 'DELETE':
      return 'danger'
    case 'GET':
      return 'primary'
    default:
      return 'info'
  }
}

function diffChangeTagType(changeType: NormalizedDiffRow['changeType']): 'success' | 'danger' | 'warning' | 'info' {
  switch (changeType) {
    case 'ADDED':
      return 'success'
    case 'REMOVED':
      return 'danger'
    case 'MODIFIED':
      return 'warning'
    default:
      return 'info'
  }
}

function diffChangeLabel(changeType: NormalizedDiffRow['changeType']): string {
  switch (changeType) {
    case 'ADDED':
      return '新增'
    case 'REMOVED':
      return '移除'
    case 'MODIFIED':
      return '变更'
    default:
      return '未变'
  }
}

function diffRowClassName({ row }: { row: NormalizedDiffRow }): string {
  if (row.masked) return 'diff-row-masked'
  if (row.changeType === 'ADDED') return 'diff-row-added'
  if (row.changeType === 'REMOVED') return 'diff-row-removed'
  if (row.changeType === 'MODIFIED') return 'diff-row-modified'
  return ''
}

function targetTypeLabel(type?: string | null): string {
  if (!type) return '-'
  const found = targetTypeOptions.find((item) => item.value === type)
  return found ? found.value : type
}

async function loadAdminProfile(): Promise<void> {
  try {
    adminProfile.value = await fetchAdminProfile()
  } catch {
    adminProfile.value = null
  }
}

async function loadAuditLogs(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchSystemAuditLogs({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      operatorName: query.operatorName.trim() || undefined,
      module: query.module.trim() || undefined,
      status: query.status === '' ? undefined : query.status,
      targetType: query.targetType.trim() || undefined,
      hasSnapshot: query.hasSnapshot === '' ? undefined : query.hasSnapshot
    })
    if (Array.isArray(res)) {
      tableData.value = res
      total.value = res.length
    } else {
      tableData.value = extractPageList(res)
      total.value = res.total ?? tableData.value.length
    }
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadAuditLogs()
}

function handleReset(): void {
  query.operatorName = ''
  query.module = ''
  query.status = ''
  query.targetType = ''
  query.hasSnapshot = ''
  query.pageNo = 1
  void loadAuditLogs()
}

function handleSizeChange(): void {
  query.pageNo = 1
  void loadAuditLogs()
}

async function handleExportCsv(): Promise<void> {
  exporting.value = true
  try {
    await downloadCsvWithAuth(
      '/admin/system/audit-logs/export',
      {
        operatorName: query.operatorName.trim() || undefined,
        module: query.module.trim() || undefined,
        status: query.status === '' ? undefined : query.status,
        targetType: query.targetType.trim() || undefined,
        hasSnapshot: query.hasSnapshot === '' ? undefined : query.hasSnapshot
      },
      'audit-logs.csv'
    )
  } finally {
    exporting.value = false
  }
}

function openDetailDialog(row: SysAuditLogRecord): void {
  currentRecord.value = row
  detailVisible.value = true
}

async function openDiffDialog(row: SysAuditLogRecord): Promise<void> {
  diffTargetRow.value = row
  diffData.value = null
  showUnchangedFields.value = false
  diffVisible.value = true
  diffLoading.value = true
  try {
    diffData.value = await fetchAuditLogDiff(row.id)
  } catch {
    diffVisible.value = false
  } finally {
    diffLoading.value = false
  }
}

function openRollbackDialog(): void {
  if (!diffTargetRow.value || !diffData.value?.canRollback) {
    return
  }
  rollbackForm.reason = ''
  rollbackForm.totpCode = ''
  rollbackVisible.value = true
}

async function submitRollback(): Promise<void> {
  const row = diffTargetRow.value
  if (!row) return

  const reason = rollbackForm.reason.trim()
  if (!reason) {
    ElMessage.warning('请输入回滚原因')
    return
  }
  const totpCode = rollbackForm.totpCode.trim()
  if (needBindTotpBeforeRollback.value) {
    ElMessage.error('当前已开启高危操作强制 2FA，请先前往个人中心绑定并启用 Google 二步验证')
    return
  }
  if ((requireTotpForRollback.value || (totpCode.length > 0)) && !/^\d{6}$/.test(totpCode)) {
    ElMessage.warning('请输入正确的 6 位数字 Google 动态验证码')
    return
  }

  rollbackSubmitting.value = true
  try {
    const res = await rollbackAuditLog(row.id, {
      confirm: true,
      reason,
      totpCode: totpCode || undefined
    })
    rollbackVisible.value = false
    diffVisible.value = false

    const preserved = Array.isArray(res?.preservedSecretFields) ? res.preservedSecretFields : []
    if (preserved.length > 0) {
      await ElMessageBox.alert(
        `回滚成功！新审计日志 ID：${res?.newAuditLogId ?? res?.auditLogId ?? '-'}。\n为防止覆盖真实密钥，以下脱敏保护字段已保留数据库现值：\n${preserved.join('、')}`,
        '回滚完成（已保护敏感密钥字段）',
        { type: 'success', confirmButtonText: '知道了' }
      )
    } else {
      ElMessage.success(
        `配置已成功回滚至操作前快照${res?.newAuditLogId ? `（新审计记录 #${res.newAuditLogId}）` : ''}`
      )
    }
    await loadAuditLogs()
  } finally {
    rollbackSubmitting.value = false
  }
}

onMounted(() => {
  void loadAdminProfile()
  void loadAuditLogs()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.operatorName"
        placeholder="操作人账号"
        clearable
        style="width: 170px"
        @keyup.enter="handleSearch"
      />
      <el-select
        v-model="query.module"
        placeholder="操作模块"
        clearable
        filterable
        allow-create
        default-first-option
        style="width: 150px"
      >
        <el-option
          v-for="item in moduleOptions"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-select
        v-model="query.targetType"
        placeholder="目标类型"
        clearable
        filterable
        allow-create
        default-first-option
        style="width: 220px"
      >
        <el-option
          v-for="item in targetTypeOptions"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-select v-model="query.hasSnapshot" placeholder="配置快照" style="width: 130px">
        <el-option
          v-for="item in snapshotFilterOptions"
          :key="String(item.value)"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-select v-model="query.status" placeholder="执行状态" style="width: 120px">
        <el-option
          v-for="item in statusOptions"
          :key="String(item.value)"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button :icon="Download" :loading="exporting" @click="handleExportCsv">
        导出 CSV
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="id" label="ID" width="75" />
      <el-table-column label="操作时间" width="165">
        <template #default="{ row }">
          {{ formatDateTime(row.createTime) }}
        </template>
      </el-table-column>
      <el-table-column label="操作人" min-width="105" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.operatorName || (row.operatorId ? `#${row.operatorId}` : '-') }}
        </template>
      </el-table-column>
      <el-table-column label="模块" width="105">
        <template #default="{ row }">
          <el-tag size="small" type="info">{{ row.module || '-' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="action" label="动作" min-width="135" show-overflow-tooltip />
      <el-table-column label="快照 / 回滚标识" min-width="195">
        <template #default="{ row }">
          <div class="flex flex-wrap items-center gap-1">
            <el-tag v-if="row.hasSnapshot" size="small" type="warning" effect="dark">
              <el-icon class="mr-0.5"><Document /></el-icon>
              快照
            </el-tag>
            <el-tag v-if="row.targetType" size="small" effect="plain">
              {{ targetTypeLabel(row.targetType) }}
            </el-tag>
            <el-tag v-if="row.rollbackOfId" size="small" type="danger" effect="plain">
              回滚自 #{{ row.rollbackOfId }}
            </el-tag>
            <span v-if="!row.hasSnapshot && !row.targetType && !row.rollbackOfId" class="text-slate-400">
              -
            </span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="请求方式与路径" min-width="210" show-overflow-tooltip>
        <template #default="{ row }">
          <div class="request-cell">
            <el-tag
              v-if="row.requestMethod"
              size="small"
              :type="methodTagType(row.requestMethod)"
              effect="plain"
            >
              {{ row.requestMethod }}
            </el-tag>
            <span class="request-uri">{{ row.requestUri || '-' }}</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column prop="clientIp" label="IP" width="130" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.clientIp || '-' }}
        </template>
      </el-table-column>
      <el-table-column label="耗时" width="85" align="right">
        <template #default="{ row }">
          <span class="tabular-nums">
            {{ row.costMs !== null && row.costMs !== undefined ? `${row.costMs} ms` : '-' }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="75" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
            {{ row.status === 1 ? '成功' : '失败' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="175" fixed="right" align="center">
        <template #default="{ row }">
          <div class="flex items-center justify-center gap-1">
            <el-button
              v-if="row.hasSnapshot && isSuperAdmin"
              type="warning"
              link
              :icon="RefreshLeft"
              @click="openDiffDialog(row)"
            >
              查看 Diff / 回滚
            </el-button>
            <el-button type="primary" link :icon="View" @click="openDetailDialog(row)">
              详情
            </el-button>
          </div>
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
        @current-change="loadAuditLogs"
        @size-change="handleSizeChange"
      />
    </div>

    <!-- 操作日志详情弹窗 -->
    <el-dialog v-model="detailVisible" title="操作日志详情" width="680px" destroy-on-close>
      <template v-if="currentRecord">
        <el-descriptions :column="2" border size="small" class="detail-descriptions">
          <el-descriptions-item label="日志 ID">{{ currentRecord.id }}</el-descriptions-item>
          <el-descriptions-item label="操作时间">
            {{ formatDateTime(currentRecord.createTime) }}
          </el-descriptions-item>
          <el-descriptions-item label="操作人">
            {{
              currentRecord.operatorName ||
              (currentRecord.operatorId ? `#${currentRecord.operatorId}` : '-')
            }}
          </el-descriptions-item>
          <el-descriptions-item label="执行状态">
            <el-tag :type="currentRecord.status === 1 ? 'success' : 'danger'" size="small">
              {{ currentRecord.status === 1 ? '成功' : '失败' }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="操作模块">{{ currentRecord.module || '-' }}</el-descriptions-item>
          <el-descriptions-item label="操作动作">{{ currentRecord.action || '-' }}</el-descriptions-item>
          <el-descriptions-item label="目标类型">
            {{ currentRecord.targetType || '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="目标 ID">
            {{ currentRecord.targetId || '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="回滚来源 ID">
            {{ currentRecord.rollbackOfId ? `#${currentRecord.rollbackOfId}` : '-' }}
          </el-descriptions-item>
          <el-descriptions-item label="耗时">
            {{
              currentRecord.costMs !== null && currentRecord.costMs !== undefined
                ? `${currentRecord.costMs} ms`
                : '-'
            }}
          </el-descriptions-item>
          <el-descriptions-item label="客户端 IP">{{ currentRecord.clientIp || '-' }}</el-descriptions-item>
          <el-descriptions-item label="请求方式与路径">
            {{
              [currentRecord.requestMethod, currentRecord.requestUri].filter(Boolean).join(' ') || '-'
            }}
          </el-descriptions-item>
        </el-descriptions>

        <div class="detail-section">
          <div class="detail-section-title">请求参数（已脱敏）</div>
          <pre class="code-block">{{ formattedParams }}</pre>
        </div>

        <div v-if="currentRecord.errorMsg" class="detail-section">
          <div class="detail-section-title detail-error-title">异常信息</div>
          <pre class="code-block code-block-error">{{ currentRecord.errorMsg }}</pre>
        </div>
      </template>
      <template #footer>
        <el-button @click="detailVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 快照 Diff 与超管一键回滚弹窗 -->
    <el-dialog
      v-model="diffVisible"
      title="配置快照 Diff 对比与回滚"
      width="920px"
      destroy-on-close
    >
      <div v-loading="diffLoading" class="min-h-[200px]">
        <template v-if="diffData">
          <el-descriptions :column="3" border size="small" class="mb-3">
            <el-descriptions-item label="审计记录 ID">
              #{{ diffData.auditLogId ?? diffData.id ?? diffTargetRow?.id }}
            </el-descriptions-item>
            <el-descriptions-item label="目标类型">
              {{ diffData.targetType || diffTargetRow?.targetType || '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="目标 ID">
              {{ diffData.targetId || diffTargetRow?.targetId || '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="操作人">
              {{ diffData.operatorName || diffTargetRow?.operatorName || '-' }}
            </el-descriptions-item>
            <el-descriptions-item label="操作时间">
              {{ formatDateTime(diffData.createTime || diffTargetRow?.createTime) }}
            </el-descriptions-item>
            <el-descriptions-item label="回滚资格">
              <el-tag :type="diffData.canRollback ? 'success' : 'info'" size="small">
                {{ diffData.canRollback ? '支持一键回滚' : '不可回滚' }}
              </el-tag>
            </el-descriptions-item>
          </el-descriptions>

          <el-alert
            v-if="diffData.cannotRollbackReason && !diffData.canRollback"
            type="info"
            :closable="false"
            show-icon
            :title="`不可回滚原因：${diffData.cannotRollbackReason}`"
            class="mb-3"
          />

          <el-alert
            v-if="preservedSecretKeys.length > 0"
            type="warning"
            :closable="false"
            show-icon
            class="mb-3"
            :title="`已脱敏保护字段（回滚时将保留数据库当前真实密钥，绝不覆盖）：${preservedSecretKeys.join('、')}`"
          />

          <div class="mb-2 flex items-center justify-between">
            <span class="text-sm font-semibold text-slate-800 dark:text-slate-100">
              字段级变更对照表
            </span>
            <el-switch
              v-model="showUnchangedFields"
              active-text="显示未变更字段"
              inactive-text="仅看变更"
              size="small"
            />
          </div>

          <el-table
            :data="normalizedDiffRows"
            border
            max-height="380"
            :row-class-name="diffRowClassName"
            empty-text="快照前后无差异字段"
          >
            <el-table-column prop="field" label="字段名" min-width="190">
              <template #default="{ row }">
                <div class="flex items-center gap-1.5">
                  <span class="font-mono text-xs font-medium">{{ row.field }}</span>
                  <el-tooltip
                    v-if="row.masked"
                    content="已脱敏保护字段：回滚时跳过覆盖，保留现值"
                    placement="top"
                  >
                    <el-tag type="warning" size="small" effect="plain">
                      <el-icon class="mr-0.5"><Lock /></el-icon>
                      脱敏保护
                    </el-tag>
                  </el-tooltip>
                </div>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="76" align="center">
              <template #default="{ row }">
                <el-tag :type="diffChangeTagType(row.changeType)" size="small">
                  {{ diffChangeLabel(row.changeType) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="变更前（回滚目标值）" min-width="220">
              <template #default="{ row }">
                <div class="diff-cell font-mono text-xs">{{ row.beforeText }}</div>
              </template>
            </el-table-column>
            <el-table-column label="变更后（该次操作值）" min-width="220">
              <template #default="{ row }">
                <div class="diff-cell font-mono text-xs">{{ row.afterText }}</div>
              </template>
            </el-table-column>
          </el-table>
        </template>
      </div>
      <template #footer>
        <el-button @click="diffVisible = false">关闭</el-button>
        <el-button
          v-if="isSuperAdmin"
          type="danger"
          :icon="RefreshLeft"
          :disabled="diffLoading || !diffData?.canRollback"
          @click="openRollbackDialog"
        >
          一键回滚至变更前
        </el-button>
      </template>
    </el-dialog>

    <!-- 回滚二次确认弹窗 -->
    <el-dialog
      v-model="rollbackVisible"
      title="确认执行高危配置一键回滚"
      width="480px"
      destroy-on-close
    >
      <el-alert
        type="warning"
        :closable="false"
        show-icon
        class="mb-4"
        title="回滚将把目标配置恢复为本次操作前的脱敏快照（敏感密钥字段保持现值），并生成一条新的回滚审计记录。"
      />

      <el-alert
        v-if="needBindTotpBeforeRollback"
        type="error"
        :closable="false"
        show-icon
        class="mb-4"
      >
        <template #title>
          系统已强制要求高危操作校验 2FA，您尚未绑定或启用 Google 二步验证。
          <el-button
            type="danger"
            link
            @click="router.push('/profile#totp')"
          >
            前往绑定 2FA
          </el-button>
        </template>
      </el-alert>

      <el-form label-width="110px" @submit.prevent="submitRollback">
        <el-form-item label="回滚原因" required>
          <el-input
            v-model="rollbackForm.reason"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="请填写本次配置回滚的业务原因"
          />
        </el-form-item>
        <el-form-item
          v-if="shouldShowTotpInput"
          label="6 位动态码"
          :required="requireTotpForRollback"
        >
          <el-input
            v-model="rollbackForm.totpCode"
            maxlength="6"
            placeholder="请输入 Google Authenticator 6 位动态码"
            clearable
            @input="rollbackForm.totpCode = rollbackForm.totpCode.replace(/\D/g, '')"
          />
          <div class="mt-1 text-xs text-slate-400">
            {{
              requireTotpForRollback
                ? '系统已开启高危操作强制 2FA，必填 6 位动态码'
                : '您的账号已启用 2FA，如服务端校验则需填写'
            }}
          </div>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="rollbackVisible = false">取消</el-button>
        <el-button
          type="danger"
          :loading="rollbackSubmitting"
          :disabled="needBindTotpBeforeRollback"
          @click="submitRollback"
        >
          确认回滚
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.request-cell {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  max-width: 100%;
}

.request-uri {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12px;
}

.tabular-nums {
  font-variant-numeric: tabular-nums;
}

.detail-descriptions {
  margin-bottom: 16px;
}

.detail-section {
  margin-top: 14px;
}

.detail-section-title {
  margin-bottom: 8px;
  font-size: 13px;
  font-weight: 600;
  color: var(--el-text-color-primary);
}

.detail-error-title {
  color: var(--el-color-danger);
}

.code-block {
  margin: 0;
  padding: 12px 14px;
  max-height: 280px;
  overflow: auto;
  border-radius: 8px;
  border: 1px solid #e2e8f0;
  background-color: #f8fafc;
  color: #0f172a;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-size: 12px;
  line-height: 1.55;
  white-space: pre-wrap;
  word-break: break-all;
}

.code-block-error {
  border-color: #fecaca;
  background-color: #fef2f2;
  color: #b91c1c;
}

.diff-cell {
  word-break: break-all;
  white-space: pre-wrap;
  line-height: 1.45;
}

:deep(.diff-row-added) {
  background-color: #f0fdf4 !important;
}

:deep(.diff-row-removed) {
  background-color: #fef2f2 !important;
}

:deep(.diff-row-modified) {
  background-color: #fffbeb !important;
}

:deep(.diff-row-masked) {
  background-color: #fefce8 !important;
}

:global(html.dark) .code-block {
  border-color: #1f2937;
  background-color: #0f172a;
  color: #e2e8f0;
}

:global(html.dark) .code-block-error {
  border-color: #7f1d1d;
  background-color: rgba(127, 29, 29, 0.25);
  color: #fca5a5;
}
</style>
