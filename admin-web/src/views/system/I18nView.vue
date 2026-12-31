<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Delete, Download, Edit, Plus, Refresh, Search, Upload } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  deleteI18nMessage,
  exportI18nMessages,
  fetchI18nMessages,
  importI18nMessages,
  saveI18nMessage
} from '@/api/system'
import type { PageResult, SysI18nMessageRecord } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'
import { useSiteBrandStore } from '@/stores/siteBrand'
import { getTimezoneBadge } from '@/utils/datetime'

const siteBrandStore = useSiteBrandStore()

interface ExtraLangMeta {
  code: string
  label: string
}

const EXTRA_LANGS: ExtraLangMeta[] = [
  { code: 'pt-BR', label: '巴西葡语 (pt-BR)' },
  { code: 'vi-VN', label: '越南语 (vi-VN)' },
  { code: 'hi-IN', label: '印地语 (hi-IN)' }
]

const ALL_LOCALES = [
  { code: 'zh-CN', label: '简体中文 (zh-CN)' },
  { code: 'en-US', label: '英文 (en-US)' },
  ...EXTRA_LANGS
]

type ExtendedI18nRecord = SysI18nMessageRecord & { translationsJson?: string | null }

const loading = ref(false)
const tableData = ref<ExtendedI18nRecord[]>([])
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

const importDialogVisible = ref(false)
const importSubmitting = ref(false)
const importForm = reactive({
  locale: 'pt-BR',
  moduleName: 'common',
  jsonText: '{\n  "home.brandTag": "Entretenimento Premium"\n}'
})
const exportLocale = ref('pt-BR')

const moduleSuggestions = ['common', 'home', 'auth', 'wallet', 'game', 'profile', 'activity']

const form = reactive({
  moduleName: 'common',
  msgKey: '',
  zhCn: '',
  enUs: '',
  translations: {
    'pt-BR': '',
    'vi-VN': '',
    'hi-IN': ''
  } as Record<string, string>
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
  ]
}

function parseExtraTranslations(raw?: string | null): Record<string, string> {
  if (!raw) return {}
  try {
    const parsed = JSON.parse(raw)
    return parsed && typeof parsed === 'object' ? (parsed as Record<string, string>) : {}
  } catch {
    return {}
  }
}

function countExtraLangs(row: ExtendedI18nRecord): string[] {
  const map = parseExtraTranslations(row.translationsJson)
  return Object.entries(map)
    .filter(([, v]) => Boolean(v && String(v).trim()))
    .map(([k]) => k)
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
      tableData.value = res as ExtendedI18nRecord[]
      total.value = res.length
    } else {
      const pageRes = res as PageResult<SysI18nMessageRecord>
      tableData.value = extractPageList(pageRes) as ExtendedI18nRecord[]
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

function resetExtraForm(): void {
  for (const l of EXTRA_LANGS) {
    form.translations[l.code] = ''
  }
}

function openCreate(): void {
  isEdit.value = false
  editId.value = null
  form.moduleName = 'common'
  form.msgKey = ''
  form.zhCn = ''
  form.enUs = ''
  resetExtraForm()
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEdit(row: ExtendedI18nRecord): void {
  isEdit.value = true
  editId.value = row.id
  form.moduleName = row.moduleName || 'common'
  form.msgKey = row.msgKey || ''
  form.zhCn = row.zhCn || ''
  form.enUs = row.enUs || ''
  resetExtraForm()
  const extra = parseExtraTranslations(row.translationsJson)
  for (const l of EXTRA_LANGS) {
    form.translations[l.code] = extra[l.code] || ''
  }
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function submitForm(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  const cleanTranslations: Record<string, string> = {}
  for (const [k, v] of Object.entries(form.translations)) {
    if (v && v.trim()) cleanTranslations[k] = v.trim()
  }

  submitting.value = true
  try {
    await saveI18nMessage({
      id: isEdit.value && editId.value !== null ? editId.value : undefined,
      moduleName: form.moduleName.trim(),
      msgKey: form.msgKey.trim(),
      zhCn: form.zhCn.trim(),
      enUs: form.enUs.trim(),
      translations: cleanTranslations
    } as Parameters<typeof saveI18nMessage>[0])
    ElMessage.success(isEdit.value ? '多语言词条已更新' : '多语言词条已创建')
    dialogVisible.value = false
    await loadList()
  } finally {
    submitting.value = false
  }
}

async function handleExport(): Promise<void> {
  const data = await exportI18nMessages(exportLocale.value)
  const blob = new Blob([JSON.stringify(data || {}, null, 2)], { type: 'application/json;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const a = document.createElement('a')
  a.href = url
  a.download = `i18n-${exportLocale.value}.json`
  a.click()
  URL.revokeObjectURL(url)
  ElMessage.success(`已导出 ${exportLocale.value} 语言包（${Object.keys(data || {}).length} 条）`)
}

async function handleImportSubmit(): Promise<void> {
  let entries: Record<string, string>
  try {
    const parsed = JSON.parse(importForm.jsonText)
    if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
      throw new Error('JSON 必须是键值对对象')
    }
    entries = parsed as Record<string, string>
  } catch (err) {
    ElMessage.warning(`JSON 格式不正确：${(err as Error).message}`)
    return
  }

  if (Object.keys(entries).length === 0) {
    ElMessage.warning('导入词条不能为空')
    return
  }

  importSubmitting.value = true
  try {
    const res = await importI18nMessages({
      locale: importForm.locale,
      moduleName: importForm.moduleName.trim() || 'common',
      entries
    })
    ElMessage.success(`导入成功：新增 ${res.created} 条，更新 ${res.updated} 条`)
    importDialogVisible.value = false
    await loadList()
  } finally {
    importSubmitting.value = false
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
    if (error !== 'cancel') return
  }
}

onMounted(() => {
  void loadList()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar" style="justify-content: space-between; flex-wrap: wrap; gap: 8px">
      <div class="search-bar" style="margin-bottom: 0">
        <el-input
          v-model="query.keyword"
          placeholder="搜索词条 Key / 各语种译文"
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
          style="width: 150px"
          @change="handleSearch"
        >
          <el-option v-for="m in moduleSuggestions" :key="m" :label="m" :value="m" />
        </el-select>
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>

      <div class="flex flex-wrap items-center gap-2">
        <el-select v-model="exportLocale" style="width: 155px" size="default">
          <el-option v-for="l in ALL_LOCALES" :key="l.code" :label="l.label" :value="l.code" />
        </el-select>
        <el-button :icon="Download" @click="handleExport">导出 JSON</el-button>
        <el-button v-perm="'system:i18n:save'" :icon="Upload" @click="importDialogVisible = true">
          导入 JSON
        </el-button>
        <el-button v-perm="'system:i18n:save'" type="primary" :icon="Plus" @click="openCreate">
          新增词条
        </el-button>
      </div>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <template #empty>
        <el-empty description="暂无动态多语言词条" />
      </template>
      <el-table-column prop="id" label="ID" width="70" align="center" />
      <el-table-column label="模块" width="110" align="center">
        <template #default="{ row }">
          <el-tag size="small" type="info">{{ row.moduleName || 'common' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="msgKey" label="词条 Key" min-width="190" show-overflow-tooltip />
      <el-table-column prop="zhCn" label="简体中文 (zh-CN)" min-width="180" show-overflow-tooltip />
      <el-table-column prop="enUs" label="英文 (en-US)" min-width="180" show-overflow-tooltip />
      <el-table-column label="扩展语种" min-width="150">
        <template #default="{ row }">
          <div class="flex flex-wrap gap-1">
            <el-tag v-for="lang in countExtraLangs(row)" :key="lang" size="small" type="success" effect="plain">
              {{ lang }}
            </el-tag>
            <span v-if="countExtraLangs(row).length === 0" class="text-xs text-slate-400">—</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column width="180">
        <template #header>
          <span class="inline-flex items-center gap-1">
            更新时间
            <el-tag size="small" type="info" effect="plain">
              {{ getTimezoneBadge(siteBrandStore.timezone) }}
            </el-tag>
          </span>
        </template>
        <template #default="{ row }">
          {{ formatDateTime(row.updateTime || row.updatedAt || row.createTime || row.createdAt) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="140" align="center" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'system:i18n:save'" type="primary" link :icon="Edit" @click="openEdit(row)">
            编辑
          </el-button>
          <el-button v-perm="'system:i18n:save'" type="danger" link :icon="Delete" @click="handleDelete(row)">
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
      width="620px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="140px">
        <el-form-item label="所属模块" prop="moduleName">
          <el-select v-model="form.moduleName" filterable allow-create default-first-option style="width: 100%">
            <el-option v-for="m in moduleSuggestions" :key="m" :label="m" :value="m" />
          </el-select>
        </el-form-item>
        <el-form-item label="词条 Key" prop="msgKey">
          <el-input v-model="form.msgKey" :disabled="isEdit" maxlength="120" placeholder="如：home.brandTag" />
        </el-form-item>
        <el-form-item label="简体中文 (zh-CN)">
          <el-input v-model="form.zhCn" maxlength="500" placeholder="简体中文翻译" />
        </el-form-item>
        <el-form-item label="英文 (en-US)">
          <el-input v-model="form.enUs" maxlength="500" placeholder="English translation" />
        </el-form-item>
        <el-divider content-position="left">出海扩展语种（选填）</el-divider>
        <el-form-item v-for="lang in EXTRA_LANGS" :key="lang.code" :label="lang.label">
          <el-input v-model="form.translations[lang.code]" maxlength="500" :placeholder="`${lang.label} 译文`" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="importDialogVisible" title="批量导入 JSON 语言包" width="580px" destroy-on-close>
      <el-form label-width="100px">
        <el-form-item label="目标语种">
          <el-select v-model="importForm.locale" style="width: 100%">
            <el-option v-for="l in ALL_LOCALES" :key="l.code" :label="l.label" :value="l.code" />
          </el-select>
        </el-form-item>
        <el-form-item label="默认模块">
          <el-select v-model="importForm.moduleName" filterable allow-create style="width: 100%">
            <el-option v-for="m in moduleSuggestions" :key="m" :label="m" :value="m" />
          </el-select>
        </el-form-item>
        <el-form-item label="JSON 内容">
          <el-input
            v-model="importForm.jsonText"
            type="textarea"
            :rows="10"
            placeholder='{"home.brandTag": "Entretenimento Premium"}'
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="importDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="importSubmitting" @click="handleImportSubmit">开始导入</el-button>
      </template>
    </el-dialog>
  </div>
</template>
