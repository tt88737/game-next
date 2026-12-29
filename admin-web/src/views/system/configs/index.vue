<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { createSystemConfig, fetchSystemConfigs, updateSystemConfig } from '@/api/system'
import type { SysConfigRecord } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<SysConfigRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  keyword: '',
  configGroup: ''
})

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const submitting = ref(false)
const formRef = ref<FormInstance>()

const form = reactive({
  id: '' as string | number,
  configKey: '',
  configName: '',
  configValue: '',
  configGroup: 'general',
  remark: ''
})

const rules: FormRules = {
  configKey: [{ required: true, message: '请输入参数键名（如 site.name）', trigger: 'blur' }],
  configName: [{ required: true, message: '请输入参数名称', trigger: 'blur' }],
  configValue: [{ required: true, message: '请输入参数值', trigger: 'blur' }]
}

const groupOptions = [
  { label: '基础设置 (general)', value: 'general' },
  { label: '财务设置 (finance)', value: 'finance' },
  { label: '活动设置 (activity)', value: 'activity' },
  { label: '游戏设置 (game)', value: 'game' }
]

async function loadConfigs(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchSystemConfigs({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      keyword: query.keyword.trim() || undefined,
      configGroup: query.configGroup.trim() || undefined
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
  void loadConfigs()
}

function handleReset(): void {
  query.keyword = ''
  query.configGroup = ''
  query.pageNo = 1
  void loadConfigs()
}

function openCreateDialog(): void {
  dialogMode.value = 'create'
  form.id = ''
  form.configKey = ''
  form.configName = ''
  form.configValue = ''
  form.configGroup = 'general'
  form.remark = ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEditDialog(row: SysConfigRecord): void {
  dialogMode.value = 'edit'
  form.id = row.id
  form.configKey = row.configKey
  form.configName = row.configName
  form.configValue = row.configValue
  form.configGroup = row.configGroup || 'general'
  form.remark = row.remark || ''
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
      await createSystemConfig({
        configKey: form.configKey.trim(),
        configName: form.configName.trim(),
        configValue: form.configValue,
        configGroup: form.configGroup.trim() || undefined,
        remark: form.remark.trim() || undefined
      })
      ElMessage.success('新增系统参数成功')
    } else {
      await updateSystemConfig(form.id, {
        configName: form.configName.trim(),
        configValue: form.configValue,
        configGroup: form.configGroup.trim() || undefined,
        remark: form.remark.trim() || undefined
      })
      ElMessage.success('系统参数更新成功')
    }
    dialogVisible.value = false
    await loadConfigs()
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void loadConfigs()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.keyword"
        placeholder="搜索参数键名或名称"
        clearable
        style="width: 240px"
        @keyup.enter="handleSearch"
      />
      <el-select
        v-model="query.configGroup"
        placeholder="参数分组"
        clearable
        filterable
        allow-create
        style="width: 180px"
      >
        <el-option
          v-for="item in groupOptions"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button v-perm="'system:config:create'" type="success" :icon="Plus" @click="openCreateDialog">
        新增参数
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="id" label="ID" width="70" />
      <el-table-column prop="configKey" label="参数键名" min-width="160" />
      <el-table-column prop="configName" label="参数名称" min-width="120" />
      <el-table-column prop="configValue" label="参数值" min-width="110" show-overflow-tooltip />
      <el-table-column label="分组" width="110">
        <template #default="{ row }">
          <el-tag v-if="row.configGroup" size="small" type="info" effect="plain">
            {{ ({ general: '常规配置', finance: '财务资金', activity: '活动营销', game: '游戏配置', system: '系统安全' } as Record<string, string>)[row.configGroup] || row.configGroup }}
          </el-tag>
          <span v-else>-</span>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注说明" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.remark || '-' }}
        </template>
      </el-table-column>
      <el-table-column label="更新时间" width="165">
        <template #default="{ row }">
          {{ formatDateTime(row.updateTime || row.createTime) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="85" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'system:config:edit'" type="primary" link :icon="Edit" @click="openEditDialog(row)">
            编辑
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
        @current-change="loadConfigs"
        @size-change="loadConfigs"
      />
    </div>

    <!-- 新增/编辑系统参数弹窗 -->
    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增系统参数' : '编辑系统参数'"
      width="500px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="参数键名" prop="configKey">
          <el-input
            v-model="form.configKey"
            :disabled="dialogMode === 'edit'"
            placeholder="如 site.name"
          />
        </el-form-item>
        <el-form-item label="参数名称" prop="configName">
          <el-input v-model="form.configName" placeholder="如 站点名称" />
        </el-form-item>
        <el-form-item label="参数值" prop="configValue">
          <el-input
            v-model="form.configValue"
            type="textarea"
            :rows="3"
            placeholder="请输入参数值"
          />
        </el-form-item>
        <el-form-item label="参数分组" prop="configGroup">
          <el-select
            v-model="form.configGroup"
            filterable
            allow-create
            placeholder="请选择或输入分组"
            style="width: 100%"
          >
            <el-option
              v-for="item in groupOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="备注说明" prop="remark">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            placeholder="请输入参数说明（可选）"
          />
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
