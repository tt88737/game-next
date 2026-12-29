<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Delete, Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { deleteAreaCode, fetchAreaCodes, saveAreaCode } from '@/api/system'
import type { PageResult, SysAreaCodeRecord } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<SysAreaCodeRecord[]>([])

const query = reactive({
  countryName: '',
  dialCode: '',
  status: '' as number | ''
})

const dialogVisible = ref(false)
const submitting = ref(false)
const isEdit = ref(false)
const currentId = ref<string | number | null>(null)
const formRef = ref<FormInstance>()

const form = reactive({
  countryName: '',
  dialCode: '',
  langCode: 'zh-CN',
  sortOrder: 0,
  status: 1
})

const langOptions = [
  { label: '简体中文 (zh-CN)', value: 'zh-CN' },
  { label: 'English (en-US)', value: 'en-US' }
]

const rules: FormRules = {
  countryName: [{ required: true, message: '请输入国家/地区名称', trigger: 'blur' }],
  dialCode: [
    { required: true, message: '请输入国际区号（如 +86）', trigger: 'blur' },
    { pattern: /^\+?\d{1,6}$/, message: '区号格式示例：+86 或 +1', trigger: 'blur' }
  ],
  langCode: [{ required: true, message: '请选择或输入默认语言', trigger: 'change' }],
  sortOrder: [{ required: true, message: '请输入排序权重', trigger: 'change' }],
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

function extractList(
  res: SysAreaCodeRecord[] | PageResult<SysAreaCodeRecord>
): SysAreaCodeRecord[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function formatLangLabel(langCode?: string): string {
  if (langCode === 'zh-CN') return '简体中文 (zh-CN)'
  if (langCode === 'en-US') return 'English (en-US)'
  return langCode || '-'
}

async function loadAreaCodes(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchAreaCodes({
      countryName: query.countryName.trim() || undefined,
      dialCode: query.dialCode.trim() || undefined,
      status: query.status === '' ? undefined : query.status
    })
    tableData.value = extractList(res)
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  void loadAreaCodes()
}

function handleReset(): void {
  query.countryName = ''
  query.dialCode = ''
  query.status = ''
  void loadAreaCodes()
}

function openCreateDialog(): void {
  isEdit.value = false
  currentId.value = null
  form.countryName = ''
  form.dialCode = ''
  form.langCode = 'zh-CN'
  form.sortOrder = 0
  form.status = 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEditDialog(row: SysAreaCodeRecord): void {
  isEdit.value = true
  currentId.value = row.id
  form.countryName = row.countryName
  form.dialCode = row.dialCode
  form.langCode = row.langCode || 'zh-CN'
  form.sortOrder = Number(row.sortOrder ?? 0)
  form.status = row.status ?? 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function submitForm(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    const rawDial = form.dialCode.trim()
    const normalizedDial = rawDial.startsWith('+') ? rawDial : `+${rawDial}`
    await saveAreaCode({
      id: isEdit.value && currentId.value !== null ? currentId.value : undefined,
      countryName: form.countryName.trim(),
      dialCode: normalizedDial,
      langCode: form.langCode.trim(),
      sortOrder: Number(form.sortOrder) || 0,
      status: form.status
    })
    ElMessage.success(isEdit.value ? '区号配置更新成功' : '区号配置新增成功')
    dialogVisible.value = false
    await loadAreaCodes()
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: SysAreaCodeRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认删除区号配置「${row.countryName} (${row.dialCode})」吗？删除后不可恢复。`,
      '删除确认',
      {
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
    await deleteAreaCode(row.id)
    ElMessage.success('区号配置已删除')
    await loadAreaCodes()
  } catch {
    // 取消或请求失败
  }
}

onMounted(() => {
  void loadAreaCodes()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar" style="justify-content: space-between">
      <div class="search-bar" style="margin-bottom: 0">
        <el-input
          v-model="query.countryName"
          placeholder="国家/地区名称"
          clearable
          style="width: 180px"
          @keyup.enter="handleSearch"
        />
        <el-input
          v-model="query.dialCode"
          placeholder="区号（如 +86）"
          clearable
          style="width: 150px"
          @keyup.enter="handleSearch"
        />
        <el-select
          v-model="query.status"
          placeholder="全部状态"
          clearable
          style="width: 130px"
          @change="handleSearch"
        >
          <el-option label="已启用" :value="1" />
          <el-option label="已停用" :value="0" />
        </el-select>
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>
      <el-button
        v-perm="'system:areacode:save'"
        type="primary"
        :icon="Plus"
        @click="openCreateDialog"
      >
        新增区号
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <template #empty>
        <el-empty description="暂无区号配置" />
      </template>

      <el-table-column prop="sortOrder" label="排序" width="80" align="center">
        <template #default="{ row }">{{ row.sortOrder ?? 0 }}</template>
      </el-table-column>
      <el-table-column prop="countryName" label="国家/地区名称" min-width="160" />
      <el-table-column prop="dialCode" label="区号" width="120" align="center">
        <template #default="{ row }">
          <el-tag type="primary" effect="plain">{{ row.dialCode }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="langCode" label="默认语言" min-width="160">
        <template #default="{ row }">{{ formatLangLabel(row.langCode) }}</template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
            {{ row.status === 1 ? '已启用' : '已停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="更新时间" width="175">
        <template #default="{ row }">
          {{ formatDateTime(row.updatedAt || row.createdAt || row.updateTime || row.createTime) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            v-perm="'system:areacode:save'"
            type="primary"
            link
            :icon="Edit"
            @click="openEditDialog(row)"
          >
            编辑
          </el-button>
          <el-button
            v-perm="'system:areacode:save'"
            type="danger"
            link
            :icon="Delete"
            @click="handleDelete(row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="isEdit ? '编辑区号配置' : '新增区号配置'"
      width="480px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-form-item label="国家/地区" prop="countryName">
          <el-input
            v-model="form.countryName"
            maxlength="64"
            placeholder="请输入国家或地区名称（如 中国）"
            clearable
          />
        </el-form-item>
        <el-form-item label="国际区号" prop="dialCode">
          <el-input
            v-model="form.dialCode"
            maxlength="16"
            placeholder="请输入区号（如 +86）"
            clearable
          />
        </el-form-item>
        <el-form-item label="默认语言" prop="langCode">
          <el-select
            v-model="form.langCode"
            filterable
            allow-create
            placeholder="请选择或输入语言代码"
            style="width: 100%"
          >
            <el-option
              v-for="item in langOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="排序权重" prop="sortOrder">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" style="width: 100%" />
        </el-form-item>
        <el-form-item label="启停状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">
          {{ isEdit ? '保存修改' : '确认新增' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>
