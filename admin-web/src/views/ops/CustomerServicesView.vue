<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Delete, Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  deleteCustomerService,
  fetchAgentMentorConfig,
  fetchCustomerServices,
  saveCustomerService,
  updateAgentMentorConfig
} from '@/api/ops'
import type {
  AgentMentorConfig,
  CustomerServiceChannelType,
  OpsCustomerServiceRecord,
  PageResult
} from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<OpsCustomerServiceRecord[]>([])

// 代理专属导师/客服入口配置（Batch 2 商业闭环收口）
const mentorLoading = ref(false)
const mentorSaving = ref(false)
const mentorFormRef = ref<FormInstance>()
const mentorForm = reactive<AgentMentorConfig>({
  enabled: false,
  label: '专属导师一对一扶持',
  url: ''
})

const mentorRules: FormRules = {
  label: [{ required: true, message: '请输入入口按钮文案', trigger: 'blur' }],
  url: [
    {
      validator: (_rule, value: string, callback) => {
        const trimmed = (value || '').trim()
        if (!mentorForm.enabled && !trimmed) {
          callback()
          return
        }
        if (mentorForm.enabled && !trimmed) {
          callback(new Error('启用时请填写专属导师联系链接'))
          return
        }
        if (!/^(https?:|tg:)\/\/.+/i.test(trimmed)) {
          callback(new Error('链接必须以 https://、http:// 或 tg:// 开头'))
          return
        }
        callback()
      },
      trigger: 'blur'
    }
  ]
}

async function loadMentorConfig(): Promise<void> {
  mentorLoading.value = true
  try {
    const res = await fetchAgentMentorConfig()
    if (res) {
      mentorForm.enabled = Boolean(res.enabled)
      mentorForm.label = res.label || '专属导师一对一扶持'
      mentorForm.url = res.url || ''
    }
  } catch {
    // 忽略初始拉取失败
  } finally {
    mentorLoading.value = false
  }
}

async function handleSaveMentorConfig(): Promise<void> {
  if (!mentorFormRef.value) return
  const valid = await mentorFormRef.value.validate().catch(() => false)
  if (!valid) return
  mentorSaving.value = true
  try {
    await updateAgentMentorConfig({
      enabled: mentorForm.enabled,
      label: mentorForm.label.trim(),
      url: (mentorForm.url || '').trim()
    })
    ElMessage.success('代理专属导师入口配置已保存')
    await loadMentorConfig()
  } finally {
    mentorSaving.value = false
  }
}

const query = reactive({
  groupName: '',
  channelType: '' as CustomerServiceChannelType | '',
  status: '' as number | ''
})

const dialogVisible = ref(false)
const submitting = ref(false)
const isEdit = ref(false)
const editId = ref<string | number | null>(null)
const formRef = ref<FormInstance>()

const channelOptions: Array<{ label: string; value: CustomerServiceChannelType }> = [
  { label: 'Telegram', value: 'TELEGRAM' },
  { label: 'WhatsApp', value: 'WHATSAPP' },
  { label: 'LINE', value: 'LINE' },
  { label: '自定义客服 (CUSTOM)', value: 'CUSTOM' }
]

const form = reactive({
  groupName: '',
  serviceName: '',
  channelType: 'TELEGRAM' as CustomerServiceChannelType,
  contactUrl: '',
  sortOrder: 0,
  status: 1
})

const rules: FormRules = {
  groupName: [{ required: true, message: '请输入客服分组名称', trigger: 'blur' }],
  serviceName: [{ required: true, message: '请输入客服名称', trigger: 'blur' }],
  channelType: [{ required: true, message: '请选择渠道类型', trigger: 'change' }],
  contactUrl: [
    { required: true, message: '请输入联系外链或地址', trigger: 'blur' },
    {
      pattern: /^https?:\/\/.+/i,
      message: '请输入以 http:// 或 https:// 开头的有效链接',
      trigger: 'blur'
    }
  ]
}

function channelTagType(type: string): 'primary' | 'success' | 'warning' | 'info' {
  switch (type) {
    case 'TELEGRAM':
      return 'primary'
    case 'WHATSAPP':
      return 'success'
    case 'LINE':
      return 'warning'
    default:
      return 'info'
  }
}

async function loadList(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchCustomerServices({
      groupName: query.groupName.trim() || undefined,
      channelType: query.channelType || undefined,
      status: query.status === '' ? undefined : query.status
    })
    tableData.value = Array.isArray(res)
      ? res
      : extractPageList(res as PageResult<OpsCustomerServiceRecord>)
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  void loadList()
}

function handleReset(): void {
  query.groupName = ''
  query.channelType = ''
  query.status = ''
  void loadList()
}

function openCreate(): void {
  isEdit.value = false
  editId.value = null
  form.groupName = ''
  form.serviceName = ''
  form.channelType = 'TELEGRAM'
  form.contactUrl = ''
  form.sortOrder = 0
  form.status = 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEdit(row: OpsCustomerServiceRecord): void {
  isEdit.value = true
  editId.value = row.id
  form.groupName = row.groupName || ''
  form.serviceName = row.serviceName || ''
  form.channelType = (row.channelType as CustomerServiceChannelType) || 'TELEGRAM'
  form.contactUrl = row.contactUrl || ''
  form.sortOrder = row.sortOrder ?? 0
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
    await saveCustomerService({
      id: isEdit.value && editId.value !== null ? editId.value : undefined,
      groupName: form.groupName.trim(),
      serviceName: form.serviceName.trim(),
      channelType: form.channelType,
      contactUrl: form.contactUrl.trim(),
      sortOrder: form.sortOrder,
      status: form.status
    })
    ElMessage.success(isEdit.value ? '客服配置已更新' : '客服配置已创建')
    dialogVisible.value = false
    await loadList()
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: OpsCustomerServiceRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认删除客服「${row.serviceName}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消'
    })
    await deleteCustomerService(row.id)
    ElMessage.success('客服配置已删除')
    await loadList()
  } catch (error) {
    if (error !== 'cancel') {
      return
    }
  }
}

onMounted(() => {
  void loadList()
  void loadMentorConfig()
})
</script>

<template>
  <div class="space-y-4">
    <div v-loading="mentorLoading" class="page-card">
      <div class="mb-3 flex flex-wrap items-center justify-between gap-2">
        <div>
          <div class="text-sm font-semibold text-slate-900 dark:text-slate-100">
            代理专属导师 / 客服入口配置
          </div>
          <div class="text-xs text-slate-500 dark:text-slate-400">
            开启后将在 H5 推广中心展示专属导师扶持入口按钮，帮助代理快速对接运营团队。
          </div>
        </div>
        <el-tag :type="mentorForm.enabled ? 'success' : 'info'" size="small">
          {{ mentorForm.enabled ? 'H5 已展示' : '已隐藏' }}
        </el-tag>
      </div>
      <el-form
        ref="mentorFormRef"
        :model="mentorForm"
        :rules="mentorRules"
        inline
        class="flex flex-wrap items-end gap-y-2"
      >
        <el-form-item label="启用入口">
          <el-switch v-model="mentorForm.enabled" active-text="开启" inactive-text="关闭" />
        </el-form-item>
        <el-form-item label="展示文案" prop="label">
          <el-input
            v-model="mentorForm.label"
            placeholder="专属导师一对一扶持"
            maxlength="40"
            style="width: 220px"
          />
        </el-form-item>
        <el-form-item label="跳转链接" prop="url">
          <el-input
            v-model="mentorForm.url"
            placeholder="https://t.me/your_mentor"
            maxlength="500"
            style="width: 300px"
          />
        </el-form-item>
        <el-form-item>
          <el-button
            v-perm="'ops:cs:save'"
            type="primary"
            :loading="mentorSaving"
            @click="handleSaveMentorConfig"
          >
            保存导师入口
          </el-button>
        </el-form-item>
      </el-form>
    </div>

    <div class="page-card">
    <div class="search-bar" style="justify-content: space-between">
      <div class="search-bar" style="margin-bottom: 0">
        <el-input
          v-model="query.groupName"
          placeholder="客服分组"
          clearable
          style="width: 180px"
          @keyup.enter="handleSearch"
        />
        <el-select
          v-model="query.channelType"
          placeholder="渠道类型"
          clearable
          style="width: 150px"
          @change="handleSearch"
        >
          <el-option
            v-for="item in channelOptions"
            :key="item.value"
            :label="item.label"
            :value="item.value"
          />
        </el-select>
        <el-select
          v-model="query.status"
          placeholder="状态"
          clearable
          style="width: 120px"
          @change="handleSearch"
        >
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>
      <el-button v-perm="'ops:cs:save'" type="primary" :icon="Plus" @click="openCreate">
        新增客服
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <template #empty>
        <el-empty description="暂无多客服分流配置" />
      </template>
      <el-table-column prop="id" label="ID" width="80" align="center" />
      <el-table-column prop="groupName" label="客服分组" min-width="140" />
      <el-table-column prop="serviceName" label="客服名称" min-width="140" />
      <el-table-column label="渠道类型" width="130" align="center">
        <template #default="{ row }">
          <el-tag :type="channelTagType(row.channelType)" size="small">
            {{ row.channelType }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="联系链接" min-width="240" show-overflow-tooltip>
        <template #default="{ row }">
          <el-link :href="row.contactUrl" target="_blank" type="primary">
            {{ row.contactUrl }}
          </el-link>
        </template>
      </el-table-column>
      <el-table-column prop="sortOrder" label="排序" width="85" align="center">
        <template #default="{ row }">{{ row.sortOrder ?? 0 }}</template>
      </el-table-column>
      <el-table-column label="状态" width="95" align="center">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'info'" size="small">
            {{ row.status === 1 ? '已启用' : '已停用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="175">
        <template #default="{ row }">
          {{ formatDateTime(row.createTime || row.createdAt) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="150" align="center" fixed="right">
        <template #default="{ row }">
          <el-button
            v-perm="'ops:cs:save'"
            type="primary"
            link
            :icon="Edit"
            @click="openEdit(row)"
          >
            编辑
          </el-button>
          <el-button
            v-perm="'ops:cs:save'"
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
      :title="isEdit ? '编辑客服配置' : '新增客服配置'"
      width="520px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="95px">
        <el-form-item label="客服分组" prop="groupName">
          <el-input
            v-model="form.groupName"
            maxlength="50"
            placeholder="如：充值专席 / VIP客服 / 投诉建议"
          />
        </el-form-item>
        <el-form-item label="客服名称" prop="serviceName">
          <el-input v-model="form.serviceName" maxlength="50" placeholder="如：客服小美" />
        </el-form-item>
        <el-form-item label="渠道类型" prop="channelType">
          <el-select v-model="form.channelType" style="width: 100%">
            <el-option
              v-for="item in channelOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="联系链接" prop="contactUrl">
          <el-input
            v-model="form.contactUrl"
            maxlength="500"
            placeholder="https://t.me/xxx 或 https://wa.me/xxx"
          />
        </el-form-item>
        <el-form-item label="排序权重">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="启用状态">
          <el-radio-group v-model="form.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
    </div>
  </div>
</template>
