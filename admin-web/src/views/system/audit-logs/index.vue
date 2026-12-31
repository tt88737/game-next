<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Download, Refresh, Search, View } from '@element-plus/icons-vue'
import { fetchSystemAuditLogs } from '@/api/system'
import type { SysAuditLogRecord } from '@/types/api'
import { downloadCsvWithAuth } from '@/utils/download'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const exporting = ref(false)
const tableData = ref<SysAuditLogRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  operatorName: '',
  module: '',
  status: '' as number | ''
})

const moduleOptions = [
  { label: '系统管理', value: '系统管理' },
  { label: '认证中心', value: '认证中心' },
  { label: '财务管理', value: '财务管理' }
]

const statusOptions = [
  { label: '全部状态', value: '' },
  { label: '成功', value: 1 },
  { label: '失败', value: 0 }
]

const detailVisible = ref(false)
const currentRecord = ref<SysAuditLogRecord | null>(null)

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

async function loadAuditLogs(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchSystemAuditLogs({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      operatorName: query.operatorName.trim() || undefined,
      module: query.module.trim() || undefined,
      status: query.status === '' ? undefined : query.status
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
        status: query.status === '' ? undefined : query.status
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

onMounted(() => {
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
        style="width: 200px"
        @keyup.enter="handleSearch"
      />
      <el-select
        v-model="query.module"
        placeholder="操作模块"
        clearable
        filterable
        allow-create
        default-first-option
        style="width: 180px"
      >
        <el-option
          v-for="item in moduleOptions"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-select v-model="query.status" placeholder="执行状态" style="width: 140px">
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
      <el-table-column label="操作人" min-width="110" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.operatorName || (row.operatorId ? `#${row.operatorId}` : '-') }}
        </template>
      </el-table-column>
      <el-table-column label="模块" width="110">
        <template #default="{ row }">
          <el-tag size="small" type="info">{{ row.module || '-' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="action" label="动作" min-width="130" show-overflow-tooltip />
      <el-table-column label="请求方式与路径" min-width="220" show-overflow-tooltip>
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
      <el-table-column prop="clientIp" label="IP" width="135" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.clientIp || '-' }}
        </template>
      </el-table-column>
      <el-table-column label="耗时" width="90" align="right">
        <template #default="{ row }">
          <span class="tabular-nums">
            {{ row.costMs !== null && row.costMs !== undefined ? `${row.costMs} ms` : '-' }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="85" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'danger'" size="small">
            {{ row.status === 1 ? '成功' : '失败' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="85" fixed="right" align="center">
        <template #default="{ row }">
          <el-button type="primary" link :icon="View" @click="openDetailDialog(row)">
            详情
          </el-button>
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
          <el-descriptions-item label="目标 ID">
            {{ currentRecord.targetId || '-' }}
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
