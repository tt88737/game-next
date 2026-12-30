<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Delete, Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { deleteI18nMessage, fetchI18nMessages, saveI18nMessage } from '@/api/system'
import type { PageResult, SysI18nMessageRecord } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<SysI18nMessageRecord[]>([])
const total = ref(0)

const query = reactive({
  keyword: '',
  moduleName: '',
  page: 1,
  size: 15
})

const dialogVisible = ref(false)
const submitting = ref(false)
const isEdit = ref(false)
const editId = ref<string | number | null>(null)
const formRef = ref<FormInstance>()

const moduleSuggestions = ['common', 'home', 'auth', 'wallet', 'game', 'profile', 'activity']

const form = reactive({
  moduleName: 'common',
  msgKey: '',
  zhCn: '',
  enUs: ''
})

const rules: FormRules = {
  moduleName: [{ required: true, message: '请输入或选择所属模块', trigger: 'change' }],
  msgKey: [
    { required: true, message: '请输入词条 Key', trigger: 'blur' },
    {
      pattern: /^[A-Za-z0-9_.-]{2,120}$/,
      message: '词条 Key 仅支持字母、数字、点、下划线和中划线',
      trigger: 'blur'
    }
  ],
  zhCn: [{ required: true, message: '请输入简体中文文案', trigger: 'blur' }],
  enUs: [{ required: true, message: '请输入英文文案', trigger: 'blur' }]
}

async function loadList(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchI18nMessages({
      keyword: query.keyword.trim() || undefined,
      moduleName: query.moduleName.trim() || undefined,
      page: query.page,
      size: query.size
    })
    if (Array.isArray(res)) {
      tableData.value = res
      total.value = res.length
    } else {
      const pageRes = res as PageResult<SysI18nMessageRecord>
      tableData.value = extractPageList(pageRes)
      total.value = pageRes.total ?? tableData.value.length
    }
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.page = 1
  void loadList()
}

function handleReset(): void {
  query.keyword = ''
  query.moduleName = ''
  query.page = 1
  void loadList()
}

function openCreate(): void {
  isEdit.value = false
  editId.value = null
  form.moduleName = 'common'
  form.msgKey = ''
  form.zhCn = ''
  form.enUs = ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEdit(row: SysI18nMessageRecord): void {
  isEdit.value = true
  editId.value = row.id
  form.moduleName = row.moduleName || 'common'
  form.msgKey = row.msgKey || ''
  form.zhCn = row.zhCn || ''
  form.enUs = row.enUs || ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function submitForm(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    await saveI18nMessage({
      id: isEdit.value && editId.value !== null ? editId.value : undefined,
      moduleName: form.moduleName.trim(),
      msgKey: form.msgKey.trim(),
      zhCn: form.zhCn.trim(),
      enUs: form.enUs.trim()
    })
    ElMessage.success(isEdit.value ? '多语言词条已更新' : '多语言词条已创建')
    dialogVisible.value = false
    await loadList()
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: SysI18nMessageRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认删除词条「${row.msgKey}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消'
    })
    await deleteI18nMessage(row.id)
    ElMessage.success('词条已删除')
    await loadList()
  } catch (error) {
    if (error !== 'cancel') {
      return
    }
  }
}

onMounted(() => {
  void loadList()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar" style="justify-content: space-between">
      <div class="search-bar" style="margin-bottom: 0">
        <el-input
          v-model="query.keyword"
          placeholder="搜索词条 Key / 中文 / 英文"
          clearable
          style="width: 240px"
          @keyup.enter="handleSearch"
        />
        <el-select
          v-model="query.moduleName"
          placeholder="所属模块"
          clearable
          filterable
          allow-create
          style="width: 160px"
          @change="handleSearch"
        >
          <el-option v-for="m in moduleSuggestions" :key="m" :label="m" :value="m" />
        </el-select>
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>
      <el-button v-perm="'system:i18n:save'" type="primary" :icon="Plus" @click="openCreate">
        新增词条
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <template #empty>
        <el-empty description="暂无动态多语言词条" />
      </template>
      <el-table-column prop="id" label="ID" width="80" align="center" />
      <el-table-column label="模块" width="120" align="center">
        <template #default="{ row }">
          <el-tag size="small" type="info">
            {{ ({ common: '通用', home: '首页', profile: '个人中心', activity: '活动', mall: '商城', lottery: '彩票', finance: '财务', auth: '登录认证' } as Record<string, string>)[row.moduleName || 'common'] || row.moduleName || '通用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="msgKey" label="词条 Key" min-width="200" show-overflow-tooltip />
      <el-table-column prop="zhCn" label="简体中文 (zh-CN)" min-width="220" show-overflow-tooltip />
      <el-table-column prop="enUs" label="英文 (en-US)" min-width="220" show-overflow-tooltip />
      <el-table-column label="更新时间" width="175">
        <template #default="{ row }">
          {{ formatDateTime(row.updateTime || row.updatedAt || row.createTime || row.createdAt) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            v-perm="'system:i18n:save'"
            type="primary"
            link
            :icon="Edit"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-perm="'system:i18n:save'"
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

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.page"
        v-model:page-size="query.size"
        :total="total"
        :page-sizes="[15, 30, 50, 100]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadList"
        @size-change="loadList"
      />
    </div>

    <el-dialog
      v-model="dialogVisible"
      :title="isEdit ? '编辑多语言词条' : '新增多语言词条'"
      width="560px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="110px">
        <el-form-item label="所属模块" prop="moduleName">
          <el-select
            v-model="form.moduleName"
            filterable
            allow-create
            default-first-option
            placeholder="请选择或输入模块名"
            style="width: 100%"
          >
            <el-option v-for="m in moduleSuggestions" :key="m" :label="m" :value="m" />
          </el-select>
        </el-form-item>
        <el-form-item label="词条 Key" prop="msgKey">
          <el-input
            v-model="form.msgKey"
            :disabled="isEdit"
            maxlength="120"
            placeholder="如：home.welcomeTitle"
          />
        </el-form-item>
        <el-form-item label="简体中文" prop="zhCn">
          <el-input
            v-model="form.zhCn"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="请输入简体中文翻译"
          />
        </el-form-item>
        <el-form-item label="英文" prop="enUs">
          <el-input
            v-model="form.enUs"
            type="textarea"
            :rows="2"
            maxlength="500"
            show-word-limit
            placeholder="请输入英文翻译"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
