<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { createGiftCode, fetchGiftCodes, updateGiftCodeStatus } from '@/api/activity'
import type { ActGiftCodeRecord } from '@/types/api'
import {
  extractPageList,
  formatAmount,
  formatDateTime,
  isValidPositiveAmount
} from '@/utils/format'

const loading = ref(false)
const tableData = ref<ActGiftCodeRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  code: '',
  batchNo: '',
  status: '' as number | ''
})

const dialogVisible = ref(false)
const submitting = ref(false)
const togglingId = ref<string | number | null>(null)
const formRef = ref<FormInstance>()

const form = reactive({
  batchNo: '',
  code: '',
  title: '',
  rewardAmount: '',
  totalCount: 100,
  expireTime: '',
  status: 1
})

const rules: FormRules = {
  code: [
    { required: true, message: '请输入或生成口令码', trigger: 'blur' },
    { min: 4, max: 32, message: '口令码长度需在 4~32 个字符之间', trigger: 'blur' }
  ],
  title: [{ required: true, message: '请输入活动标题', trigger: 'blur' }],
  rewardAmount: [
    { required: true, message: '请输入单个红包金额', trigger: 'blur' },
    {
      validator: (_rule, value: string, callback) => {
        if (!isValidPositiveAmount(value)) {
          callback(new Error('请输入大于 0 的合法金额（最多 4 位小数）'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ],
  totalCount: [
    { required: true, message: '请输入发放总量', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (!Number.isInteger(Number(value)) || Number(value) < 1) {
          callback(new Error('发放总量必须为大于等于 1 的整数'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  expireTime: [{ required: true, message: '请选择过期时间', trigger: 'change' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }]
}

function statusMeta(status: number): { text: string; type: 'success' | 'info' } {
  return status === 1 ? { text: '启用', type: 'success' } : { text: '停用', type: 'info' }
}

function generateRandomCode(length = 8): string {
  const chars = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789'
  let result = ''
  for (let i = 0; i < length; i += 1) {
    result += chars.charAt(Math.floor(Math.random() * chars.length))
  }
  return result
}

function generateDefaultBatchNo(): string {
  const now = new Date()
  const pad = (n: number) => String(n).padStart(2, '0')
  return `GC${now.getFullYear()}${pad(now.getMonth() + 1)}${pad(now.getDate())}${pad(now.getHours())}${pad(now.getMinutes())}`
}

function handleFillRandomCode(): void {
  form.code = generateRandomCode(8)
  formRef.value?.clearValidate('code')
}

async function copyCode(code: string): Promise<void> {
  try {
    await navigator.clipboard.writeText(code)
    ElMessage.success(`口令码 ${code} 已复制`)
  } catch {
    ElMessage.info(`口令码：${code}`)
  }
}

async function loadList(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchGiftCodes({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      code: query.code.trim() || undefined,
      batchNo: query.batchNo.trim() || undefined,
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
  void loadList()
}

function handleReset(): void {
  query.code = ''
  query.batchNo = ''
  query.status = ''
  query.pageNo = 1
  void loadList()
}

function openCreateDialog(): void {
  form.batchNo = generateDefaultBatchNo()
  form.code = generateRandomCode(8)
  form.title = ''
  form.rewardAmount = ''
  form.totalCount = 100
  form.expireTime = ''
  form.status = 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function submitCreate(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    await createGiftCode({
      batchNo: form.batchNo.trim() || undefined,
      code: form.code.trim().toUpperCase(),
      title: form.title.trim(),
      rewardAmount: form.rewardAmount.trim(),
      totalCount: Number(form.totalCount),
      expireTime: form.expireTime,
      status: form.status
    })
    ElMessage.success('口令红包创建成功')
    dialogVisible.value = false
    await loadList()
  } finally {
    submitting.value = false
  }
}

async function handleToggleStatus(row: ActGiftCodeRecord): Promise<void> {
  const nextStatus = row.status === 1 ? 0 : 1
  const actionLabel = nextStatus === 1 ? '启用' : '停用'
  try {
    await ElMessageBox.confirm(
      `确认${actionLabel}口令红包【${row.code}】吗？`,
      '状态切换确认',
      {
        type: nextStatus === 0 ? 'warning' : 'info',
        confirmButtonText: `确认${actionLabel}`,
        cancelButtonText: '取消'
      }
    )
  } catch {
    return
  }

  togglingId.value = row.id
  try {
    await updateGiftCodeStatus(row.id, { status: nextStatus })
    ElMessage.success(`口令红包【${row.code}】已${actionLabel}`)
    await loadList()
  } finally {
    togglingId.value = null
  }
}

onMounted(() => {
  void loadList()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar toolbar-between">
      <div class="search-bar" style="margin-bottom: 0">
        <el-input
          v-model="query.code"
          placeholder="口令码"
          clearable
          style="width: 180px"
          @keyup.enter="handleSearch"
        />
        <el-input
          v-model="query.batchNo"
          placeholder="批次号"
          clearable
          style="width: 180px"
          @keyup.enter="handleSearch"
        />
        <el-select
          v-model="query.status"
          placeholder="全部状态"
          clearable
          style="width: 130px"
          @change="handleSearch"
        >
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>
      <el-button
        v-perm="'activity:gift:save'"
        type="primary"
        :icon="Plus"
        @click="openCreateDialog"
      >
        新增口令红包
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="batchNo" label="批次号" min-width="140" />
      <el-table-column label="口令码" min-width="150">
        <template #default="{ row }">
          <el-tag
            class="code-tag"
            type="warning"
            effect="plain"
            title="点击复制口令码"
            @click="copyCode(row.code)"
          >
            {{ row.code }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="title" label="活动标题" min-width="160" show-overflow-tooltip />
      <el-table-column label="红包金额" width="125" align="right">
        <template #default="{ row }">
          <span class="amount-positive">{{ formatAmount(row.rewardAmount, 2) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="剩余 / 总量" width="130" align="center">
        <template #default="{ row }">
          <span :class="row.remainingCount <= 0 ? 'muted-text' : ''">
            {{ row.remainingCount }} / {{ row.totalCount }}
          </span>
        </template>
      </el-table-column>
      <el-table-column label="过期时间" width="175">
        <template #default="{ row }">{{ formatDateTime(row.expireTime) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="95" align="center">
        <template #default="{ row }">
          <el-tag :type="statusMeta(row.status).type" size="small">
            {{ statusMeta(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="175">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="110" fixed="right" align="center">
        <template #default="{ row }">
          <el-button
            v-perm="'activity:gift:save'"
            :type="row.status === 1 ? 'warning' : 'success'"
            link
            :loading="togglingId === row.id"
            @click="handleToggleStatus(row)"
          >
            {{ row.status === 1 ? '停用' : '启用' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[15, 30, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadList"
        @size-change="loadList"
      />
    </div>

    <el-dialog v-model="dialogVisible" title="新增口令红包" width="520px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="105px">
        <el-form-item label="批次号" prop="batchNo">
          <el-input v-model="form.batchNo" placeholder="留空则由系统自动生成" maxlength="32" clearable />
        </el-form-item>
        <el-form-item label="口令码" prop="code">
          <div class="code-input-row">
            <el-input
              v-model="form.code"
              placeholder="请输入口令码（自动转大写）"
              maxlength="32"
              clearable
            />
            <el-button type="primary" plain @click="handleFillRandomCode">随机生成</el-button>
          </div>
        </el-form-item>
        <el-form-item label="活动标题" prop="title">
          <el-input v-model="form.title" placeholder="例如：周末福利口令红包" maxlength="64" clearable />
        </el-form-item>
        <el-form-item label="单个金额" prop="rewardAmount">
          <el-input v-model="form.rewardAmount" placeholder="例如：8.88" clearable />
        </el-form-item>
        <el-form-item label="发放总量" prop="totalCount">
          <el-input-number
            v-model="form.totalCount"
            :min="1"
            :max="1000000"
            :step="10"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="过期时间" prop="expireTime">
          <el-date-picker
            v-model="form.expireTime"
            type="datetime"
            value-format="YYYY-MM-DD HH:mm:ss"
            placeholder="请选择口令过期时间"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitCreate">确认创建</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.toolbar-between {
  justify-content: space-between;
  align-items: center;
}

.code-tag {
  cursor: pointer;
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  font-weight: 600;
  letter-spacing: 0.5px;
}

.code-input-row {
  display: flex;
  gap: 8px;
  width: 100%;
}

.amount-positive {
  color: #059669;
  font-weight: 600;
}

.muted-text {
  color: #9ca3af;
}
</style>
