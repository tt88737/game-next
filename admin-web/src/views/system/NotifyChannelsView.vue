<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Edit, Plus, Promotion, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import {
  fetchNotifyChannels,
  fetchNotifyLogs,
  saveNotifyChannel,
  testNotifyChannel
} from '@/api/system'
import type {
  NotifyChannelType,
  PageResult,
  SysNotifyChannelRecord,
  SysNotifyLogRecord
} from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const activeTab = ref<'channels' | 'logs'>('channels')

const channelTypeOptions: Array<{ label: string; value: NotifyChannelType }> = [
  { label: '短信通道 (SMS)', value: 'SMS' },
  { label: '邮件通道 (EMAIL)', value: 'EMAIL' },
  { label: 'Telegram Bot (TG_BOT)', value: 'TG_BOT' }
]

const CONFIG_TEMPLATES: Record<string, { label: string; channelType: NotifyChannelType; json: Record<string, unknown> }> = {
  SMS_BUKA: {
    label: '不卡国际短信 (buka)',
    channelType: 'SMS',
    json: {
      provider: 'buka',
      endpoint: 'https://api.onbuka.com/v3/sendSms',
      apiKey: '',
      apiSecret: '',
      appId: ''
    }
  },
  SMS_ALIYUN: {
    label: '阿里云短信模板',
    channelType: 'SMS',
    json: {
      provider: 'aliyun',
      accessKeyId: '',
      accessKeySecret: '',
      signName: 'GameNext',
      templateCode: 'SMS_123456789',
      endpoint: 'dysmsapi.aliyuncs.com'
    }
  },
  SMS_TWILIO: {
    label: 'Twilio 短信模板',
    channelType: 'SMS',
    json: {
      provider: 'twilio',
      accountSid: '',
      authToken: '',
      from: '+15005550006'
    }
  },
  SMS_CUSTOM_HTTP: {
    label: 'HTTP 短信模板',
    channelType: 'SMS',
    json: {
      provider: 'custom_http',
      url: 'https://sms.example.com/send',
      method: 'POST',
      apiKey: '',
      sender: 'GameNext'
    }
  },
  EMAIL_ALIYUN_DM: {
    label: '阿里云邮件推送 API (aliyun_dm)',
    channelType: 'EMAIL',
    json: {
      provider: 'aliyun_dm',
      endpoint: 'https://dm.aliyuncs.com/',
      accessKeyId: '',
      accessKeySecret: '',
      accountName: 'noreply@example.com',
      fromAlias: 'GameNext',
      regionId: 'cn-hangzhou'
    }
  },
  EMAIL_SMTP: {
    label: 'SMTP 邮件模板',
    channelType: 'EMAIL',
    json: {
      host: 'smtp.example.com',
      port: 587,
      username: 'noreply@example.com',
      password: '',
      from: 'GameNext <noreply@example.com>',
      starttls: true,
      ssl: false
    }
  },
  TG_BOT: {
    label: 'TG Bot 模板',
    channelType: 'TG_BOT',
    json: {
      apiBase: 'https://api.telegram.org',
      botToken: '',
      defaultChatId: '-1001234567890'
    }
  }
}

function applyConfigTemplate(key: string): void {
  const tpl = CONFIG_TEMPLATES[key]
  if (!tpl) return
  if (!isEdit.value) {
    editForm.channelType = tpl.channelType
  }
  editForm.configJson = JSON.stringify(tpl.json, null, 2)
  ElMessage.success(`已填充「${tpl.label}」`)
}

function channelTypeLabel(type?: string): string {
  if (type === 'SMS') return '短信 (SMS)'
  if (type === 'EMAIL') return '邮件 (EMAIL)'
  if (type === 'TG_BOT' || type === 'TELEGRAM') return 'TG Bot'
  return type || '-'
}

// ==================== Tab 1: 通道配置 ====================
const channelsLoading = ref(false)
const channelList = ref<SysNotifyChannelRecord[]>([])

const editDialogVisible = ref(false)
const editSubmitting = ref(false)
const isEdit = ref(false)
const currentChannelId = ref<string | number | null>(null)
const editFormRef = ref<FormInstance>()

const editForm = reactive({
  channelType: 'SMS' as NotifyChannelType,
  channelName: '',
  configJson: '{}',
  status: 1
})

const editRules: FormRules = {
  channelType: [{ required: true, message: '请选择通道类型', trigger: 'change' }],
  channelName: [{ required: true, message: '请输入通道名称', trigger: 'blur' }],
  configJson: [
    {
      validator: (_rule, value: string, callback) => {
        const trimmed = (value || '').trim()
        if (!trimmed) {
          callback()
          return
        }
        try {
          JSON.parse(trimmed)
          callback()
        } catch {
          callback(new Error('配置参数必须为合法的 JSON 格式'))
        }
      },
      trigger: 'blur'
    }
  ],
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

async function loadChannels(): Promise<void> {
  channelsLoading.value = true
  try {
    const res = await fetchNotifyChannels()
    channelList.value = Array.isArray(res) ? res : extractPageList(res)
  } finally {
    channelsLoading.value = false
  }
}

function openCreateChannelDialog(): void {
  isEdit.value = false
  currentChannelId.value = null
  editForm.channelType = 'SMS'
  editForm.channelName = ''
  editForm.configJson = '{}'
  editForm.status = 1
  editDialogVisible.value = true
  editFormRef.value?.clearValidate()
}

function openEditChannelDialog(row: SysNotifyChannelRecord): void {
  isEdit.value = true
  currentChannelId.value = row.id
  editForm.channelType = row.channelType
  editForm.channelName = row.channelName || row.name || ''
  const rawConfig = row.endpointConfig || row.configJson || row.config || '{}'
  try {
    editForm.configJson = JSON.stringify(JSON.parse(rawConfig), null, 2)
  } catch {
    editForm.configJson = rawConfig
  }
  editForm.status = row.status ?? 1
  editDialogVisible.value = true
  editFormRef.value?.clearValidate()
}

async function submitChannelForm(): Promise<void> {
  if (!editFormRef.value) return
  const valid = await editFormRef.value.validate().catch(() => false)
  if (!valid) return

  editSubmitting.value = true
  try {
    const configStr = editForm.configJson.trim() || '{}'
    await saveNotifyChannel({
      id: isEdit.value && currentChannelId.value !== null ? currentChannelId.value : undefined,
      channelType: editForm.channelType,
      channelName: editForm.channelName.trim(),
      endpointConfig: configStr,
      configJson: configStr,
      status: editForm.status
    })
    ElMessage.success(isEdit.value ? '消息通道配置更新成功' : '消息通道配置新增成功')
    editDialogVisible.value = false
    await loadChannels()
  } finally {
    editSubmitting.value = false
  }
}

// ==================== 测试发送弹窗 ====================
const testDialogVisible = ref(false)
const testSubmitting = ref(false)
const testFormRef = ref<FormInstance>()

const testForm = reactive({
  channelType: 'SMS' as NotifyChannelType,
  target: '',
  content: '这是一条来自管理后台的测试通知消息。'
})

const testRules: FormRules = {
  channelType: [{ required: true, message: '请选择通道类型', trigger: 'change' }],
  target: [{ required: true, message: '请输入接收目标（手机号 / 邮箱 / Chat ID）', trigger: 'blur' }],
  content: [{ required: true, message: '请输入测试消息内容', trigger: 'blur' }]
}

function openTestDialog(channelType?: NotifyChannelType): void {
  testForm.channelType = channelType || 'SMS'
  testForm.target = ''
  testForm.content = '这是一条来自管理后台的测试通知消息。'
  testDialogVisible.value = true
  testFormRef.value?.clearValidate()
}

async function submitTestSend(): Promise<void> {
  if (!testFormRef.value) return
  const valid = await testFormRef.value.validate().catch(() => false)
  if (!valid) return

  testSubmitting.value = true
  try {
    const res = await testNotifyChannel({
      channelType: testForm.channelType,
      target: testForm.target.trim(),
      content: testForm.content.trim()
    })
    if (res && res.success === false) {
      ElMessage.error(res.errorMsg || '测试消息发送失败')
    } else if (res && res.providerMsgId) {
      ElMessage.success(`测试消息发送成功（回执 ID: ${res.providerMsgId}）`)
    } else {
      ElMessage.success('测试消息已发送')
    }
    testDialogVisible.value = false
    if (logsLoadedOnce.value) {
      void loadLogs()
    }
  } finally {
    testSubmitting.value = false
  }
}

// ==================== Tab 2: 发送记录 ====================
const logsLoading = ref(false)
const logsLoadedOnce = ref(false)
const logList = ref<SysNotifyLogRecord[]>([])
const logTotal = ref(0)

const logQuery = reactive({
  channelType: '',
  target: '',
  page: 1,
  size: 15
})

async function loadLogs(): Promise<void> {
  logsLoading.value = true
  try {
    const res = await fetchNotifyLogs({
      channelType: logQuery.channelType || undefined,
      target: logQuery.target.trim() || undefined,
      page: logQuery.page,
      size: logQuery.size
    })
    if (Array.isArray(res)) {
      logList.value = res
      logTotal.value = res.length
    } else {
      const pageRes = res as PageResult<SysNotifyLogRecord>
      logList.value = extractPageList(pageRes)
      logTotal.value = pageRes.total ?? logList.value.length
    }
    logsLoadedOnce.value = true
  } finally {
    logsLoading.value = false
  }
}

function handleLogSearch(): void {
  logQuery.page = 1
  void loadLogs()
}

function handleLogReset(): void {
  logQuery.channelType = ''
  logQuery.target = ''
  logQuery.page = 1
  void loadLogs()
}

function isLogSuccess(row: SysNotifyLogRecord): boolean {
  const s = String(row.sendStatus ?? row.status ?? '').toUpperCase()
  return s === 'MOCK_SUCCESS' || s.includes('SUCCESS') || s === '1' || s === 'SENT' || s === 'OK'
}

function stripHtml(raw?: string | null): string {
  const cleaned = String(raw ?? '').replace(/<[^>]+>/g, ' ').replace(/\s+/g, ' ').trim()
  return cleaned || '-'
}

function logStatusLabel(row: SysNotifyLogRecord): string {
  if (row.sendStatus) return row.sendStatus
  if (row.status === 1 || row.status === '1') return 'SUCCESS'
  if (row.status === 0 || row.status === '0') return 'FAIL'
  return String(row.status ?? '-')
}

function handleTabChange(name: string | number): void {
  if (name === 'logs' && !logsLoadedOnce.value) {
    void loadLogs()
  }
}

onMounted(() => {
  void loadChannels()
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab" @tab-change="handleTabChange">
      <el-tab-pane label="通道配置" name="channels">
        <div class="search-bar" style="justify-content: space-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-button :icon="Refresh" @click="loadChannels">刷新配置</el-button>
          </div>
          <div class="search-bar" style="margin-bottom: 0">
            <el-button
              v-perm="'system:notify:save'"
              type="success"
              :icon="Promotion"
              @click="openTestDialog()"
            >
              测试发送
            </el-button>
            <el-button
              v-perm="'system:notify:save'"
              type="primary"
              :icon="Plus"
              @click="openCreateChannelDialog"
            >
              新增通道
            </el-button>
          </div>
        </div>

        <el-table v-loading="channelsLoading" :data="channelList" border stripe>
          <el-table-column prop="id" label="ID" width="80" />
          <el-table-column label="通道类型" width="140">
            <template #default="{ row }">
              <el-tag type="info" effect="plain">{{ channelTypeLabel(row.channelType) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="通道名称" min-width="150">
            <template #default="{ row }">
              {{ row.channelName || row.name || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="配置参数 (JSON)" min-width="240" show-overflow-tooltip>
            <template #default="{ row }">
              <code class="text-xs">{{ row.endpointConfig || row.configJson || row.config || '{}' }}</code>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 1 ? 'success' : 'danger'">
                {{ row.status === 1 ? '启用' : '停用' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="更新时间" width="170">
            <template #default="{ row }">
              {{
                formatDateTime(row.updateTime || row.updatedAt || row.createTime || row.createdAt)
              }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="180" fixed="right">
            <template #default="{ row }">
              <el-button
                v-perm="'system:notify:save'"
                link
                type="primary"
                :icon="Edit"
                @click="openEditChannelDialog(row)"
              >
                编辑
              </el-button>
              <el-button
                v-perm="'system:notify:save'"
                link
                type="success"
                :icon="Promotion"
                :disabled="row.status !== 1"
                :title="row.status !== 1 ? '请先启用该通道后再测试发送' : ''"
                @click="openTestDialog(row.channelType)"
              >
                测试发送
              </el-button>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="发送记录" name="logs">
        <div class="search-bar">
          <el-select
            v-model="logQuery.channelType"
            placeholder="全部通道类型"
            clearable
            style="width: 170px"
            @change="handleLogSearch"
          >
            <el-option
              v-for="item in channelTypeOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
          <el-input
            v-model="logQuery.target"
            placeholder="接收目标（手机号/邮箱/Chat ID）"
            clearable
            style="width: 240px"
            @keyup.enter="handleLogSearch"
          />
          <el-button type="primary" :icon="Search" @click="handleLogSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleLogReset">重置</el-button>
        </div>

        <el-table v-loading="logsLoading" :data="logList" border stripe>
          <el-table-column prop="id" label="ID" width="80" />
          <el-table-column label="通道类型" width="130">
            <template #default="{ row }">
              <el-tag type="info" effect="plain">{{ channelTypeLabel(row.channelType) }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="bizType" label="业务类型" width="120">
            <template #default="{ row }">
              {{ row.bizType || '-' }}
            </template>
          </el-table-column>
          <el-table-column prop="target" label="接收目标" min-width="170" show-overflow-tooltip />
          <el-table-column label="发送内容" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">{{ stripHtml(row.content) }}</template>
          </el-table-column>
          <el-table-column label="发送状态" width="110" align="center">
            <template #default="{ row }">
              <el-tag :type="isLogSuccess(row) ? 'success' : 'danger'">
                {{ logStatusLabel(row) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="providerMsgId" label="三方回执 ID" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">
              {{ row.providerMsgId || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="错误信息" min-width="190" show-overflow-tooltip>
            <template #default="{ row }">
              <span :class="{ 'text-rose-600': Boolean(row.errorMsg) }">
                {{ row.errorMsg || row.resultMsg || '-' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="发送时间" width="170">
            <template #default="{ row }">
              {{ formatDateTime(row.createTime || row.createdAt) }}
            </template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="logQuery.page"
            v-model:page-size="logQuery.size"
            :total="logTotal"
            :page-sizes="[15, 30, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadLogs"
            @size-change="handleLogSearch"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <!-- 新增/编辑通道配置弹窗 -->
    <el-dialog
      v-model="editDialogVisible"
      :title="isEdit ? '编辑消息通道配置' : '新增消息通道配置'"
      width="560px"
      destroy-on-close
    >
      <el-form ref="editFormRef" :model="editForm" :rules="editRules" label-width="110px">
        <el-form-item label="通道类型" prop="channelType">
          <el-select
            v-model="editForm.channelType"
            filterable
            allow-create
            :disabled="isEdit"
            style="width: 100%"
          >
            <el-option
              v-for="item in channelTypeOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="通道名称" prop="channelName">
          <el-input v-model="editForm.channelName" placeholder="例如：阿里云短信 / SendGrid / 官方 TG 机器人" />
        </el-form-item>
        <el-form-item label="快捷模板">
          <div class="flex flex-wrap gap-1.5">
            <el-button
              v-for="(tpl, key) in CONFIG_TEMPLATES"
              :key="key"
              size="small"
              :type="editForm.channelType === tpl.channelType ? 'primary' : 'default'"
              plain
              @click="applyConfigTemplate(key)"
            >
              {{ tpl.label }}
            </el-button>
          </div>
        </el-form-item>
        <el-form-item label="配置 JSON" prop="configJson">
          <el-input
            v-model="editForm.configJson"
            type="textarea"
            :rows="7"
            placeholder='例如：{"apiKey":"xxx","sender":"GameNext"}'
          />
          <div class="mt-1 text-xs leading-5 text-slate-500">
            提示：密钥字段（password / botToken / accessKeySecret / apiSecret / authToken / apiKey）已脱敏掩码回显。编辑保存时保持掩码不变或留空将保留原密钥不覆盖。
          </div>
        </el-form-item>
        <el-form-item label="启停状态" prop="status">
          <el-radio-group v-model="editForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="editDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="editSubmitting" @click="submitChannelForm">保存</el-button>
      </template>
    </el-dialog>

    <!-- 测试发送弹窗 -->
    <el-dialog v-model="testDialogVisible" title="真实测试发送" width="480px" destroy-on-close>
      <el-form ref="testFormRef" :model="testForm" :rules="testRules" label-width="100px">
        <el-form-item label="通道类型" prop="channelType">
          <el-select v-model="testForm.channelType" filterable allow-create style="width: 100%">
            <el-option
              v-for="item in channelTypeOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="接收目标" prop="target">
          <el-input
            v-model="testForm.target"
            placeholder="手机号 / 邮箱地址 / Telegram Chat ID"
          />
        </el-form-item>
        <el-form-item label="测试内容" prop="content">
          <el-input
            v-model="testForm.content"
            type="textarea"
            :rows="3"
            placeholder="请输入测试发送内容"
          />
        </el-form-item>
      </el-form>

      <template #footer>
        <el-button @click="testDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="testSubmitting" @click="submitTestSend">
          确认发送
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>
