<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  batchUpdateThirdCatalogStatus,
  createThirdGameCatalog,
  fetchGameCategories,
  fetchGameProviders,
  fetchThirdCatalog,
  updateThirdCatalogStatus,
  updateThirdGameCatalog
} from '@/api/game'
import BatchResultDialog from '@/components/BatchResultDialog.vue'
import type {
  BatchActionResultVO,
  GameCategoryRecord,
  GameProviderRecord,
  PageResult,
  ThirdGameCatalogRecord
} from '@/types/api'
import { extractPageList } from '@/utils/format'

const loading = ref(false)
const batchLoading = ref(false)
const actionId = ref<string | number | null>(null)
const tableData = ref<ThirdGameCatalogRecord[]>([])
const selectedRows = ref<ThirdGameCatalogRecord[]>([])
const batchResultVisible = ref(false)
const batchResult = ref<BatchActionResultVO | null>(null)
const categoryOptions = ref<GameCategoryRecord[]>([])
const providerOptions = ref<GameProviderRecord[]>([])

const query = reactive({
  categoryCode: '',
  providerCode: '',
  keyword: ''
})

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const submitting = ref(false)
const formRef = ref<FormInstance>()

const form = reactive({
  id: '' as string | number,
  gameCode: '',
  externalGameId: '',
  gameName: '',
  categoryCode: '',
  providerCode: '',
  coverUrl: '',
  supportDemo: 1,
  sortOrder: 0,
  status: 1
})

const rules: FormRules = {
  gameCode: [{ required: true, message: '请输入游戏编码', trigger: 'blur' }],
  gameName: [{ required: true, message: '请输入游戏名称', trigger: 'blur' }],
  categoryCode: [{ required: true, message: '请选择游戏大类', trigger: 'change' }],
  providerCode: [{ required: true, message: '请选择游戏厂商', trigger: 'change' }],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }]
}

function extractList<T>(res: T[] | PageResult<T>): T[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function statusMeta(status: number): { text: string; type: 'success' | 'danger' } {
  return status === 1
    ? { text: '正常', type: 'success' }
    : { text: '维护中', type: 'danger' }
}

async function loadMetaOptions(): Promise<void> {
  const [catRes, provRes] = await Promise.all([
    fetchGameCategories().catch(() => [] as GameCategoryRecord[]),
    fetchGameProviders().catch(() => [] as GameProviderRecord[])
  ])
  categoryOptions.value = extractList(catRes)
  providerOptions.value = extractList(provRes)
}

async function loadCatalog(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchThirdCatalog({
      categoryCode: query.categoryCode.trim() || undefined,
      providerCode: query.providerCode.trim() || undefined,
      keyword: query.keyword.trim() || undefined
    })
    tableData.value = extractList(res)
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  void loadCatalog()
}

function handleReset(): void {
  query.categoryCode = ''
  query.providerCode = ''
  query.keyword = ''
  void loadCatalog()
}

async function openCreateDialog(): Promise<void> {
  if (categoryOptions.value.length === 0 || providerOptions.value.length === 0) {
    await loadMetaOptions()
  }
  dialogMode.value = 'create'
  form.id = ''
  form.gameCode = ''
  form.externalGameId = ''
  form.gameName = ''
  form.categoryCode = ''
  form.providerCode = ''
  form.coverUrl = ''
  form.supportDemo = 1
  form.sortOrder = 0
  form.status = 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function openEditDialog(row: ThirdGameCatalogRecord): Promise<void> {
  if (categoryOptions.value.length === 0 || providerOptions.value.length === 0) {
    await loadMetaOptions()
  }
  dialogMode.value = 'edit'
  form.id = row.id
  form.gameCode = row.gameCode
  form.externalGameId = row.externalGameId || ''
  form.gameName = row.gameName
  form.categoryCode = row.categoryCode
  form.providerCode = row.providerCode
  form.coverUrl = row.coverUrl || ''
  form.supportDemo = row.supportDemo === true || row.supportDemo === 1 ? 1 : 0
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
    const payload = {
      gameCode: form.gameCode.trim(),
      externalGameId: form.externalGameId.trim() || undefined,
      gameName: form.gameName.trim(),
      categoryCode: form.categoryCode,
      providerCode: form.providerCode,
      coverUrl: form.coverUrl.trim() || undefined,
      supportDemo: form.supportDemo,
      sortOrder: Number(form.sortOrder) || 0,
      status: form.status
    }
    if (dialogMode.value === 'create') {
      await createThirdGameCatalog(payload)
      ElMessage.success('新增游戏成功')
    } else {
      await updateThirdGameCatalog(form.id, payload)
      ElMessage.success('游戏信息更新成功')
    }
    dialogVisible.value = false
    await loadCatalog()
  } finally {
    submitting.value = false
  }
}

async function handleToggleStatus(row: ThirdGameCatalogRecord): Promise<void> {
  const nextStatus = row.status === 1 ? 0 : 1
  const nextText = nextStatus === 1 ? '正常' : '维护中'

  try {
    await ElMessageBox.confirm(
      `确认将游戏【${row.gameName}】（${row.gameCode}）切换为「${nextText}」状态吗？`,
      '切换游戏状态',
      { confirmButtonText: '确认切换', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }

  actionId.value = row.id
  try {
    await updateThirdCatalogStatus(row.id, { status: nextStatus })
    ElMessage.success(`【${row.gameName}】已切换为${nextText}`)
    await loadCatalog()
  } finally {
    actionId.value = null
  }
}

function handleSelectionChange(rows: ThirdGameCatalogRecord[]): void {
  selectedRows.value = rows
}

async function handleBatchStatus(status: 0 | 1): Promise<void> {
  const ids = selectedRows.value.map((r) => r.id)
  if (ids.length === 0) {
    ElMessage.warning('请先勾选要操作的游戏')
    return
  }
  const label = status === 1 ? '批量上架（恢复正常）' : '批量下架（设为维护中）'
  try {
    await ElMessageBox.confirm(
      `确认对所选 ${ids.length} 款游戏执行「${label}」吗？`,
      label,
      { confirmButtonText: '确认执行', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }
  batchLoading.value = true
  try {
    batchResult.value = await batchUpdateThirdCatalogStatus({ ids, status })
    batchResultVisible.value = true
    selectedRows.value = []
    await loadCatalog()
  } finally {
    batchLoading.value = false
  }
}

onMounted(() => {
  void Promise.all([loadMetaOptions(), loadCatalog()])
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-select
        v-model="query.categoryCode"
        placeholder="游戏大类"
        clearable
        filterable
        style="width: 180px"
      >
        <el-option
          v-for="item in categoryOptions"
          :key="item.categoryCode"
          :label="`${item.categoryName} (${item.categoryCode})`"
          :value="item.categoryCode"
        />
      </el-select>
      <el-select
        v-model="query.providerCode"
        placeholder="游戏厂商"
        clearable
        filterable
        style="width: 180px"
      >
        <el-option
          v-for="item in providerOptions"
          :key="item.providerCode"
          :label="`${item.providerName} (${item.providerCode})`"
          :value="item.providerCode"
        />
      </el-select>
      <el-input
        v-model="query.keyword"
        placeholder="游戏名称 / 编码"
        clearable
        style="width: 210px"
        @keyup.enter="handleSearch"
      />
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button v-perm="'game:catalog:save'" type="success" :icon="Plus" @click="openCreateDialog">
        新增游戏
      </el-button>
    </div>

    <div
      v-if="selectedRows.length > 0"
      class="mb-3 flex flex-wrap items-center gap-2 rounded-lg border border-blue-200 bg-blue-50 px-3 py-2 text-sm dark:border-blue-800/60 dark:bg-blue-950/30"
    >
      <span class="text-slate-700 dark:text-slate-200">
        已选 <strong>{{ selectedRows.length }}</strong> 款游戏
      </span>
      <el-button
        v-perm="'game:catalog:status'"
        type="success"
        size="small"
        :loading="batchLoading"
        @click="handleBatchStatus(1)"
      >
        批量上架
      </el-button>
      <el-button
        v-perm="'game:catalog:status'"
        type="danger"
        size="small"
        :loading="batchLoading"
        @click="handleBatchStatus(0)"
      >
        批量下架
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
      <el-table-column prop="sortOrder" label="排序" width="85" align="center">
        <template #default="{ row }">{{ row.sortOrder ?? '-' }}</template>
      </el-table-column>
      <el-table-column prop="gameCode" label="游戏编码" min-width="140" />
      <el-table-column prop="externalGameId" label="三方游戏 ID" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">{{ row.externalGameId || '-' }}</template>
      </el-table-column>
      <el-table-column prop="gameName" label="游戏名称" min-width="160" />
      <el-table-column prop="providerCode" label="游戏厂商" width="120" />
      <el-table-column prop="categoryCode" label="游戏分类" width="120">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">
            {{ ({ CRASH: '快开爆破', SLOT: '电子老虎机', SLOTS: '电子老虎机', MINES: '扫雷益智', FISHING: '捕鱼达人', LOTTERY: '自研彩票', LIVE: '真人视讯', SPORTS: '体育竞技', CHESS: '棋牌桌面', TABLE: '棋牌桌面' } as Record<string, string>)[(row.categoryCode || '').toUpperCase()] || row.categoryCode }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="支持试玩" width="95" align="center">
        <template #default="{ row }">
          <el-tag :type="row.supportDemo === true || row.supportDemo === 1 ? 'success' : 'info'" size="small">
            {{ row.supportDemo === true || row.supportDemo === 1 ? '支持' : '否' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="当前状态" width="110">
        <template #default="{ row }">
          <el-tag :type="statusMeta(row.status).type" size="small">
            {{ statusMeta(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="210" fixed="right">
        <template #default="{ row }">
          <el-button
            v-perm="'game:catalog:save'"
            type="primary"
            link
            :icon="Edit"
            @click="openEditDialog(row)"
          >
            编辑
          </el-button>
          <el-button
            v-perm="'game:catalog:status'"
            :type="row.status === 1 ? 'danger' : 'success'"
            link
            :loading="actionId === row.id"
            @click="handleToggleStatus(row)"
          >
            {{ row.status === 1 ? '设为维护中' : '恢复正常' }}
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增三方游戏' : '编辑三方游戏'"
      width="500px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="102px">
        <el-form-item label="游戏编码" prop="gameCode">
          <el-input
            v-model="form.gameCode"
            :disabled="dialogMode === 'edit'"
            placeholder="请输入唯一游戏编码"
            clearable
          />
        </el-form-item>
        <el-form-item label="三方游戏 ID" prop="externalGameId">
          <el-input
            v-model="form.externalGameId"
            placeholder="厂商侧真实游戏 ID（如 pg-mahjong-ways）"
            clearable
          />
        </el-form-item>
        <el-form-item label="游戏名称" prop="gameName">
          <el-input v-model="form.gameName" placeholder="请输入游戏名称" clearable />
        </el-form-item>
        <el-form-item label="游戏大类" prop="categoryCode">
          <el-select
            v-model="form.categoryCode"
            placeholder="请选择游戏大类"
            filterable
            style="width: 100%"
          >
            <el-option
              v-for="item in categoryOptions"
              :key="item.categoryCode"
              :label="`${item.categoryName} (${item.categoryCode})`"
              :value="item.categoryCode"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="游戏厂商" prop="providerCode">
          <el-select
            v-model="form.providerCode"
            placeholder="请选择游戏厂商"
            filterable
            style="width: 100%"
          >
            <el-option
              v-for="item in providerOptions"
              :key="item.providerCode"
              :label="`${item.providerName} (${item.providerCode})`"
              :value="item.providerCode"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="封面图 URL" prop="coverUrl">
          <el-input v-model="form.coverUrl" placeholder="可选封面图片链接" clearable />
        </el-form-item>
        <el-form-item label="支持试玩" prop="supportDemo">
          <el-radio-group v-model="form.supportDemo">
            <el-radio :value="1">支持试玩 (DEMO)</el-radio>
            <el-radio :value="0">仅真钱</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="排序" prop="sortOrder">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" style="width: 100%" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">正常</el-radio>
            <el-radio :value="0">维护中</el-radio>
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

    <BatchResultDialog
      v-model="batchResultVisible"
      title="游戏目录批量上下架结果"
      :result="batchResult"
    />
  </div>
</template>
