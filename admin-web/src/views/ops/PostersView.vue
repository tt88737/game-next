<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Delete, Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { deleteOpsPoster, fetchOpsPosters, saveOpsPoster } from '@/api/ops'
import ImageUploadButton from '@/components/ImageUploadButton.vue'
import type { OpsSharePosterRecord, PageResult } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<OpsSharePosterRecord[]>([])

const query = reactive({
  title: '',
  status: '' as number | ''
})

const dialogVisible = ref(false)
const submitting = ref(false)
const isEdit = ref(false)
const currentId = ref<string | number | null>(null)
const formRef = ref<FormInstance>()

const form = reactive({
  title: '',
  imageUrl: '',
  subtitle: '',
  sortOrder: 0,
  status: 1
})

const rules: FormRules = {
  title: [{ required: true, message: '请输入海报标题', trigger: 'blur' }],
  imageUrl: [{ required: true, message: '请输入海报图片 URL 或内置路径', trigger: 'blur' }],
  sortOrder: [{ required: true, message: '请输入排序权重', trigger: 'change' }],
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

function extractList(
  res: OpsSharePosterRecord[] | PageResult<OpsSharePosterRecord>
): OpsSharePosterRecord[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

async function loadPosters(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchOpsPosters({
      title: query.title.trim() || undefined,
      status: query.status === '' ? undefined : query.status
    })
    tableData.value = extractList(res)
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  void loadPosters()
}

function handleReset(): void {
  query.title = ''
  query.status = ''
  void loadPosters()
}

function openCreateDialog(): void {
  isEdit.value = false
  currentId.value = null
  form.title = ''
  form.imageUrl = ''
  form.subtitle = ''
  form.sortOrder = 0
  form.status = 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEditDialog(row: OpsSharePosterRecord): void {
  isEdit.value = true
  currentId.value = row.id
  form.title = row.title
  form.imageUrl = row.imageUrl
  form.subtitle = row.subtitle || ''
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
    await saveOpsPoster({
      id: isEdit.value && currentId.value !== null ? currentId.value : undefined,
      title: form.title.trim(),
      imageUrl: form.imageUrl.trim(),
      subtitle: form.subtitle.trim() || undefined,
      sortOrder: Number(form.sortOrder) || 0,
      status: form.status
    })
    ElMessage.success(isEdit.value ? '推广海报更新成功' : '推广海报新增成功')
    dialogVisible.value = false
    await loadPosters()
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: OpsSharePosterRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认删除推广海报「${row.title}」吗？删除后不可恢复。`, '删除确认', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
    await deleteOpsPoster(row.id)
    ElMessage.success('推广海报已删除')
    await loadPosters()
  } catch {
    // 取消或请求失败
  }
}

onMounted(() => {
  void loadPosters()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar" style="justify-content: space-between">
      <div class="search-bar" style="margin-bottom: 0">
        <el-input
          v-model="query.title"
          placeholder="海报标题"
          clearable
          style="width: 220px"
          @keyup.enter="handleSearch"
        />
        <el-select
          v-model="query.status"
          placeholder="全部状态"
          clearable
          style="width: 140px"
          @change="handleSearch"
        >
          <el-option label="已启用" :value="1" />
          <el-option label="已停用" :value="0" />
        </el-select>
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>
      <el-button
        v-perm="'ops:poster:save'"
        type="primary"
        :icon="Plus"
        @click="openCreateDialog"
      >
        新增海报
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <template #empty>
        <el-empty description="暂无推广海报配置" />
      </template>

      <el-table-column prop="sortOrder" label="排序" width="80" align="center">
        <template #default="{ row }">{{ row.sortOrder ?? 0 }}</template>
      </el-table-column>
      <el-table-column prop="title" label="标题" min-width="150" show-overflow-tooltip />
      <el-table-column label="海报预览" width="120" align="center">
        <template #default="{ row }">
          <el-image
            v-if="row.imageUrl"
            :src="row.imageUrl"
            :preview-src-list="[row.imageUrl]"
            preview-teleported
            fit="cover"
            style="width: 64px; height: 84px; border-radius: 4px"
          />
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column prop="subtitle" label="副标题/推广文案" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">{{ row.subtitle || '-' }}</template>
      </el-table-column>
      <el-table-column prop="imageUrl" label="图片 URL" min-width="200" show-overflow-tooltip />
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
            v-perm="'ops:poster:save'"
            type="primary"
            link
            :icon="Edit"
            @click="openEditDialog(row)"
          >
            编辑
          </el-button>
          <el-button
            v-perm="'ops:poster:save'"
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
      :title="isEdit ? '编辑推广海报' : '新增推广海报'"
      width="540px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-form-item label="海报标题" prop="title">
          <el-input v-model="form.title" maxlength="100" placeholder="请输入海报标题" clearable />
        </el-form-item>
        <el-form-item label="副标题/文案" prop="subtitle">
          <el-input
            v-model="form.subtitle"
            type="textarea"
            :rows="2"
            maxlength="200"
            placeholder="可选，如：邀请好友首充即送高额返佣"
            clearable
          />
        </el-form-item>
        <el-form-item label="海报图片 URL" prop="imageUrl">
          <div class="flex w-full items-center gap-2">
            <el-input
              v-model="form.imageUrl"
              placeholder="请输入完整图片 URL 或点击右侧本地上传"
              clearable
            />
            <ImageUploadButton v-model="form.imageUrl" />
          </div>
        </el-form-item>
        <el-form-item v-if="form.imageUrl.trim()" label="图片预览">
          <el-image
            :src="form.imageUrl.trim()"
            fit="cover"
            style="width: 140px; height: 186px; border-radius: 6px; border: 1px solid #e2e8f0"
          />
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
