<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { createGameCategory, fetchGameCategories, updateGameCategory } from '@/api/game'
import type { GameCategoryRecord, PageResult } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<GameCategoryRecord[]>([])

const query = reactive({
  keyword: '',
  status: '' as number | ''
})

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const submitting = ref(false)
const formRef = ref<FormInstance>()

const form = reactive({
  id: '' as string | number,
  categoryCode: '',
  categoryName: '',
  iconUrl: '',
  sortOrder: 0,
  status: 1
})

const rules: FormRules = {
  categoryCode: [{ required: true, message: '请输入大类编码（如 SLOT / CRASH）', trigger: 'blur' }],
  categoryName: [{ required: true, message: '请输入大类名称', trigger: 'blur' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }]
}

function extractList(res: GameCategoryRecord[] | PageResult<GameCategoryRecord>): GameCategoryRecord[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function statusMeta(status: number): { text: string; type: 'success' | 'info' } {
  return status === 1 ? { text: '启用', type: 'success' } : { text: '停用', type: 'info' }
}

function isImageUrl(icon?: string | null): boolean {
  if (!icon) return false
  return /^https?:\/\/|^\/|^data:image\//i.test(icon.trim())
}

async function loadCategories(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchGameCategories({
      keyword: query.keyword.trim() || undefined,
      status: query.status === '' ? undefined : query.status
    })
    tableData.value = extractList(res)
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  void loadCategories()
}

function handleReset(): void {
  query.keyword = ''
  query.status = ''
  void loadCategories()
}

function openCreateDialog(): void {
  dialogMode.value = 'create'
  form.id = ''
  form.categoryCode = ''
  form.categoryName = ''
  form.iconUrl = ''
  form.sortOrder = 0
  form.status = 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEditDialog(row: GameCategoryRecord): void {
  dialogMode.value = 'edit'
  form.id = row.id
  form.categoryCode = row.categoryCode
  form.categoryName = row.categoryName
  form.iconUrl = row.iconUrl || ''
  form.sortOrder = row.sortOrder ?? 0
  form.status = row.status ?? 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    if (dialogMode.value === 'create') {
      await createGameCategory({
        categoryCode: form.categoryCode.trim().toUpperCase(),
        categoryName: form.categoryName.trim(),
        iconUrl: form.iconUrl.trim() || undefined,
        sortOrder: Number(form.sortOrder) || 0,
        status: form.status
      })
      ElMessage.success('游戏大类创建成功')
    } else {
      await updateGameCategory(form.id, {
        categoryCode: form.categoryCode.trim().toUpperCase(),
        categoryName: form.categoryName.trim(),
        iconUrl: form.iconUrl.trim() || undefined,
        sortOrder: Number(form.sortOrder) || 0,
        status: form.status
      })
      ElMessage.success('游戏大类更新成功')
    }
    dialogVisible.value = false
    await loadCategories()
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void loadCategories()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.keyword"
        placeholder="大类编码 / 名称"
        clearable
        style="width: 220px"
        @keyup.enter="handleSearch"
      />
      <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 140px">
        <el-option label="启用" :value="1" />
        <el-option label="停用" :value="0" />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button v-perm="'game:category:save'" type="success" :icon="Plus" @click="openCreateDialog">
        新增大类
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="sortOrder" label="排序" width="85" align="center">
        <template #default="{ row }">{{ row.sortOrder ?? 0 }}</template>
      </el-table-column>
      <el-table-column prop="categoryCode" label="大类编码" min-width="140">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ row.categoryCode }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="categoryName" label="大类名称" min-width="160" />
      <el-table-column label="图标" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">
          <div v-if="row.iconUrl" class="icon-preview-cell">
            <el-image
              v-if="isImageUrl(row.iconUrl)"
              :src="row.iconUrl"
              fit="contain"
              class="icon-thumb"
            />
            <span class="icon-text">{{ row.iconUrl }}</span>
          </div>
          <span v-else class="muted-text">-</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="100" align="center">
        <template #default="{ row }">
          <el-tag :type="statusMeta(row.status).type" size="small">
            {{ statusMeta(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="更新时间" width="170">
        <template #default="{ row }">
          {{ formatDateTime(row.updateTime || row.createTime) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="100" fixed="right" align="center">
        <template #default="{ row }">
          <el-button
            v-perm="'game:category:save'"
            type="primary"
            link
            :icon="Edit"
            @click="openEditDialog(row)"
          >
            编辑
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增游戏大类' : '编辑游戏大类'"
      width="480px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="92px">
        <el-form-item label="大类编码" prop="categoryCode">
          <el-input
            v-model="form.categoryCode"
            :disabled="dialogMode === 'edit'"
            placeholder="如 SLOT / CRASH / LIVE"
            clearable
          />
        </el-form-item>
        <el-form-item label="大类名称" prop="categoryName">
          <el-input v-model="form.categoryName" placeholder="如 电子游艺 / 热门彩票" clearable />
        </el-form-item>
        <el-form-item label="图标" prop="iconUrl">
          <el-input v-model="form.iconUrl" placeholder="图标标识或图片 URL（可选）" clearable />
        </el-form-item>
        <el-form-item label="排序" prop="sortOrder">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" style="width: 100%" />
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
        <el-button type="primary" :loading="submitting" @click="handleSubmit">
          {{ dialogMode === 'create' ? '确认创建' : '保存修改' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.icon-preview-cell {
  display: flex;
  align-items: center;
  gap: 8px;
}

.icon-thumb {
  width: 22px;
  height: 22px;
  border-radius: 4px;
  flex-shrink: 0;
}

.icon-text {
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.muted-text {
  color: var(--el-text-color-secondary);
}
</style>
