<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import { Check, Close, Picture, Refresh, Search, View } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { auditKycSubmission, fetchKycSubmissions } from '@/api/member'
import { useAuthStore } from '@/stores/auth'
import type { KycSubmissionRecord } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'
import { getAccessToken } from '@/utils/token'

const authStore = useAuthStore()
const canAudit = computed(() => authStore.hasPermission('member:kyc:audit'))

const loading = ref(false)
const tableData = ref<KycSubmissionRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  status: 'PENDING',
  keyword: '',
  userId: ''
})

const statusOptions = [
  { label: '全部状态', value: '' },
  { label: '待审核 (PENDING)', value: 'PENDING' },
  { label: '已通过 (APPROVED)', value: 'APPROVED' },
  { label: '已驳回 (REJECTED)', value: 'REJECTED' }
]

const dialogVisible = ref(false)
const auditSubmitting = ref(false)
const currentRow = ref<KycSubmissionRecord | null>(null)
const auditForm = reactive({
  decision: 'APPROVE' as 'APPROVE' | 'REJECT',
  rejectReason: ''
})

function isSafeImageUrl(raw?: string | null): boolean {
  if (!raw) return false
  const trimmed = raw.trim()
  if (trimmed.startsWith('/') && !trimmed.startsWith('//')) return true
  try {
    const parsed = new URL(trimmed)
    return parsed.protocol === 'https:' || parsed.protocol === 'http:'
  } catch {
    return false
  }
}

function statusTagType(status?: string): 'warning' | 'success' | 'danger' | 'info' {
  switch ((status || '').toUpperCase()) {
    case 'PENDING':
      return 'warning'
    case 'APPROVED':
      return 'success'
    case 'REJECTED':
      return 'danger'
    default:
      return 'info'
  }
}

function statusLabel(status?: string): string {
  switch ((status || '').toUpperCase()) {
    case 'PENDING':
      return '待审核'
    case 'APPROVED':
      return '已通过'
    case 'REJECTED':
      return '已驳回'
    case 'UNSUBMITTED':
      return '未提交'
    default:
      return status || '-'
  }
}

function idTypeLabel(idType?: string): string {
  switch ((idType || '').toUpperCase()) {
    case 'ID_CARD':
      return '身份证'
    case 'PASSPORT':
      return '护照'
    case 'DRIVER_LICENSE':
      return '驾照'
    case 'CPF':
      return 'CPF'
    case 'AADHAAR':
      return 'Aadhaar'
    case 'PAN':
      return 'PAN'
    default:
      return idType || '-'
  }
}

interface PreviewImageItem {
  label: string
  rawUrl: string
  src: string
  loading: boolean
  error: boolean
}

const previewImages = ref<PreviewImageItem[]>([])
const activeBlobUrls = new Set<string>()
let previewLoadSeq = 0

function revokePreviewBlobUrls(): void {
  for (const url of activeBlobUrls) {
    URL.revokeObjectURL(url)
  }
  activeBlobUrls.clear()
}

function clearPreviewImages(): void {
  previewLoadSeq += 1
  revokePreviewBlobUrls()
  previewImages.value = []
}

function isProtectedKycPath(rawUrl: string): boolean {
  return rawUrl.trim().startsWith('/uploads/kyc/')
}

async function fetchProtectedKycImageBlobUrl(rawUrl: string): Promise<string> {
  const apiBase = import.meta.env.VITE_API_BASE_URL || '/api/v1'
  const endpoint = `${apiBase.replace(/\/$/, '')}/admin/member/kyc/file?path=${encodeURIComponent(rawUrl.trim())}`
  const token = getAccessToken()
  const res = await fetch(endpoint, {
    method: 'GET',
    headers: token ? { Authorization: `Bearer ${token}` } : undefined
  })
  if (!res.ok) {
    throw new Error(`HTTP ${res.status}`)
  }
  const contentType = (res.headers.get('content-type') || '').toLowerCase()
  if (contentType.includes('application/json')) {
    throw new Error('接口返回非图片数据')
  }
  const blob = await res.blob()
  return URL.createObjectURL(blob)
}

async function loadPreviewImagesForRow(row: KycSubmissionRecord): Promise<void> {
  clearPreviewImages()
  const seq = previewLoadSeq
  const candidates: Array<{ label: string; rawUrl: string }> = []
  if (isSafeImageUrl(row.frontImageUrl)) {
    candidates.push({ label: '证件正面', rawUrl: row.frontImageUrl!.trim() })
  }
  if (isSafeImageUrl(row.backImageUrl)) {
    candidates.push({ label: '证件反面', rawUrl: row.backImageUrl!.trim() })
  }
  if (isSafeImageUrl(row.selfieUrl)) {
    candidates.push({ label: '手持自拍', rawUrl: row.selfieUrl!.trim() })
  }
  if (candidates.length === 0) {
    return
  }

  previewImages.value = candidates.map((item) => ({
    label: item.label,
    rawUrl: item.rawUrl,
    src: isProtectedKycPath(item.rawUrl) ? '' : item.rawUrl,
    loading: isProtectedKycPath(item.rawUrl),
    error: false
  }))

  await Promise.all(
    candidates.map(async (item, index) => {
      if (!isProtectedKycPath(item.rawUrl)) {
        return
      }
      try {
        const blobUrl = await fetchProtectedKycImageBlobUrl(item.rawUrl)
        if (seq !== previewLoadSeq) {
          URL.revokeObjectURL(blobUrl)
          return
        }
        activeBlobUrls.add(blobUrl)
        if (previewImages.value[index]) {
          previewImages.value[index].src = blobUrl
          previewImages.value[index].loading = false
        }
      } catch {
        if (seq === previewLoadSeq && previewImages.value[index]) {
          previewImages.value[index].loading = false
          previewImages.value[index].error = true
        }
      }
    })
  )
}

const previewUrlList = computed(() =>
  previewImages.value.map((item) => item.src).filter(Boolean)
)

function previewIndexFor(src: string): number {
  const idx = previewUrlList.value.indexOf(src)
  return idx >= 0 ? idx : 0
}

async function loadSubmissions(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchKycSubmissions({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      status: query.status || undefined,
      userId: query.userId.trim() || undefined,
      keyword: query.keyword.trim() || undefined
    })
    tableData.value = extractPageList(res)
    total.value = res.total ?? tableData.value.length
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadSubmissions()
}

function handleReset(): void {
  query.status = ''
  query.keyword = ''
  query.userId = ''
  query.pageNo = 1
  void loadSubmissions()
}

function handleSizeChange(): void {
  query.pageNo = 1
  void loadSubmissions()
}

function openAuditDialog(row: KycSubmissionRecord, defaultDecision: 'APPROVE' | 'REJECT' = 'APPROVE'): void {
  currentRow.value = row
  auditForm.decision = defaultDecision
  auditForm.rejectReason = row.rejectReason || ''
  dialogVisible.value = true
  void loadPreviewImagesForRow(row)
}

async function handleSubmitAudit(): Promise<void> {
  const row = currentRow.value
  if (!row || row.status !== 'PENDING') {
    return
  }
  const isApprove = auditForm.decision === 'APPROVE'
  const reason = auditForm.rejectReason.trim()
  if (!isApprove && !reason) {
    ElMessage.warning('驳回实名申请时必须填写驳回原因')
    return
  }

  auditSubmitting.value = true
  try {
    await auditKycSubmission(row.id, {
      decision: isApprove ? 'APPROVED' : 'REJECTED',
      rejectReason: isApprove ? undefined : reason
    })
    ElMessage.success(isApprove ? '已通过该会员 KYC 实名审核' : '已驳回该会员 KYC 实名申请')
    dialogVisible.value = false
    await loadSubmissions()
  } finally {
    auditSubmitting.value = false
  }
}

watch(dialogVisible, (visible) => {
  if (!visible) {
    clearPreviewImages()
  }
})

onBeforeUnmount(() => {
  clearPreviewImages()
})

onMounted(() => {
  void loadSubmissions()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-select v-model="query.status" placeholder="审核状态" style="width: 190px">
        <el-option
          v-for="item in statusOptions"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-input
        v-model="query.userId"
        placeholder="会员 ID"
        clearable
        style="width: 140px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.keyword"
        placeholder="会员账号 / 姓名"
        clearable
        style="width: 200px"
        @keyup.enter="handleSearch"
      />
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
    </div>

    <el-alert
      type="info"
      :closable="false"
      show-icon
      class="mb-3"
      title="隐私合规保护：列表与详情仅展示脱敏证件号（idNumberMasked），服务端已对完整证件号加盐哈希去重，绝不回传明文。"
    />

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="id" label="ID" width="75" />
      <el-table-column label="会员" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">
          <div class="font-medium text-slate-800 dark:text-slate-100">
            {{ row.account || '-' }}
          </div>
          <div class="text-xs text-slate-400">UID: {{ row.userId }}</div>
        </template>
      </el-table-column>
      <el-table-column prop="realName" label="真实姓名" min-width="120" show-overflow-tooltip />
      <el-table-column label="证件类型" width="110">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ idTypeLabel(row.idType) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="脱敏证件号" min-width="170">
        <template #default="{ row }">
          <span class="font-mono text-xs">{{ row.idNumberMasked || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="证件照" width="110" align="center">
        <template #default="{ row }">
          <el-button
            type="primary"
            link
            :icon="Picture"
            @click="openAuditDialog(row)"
          >
            {{
              [row.frontImageUrl, row.backImageUrl, row.selfieUrl].filter(Boolean).length
            }} 张预览
          </el-button>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="95" align="center">
        <template #default="{ row }">
          <el-tag :type="statusTagType(row.status)" size="small">
            {{ statusLabel(row.status) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="驳回原因" min-width="160" show-overflow-tooltip>
        <template #default="{ row }">
          <span class="text-xs text-red-600 dark:text-red-400">{{ row.rejectReason || '-' }}</span>
        </template>
      </el-table-column>
      <el-table-column label="提交时间" width="165">
        <template #default="{ row }">
          {{ formatDateTime(row.createTime) }}
        </template>
      </el-table-column>
      <el-table-column label="审核时间" width="165">
        <template #default="{ row }">
          {{ row.reviewTime ? formatDateTime(row.reviewTime) : '-' }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="165" fixed="right" align="center">
        <template #default="{ row }">
          <template v-if="row.status === 'PENDING' && canAudit">
            <el-button type="success" link :icon="Check" @click="openAuditDialog(row, 'APPROVE')">
              通过
            </el-button>
            <el-button type="danger" link :icon="Close" @click="openAuditDialog(row, 'REJECT')">
              驳回
            </el-button>
          </template>
          <el-button v-else type="primary" link :icon="View" @click="openAuditDialog(row)">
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
        @current-change="loadSubmissions"
        @size-change="handleSizeChange"
      />
    </div>

    <!-- 证件照预览与审核弹窗 -->
    <el-dialog
      v-model="dialogVisible"
      :title="currentRow?.status === 'PENDING' && canAudit ? 'KYC 实名审核' : 'KYC 实名详情'"
      width="760px"
      destroy-on-close
    >
      <template v-if="currentRow">
        <el-descriptions :column="2" border size="small" class="mb-4">
          <el-descriptions-item label="申请 ID">#{{ currentRow.id }}</el-descriptions-item>
          <el-descriptions-item label="当前状态">
            <el-tag :type="statusTagType(currentRow.status)" size="small">
              {{ statusLabel(currentRow.status) }}
            </el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="会员账号 / UID">
            {{ currentRow.account || '-' }}（UID: {{ currentRow.userId }}）
          </el-descriptions-item>
          <el-descriptions-item label="真实姓名">{{ currentRow.realName }}</el-descriptions-item>
          <el-descriptions-item label="证件类型">{{ idTypeLabel(currentRow.idType) }}</el-descriptions-item>
          <el-descriptions-item label="脱敏证件号">
            <span class="font-mono">{{ currentRow.idNumberMasked }}</span>
          </el-descriptions-item>
          <el-descriptions-item label="提交时间">
            {{ formatDateTime(currentRow.createTime) }}
          </el-descriptions-item>
          <el-descriptions-item label="审核时间">
            {{ currentRow.reviewTime ? formatDateTime(currentRow.reviewTime) : '-' }}
          </el-descriptions-item>
          <el-descriptions-item v-if="currentRow.rejectReason" label="驳回原因" :span="2">
            <span class="text-red-600 dark:text-red-400">{{ currentRow.rejectReason }}</span>
          </el-descriptions-item>
        </el-descriptions>

        <div class="mb-4">
          <div class="mb-2 text-sm font-semibold text-slate-800 dark:text-slate-100">
            证件照材料（点击图片可放大预览）
          </div>
          <div v-if="previewImages.length > 0" class="grid grid-cols-1 gap-3 sm:grid-cols-3">
            <div
              v-for="img in previewImages"
              :key="img.label"
              v-loading="img.loading"
              class="rounded-lg border border-slate-200 p-2 text-center dark:border-slate-700"
            >
              <el-image
                v-if="img.src && !img.error"
                :src="img.src"
                :preview-src-list="previewUrlList"
                :initial-index="previewIndexFor(img.src)"
                preview-teleported
                fit="cover"
                class="h-36 w-full rounded bg-slate-100 dark:bg-slate-800"
              />
              <div
                v-else-if="img.error"
                class="flex h-36 w-full items-center justify-center rounded bg-slate-100 text-xs text-red-500 dark:bg-slate-800"
              >
                证件照加载失败（鉴权读取异常）
              </div>
              <div
                v-else
                class="flex h-36 w-full items-center justify-center rounded bg-slate-100 text-xs text-slate-400 dark:bg-slate-800"
              >
                正在安全加载...
              </div>
              <div class="mt-1.5 text-xs font-medium text-slate-600 dark:text-slate-300">
                {{ img.label }}
              </div>
            </div>
          </div>
          <el-empty v-else description="暂无可预览的证件照" :image-size="60" />
        </div>

        <el-form
          v-if="currentRow.status === 'PENDING' && canAudit"
          label-width="96px"
          class="rounded-lg border border-slate-200 bg-slate-50/70 p-4 dark:border-slate-700 dark:bg-slate-800/40"
        >
          <el-form-item label="审核结论" required>
            <el-radio-group v-model="auditForm.decision">
              <el-radio-button value="APPROVE">审核通过</el-radio-button>
              <el-radio-button value="REJECT">驳回申请</el-radio-button>
            </el-radio-group>
          </el-form-item>
          <el-form-item
            v-if="auditForm.decision === 'REJECT'"
            label="驳回原因"
            required
          >
            <el-input
              v-model="auditForm.rejectReason"
              type="textarea"
              :rows="3"
              maxlength="200"
              show-word-limit
              placeholder="请明确填写驳回原因（例如：证件模糊、姓名不符、证件过期等）"
            />
          </el-form-item>
        </el-form>
      </template>

      <template #footer>
        <el-button @click="dialogVisible = false">关闭</el-button>
        <el-button
          v-if="currentRow?.status === 'PENDING' && canAudit"
          :type="auditForm.decision === 'APPROVE' ? 'success' : 'danger'"
          :loading="auditSubmitting"
          @click="handleSubmitAudit"
        >
          {{ auditForm.decision === 'APPROVE' ? '确认通过' : '确认驳回' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>
