<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Document, Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import {
  createFinanceChannel,
  fetchFinanceChannels,
  updateFinanceChannel
} from '@/api/finance'
import { formatRatePercent } from '@/api/growth'
import type {
  FinanceBizScene,
  FinanceChannelType,
  FinanceGatewayCode,
  FinancePayChannelRecord,
  PageResult
} from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const CHANNEL_TYPE_OPTIONS: Array<{ label: string; value: FinanceChannelType; tagType: '' | 'success' | 'warning' }> = [
  { label: '银行卡（BANK）', value: 'BANK', tagType: '' },
  { label: 'USDT 数字货币', value: 'USDT', tagType: 'success' },
  { label: '极速通道（FAST）', value: 'FAST', tagType: 'warning' }
]

const BIZ_SCENE_OPTIONS: Array<{ label: string; value: FinanceBizScene }> = [
  { label: '仅充值 (RECHARGE)', value: 'RECHARGE' },
  { label: '仅代付 (WITHDRAW)', value: 'WITHDRAW' },
  { label: '充提通用 (BOTH)', value: 'BOTH' }
]

const GATEWAY_CODE_OPTIONS: Array<{ label: string; value: FinanceGatewayCode }> = [
  { label: '模拟沙箱网关 (MOCK)', value: 'MOCK' },
  { label: '标准 HMAC 网关 (HMAC_STANDARD)', value: 'HMAC_STANDARD' }
]

const router = useRouter()
const loading = ref(false)
const rawList = ref<FinancePayChannelRecord[]>([])

const query = reactive({
  keyword: '',
  channelType: '' as FinanceChannelType | '',
  status: '' as number | ''
})

const tableData = computed(() => {
  const kw = query.keyword.trim().toLowerCase()
  return rawList.value.filter((item) => {
    if (query.channelType && item.channelType !== query.channelType) return false
    if (query.status !== '' && item.status !== query.status) return false
    if (kw) {
      const code = (item.channelCode || '').toLowerCase()
      const name = (item.channelName || '').toLowerCase()
      const accName = (item.accountName || '').toLowerCase()
      const accNo = (item.accountNo || '').toLowerCase()
      if (!code.includes(kw) && !name.includes(kw) && !accName.includes(kw) && !accNo.includes(kw)) {
        return false
      }
    }
    return true
  })
})

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const submitting = ref(false)
const formRef = ref<FormInstance>()

const form = reactive({
  id: '' as string | number,
  channelCode: '',
  channelName: '',
  channelType: 'BANK' as FinanceChannelType,
  bizScene: 'RECHARGE' as string,
  gatewayCode: 'MOCK' as string,
  merchantId: '',
  apiBaseUrl: '',
  gatewayConfigJson: '{}',
  notifyUrl: '',
  ipWhitelist: '',
  feeRate: 0,
  accountName: '',
  accountNo: '',
  minAmount: 100,
  maxAmount: 50000,
  bonusRate: 0,
  sortOrder: 0,
  status: 1,
  remark: ''
})

const rules: FormRules = {
  channelCode: [{ required: true, message: '请输入通道编码（如 BANK_ICBC）', trigger: 'blur' }],
  channelName: [{ required: true, message: '请输入通道名称', trigger: 'blur' }],
  channelType: [{ required: true, message: '请选择通道类型', trigger: 'change' }],
  accountName: [{ required: true, message: '请输入收款户名', trigger: 'blur' }],
  accountNo: [{ required: true, message: '请输入收款账号/地址', trigger: 'blur' }],
  minAmount: [
    { required: true, message: '请输入最低充值限额', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) < 1) {
          callback(new Error('最低充值限额必须大于等于 1'))
          return
        }
        if (!Number.isNaN(Number(form.maxAmount)) && Number(value) > Number(form.maxAmount)) {
          callback(new Error('最低限额不能大于最高限额'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  maxAmount: [
    { required: true, message: '请输入最高充值限额', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) < 1) {
          callback(new Error('最高充值限额必须大于等于 1'))
          return
        }
        if (!Number.isNaN(Number(form.minAmount)) && Number(value) < Number(form.minAmount)) {
          callback(new Error('最高限额不能小于最低限额'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  bonusRate: [
    { required: true, message: '请输入赠送比例', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        const num = Number(value)
        if (Number.isNaN(num) || num < 0 || num > 1) {
          callback(new Error('赠送比例必须在 0 ~ 1 之间（如 0.015 表示 1.5%）'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  feeRate: [
    {
      validator: (_rule, value: number, callback) => {
        if (value === undefined || value === null || String(value) === '') {
          callback()
          return
        }
        const num = Number(value)
        if (Number.isNaN(num) || num < 0 || num > 1) {
          callback(new Error('手续费率必须在 0 ~ 1 之间（如 0.01 表示 1%）'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  gatewayConfigJson: [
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
          callback(new Error('网关配置必须为合法的 JSON 格式'))
        }
      },
      trigger: 'blur'
    }
  ],
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

function extractList(
  res: FinancePayChannelRecord[] | PageResult<FinancePayChannelRecord>
): FinancePayChannelRecord[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function channelTypeMeta(type: FinanceChannelType) {
  return (
    CHANNEL_TYPE_OPTIONS.find((item) => item.value === type) ?? {
      label: type,
      value: type,
      tagType: '' as const
    }
  )
}

function statusMeta(status: number): { text: string; type: 'success' | 'info' } {
  return status === 1 ? { text: '启用', type: 'success' } : { text: '停用', type: 'info' }
}

async function loadChannels(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchFinanceChannels({
      keyword: query.keyword.trim() || undefined,
      channelType: query.channelType || undefined,
      status: query.status === '' ? undefined : query.status
    })
    rawList.value = extractList(res)
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  void loadChannels()
}

function handleReset(): void {
  query.keyword = ''
  query.channelType = ''
  query.status = ''
  void loadChannels()
}

function openCreateDialog(): void {
  dialogMode.value = 'create'
  form.id = ''
  form.channelCode = ''
  form.channelName = ''
  form.channelType = 'BANK'
  form.bizScene = 'RECHARGE'
  form.gatewayCode = 'MOCK'
  form.merchantId = ''
  form.apiBaseUrl = ''
  form.gatewayConfigJson = '{}'
  form.notifyUrl = ''
  form.ipWhitelist = ''
  form.feeRate = 0
  form.accountName = ''
  form.accountNo = ''
  form.minAmount = 100
  form.maxAmount = 50000
  form.bonusRate = 0
  form.sortOrder = 0
  form.status = 1
  form.remark = ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEditDialog(row: FinancePayChannelRecord): void {
  dialogMode.value = 'edit'
  form.id = row.id
  form.channelCode = row.channelCode
  form.channelName = row.channelName
  form.channelType = row.channelType || 'BANK'
  form.bizScene = row.bizScene || 'RECHARGE'
  form.gatewayCode = row.gatewayCode || 'MOCK'
  form.merchantId = row.merchantId || ''
  form.apiBaseUrl = row.apiBaseUrl || ''
  const rawGatewayConfig = row.gatewayConfigJson || '{}'
  try {
    form.gatewayConfigJson = JSON.stringify(JSON.parse(rawGatewayConfig), null, 2)
  } catch {
    form.gatewayConfigJson = rawGatewayConfig
  }
  form.notifyUrl = row.notifyUrl || ''
  form.ipWhitelist = row.ipWhitelist || ''
  form.feeRate = Number(row.feeRate ?? 0)
  form.accountName = row.accountName || ''
  form.accountNo = row.accountNo || ''
  form.minAmount = Number(row.minAmount ?? 100)
  form.maxAmount = Number(row.maxAmount ?? 50000)
  form.bonusRate = Number(row.bonusRate ?? 0)
  form.sortOrder = Number(row.sortOrder ?? 0)
  form.status = row.status ?? 1
  form.remark = row.remark || ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function fillGatewayConfigTemplate(): void {
  form.gatewayConfigJson = JSON.stringify(
    {
      appKey: '',
      secretKey: '',
      publicKey: ''
    },
    null,
    2
  )
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    const payload = {
      channelCode: form.channelCode.trim().toUpperCase(),
      channelName: form.channelName.trim(),
      channelType: form.channelType,
      bizScene: form.bizScene || 'RECHARGE',
      gatewayCode: form.gatewayCode.trim() || 'MOCK',
      merchantId: form.merchantId.trim() || undefined,
      apiBaseUrl: form.apiBaseUrl.trim() || undefined,
      gatewayConfigJson: form.gatewayConfigJson.trim() || '{}',
      notifyUrl: form.notifyUrl.trim() || undefined,
      ipWhitelist: form.ipWhitelist.trim() || undefined,
      feeRate: Number(form.feeRate ?? 0),
      accountName: form.accountName.trim(),
      accountNo: form.accountNo.trim(),
      minAmount: Number(form.minAmount),
      maxAmount: Number(form.maxAmount),
      bonusRate: Number(form.bonusRate),
      sortOrder: Number(form.sortOrder) || 0,
      status: form.status,
      remark: form.remark.trim() || undefined
    }
    if (dialogMode.value === 'create') {
      await createFinanceChannel(payload)
      ElMessage.success('支付通道新增成功')
    } else {
      await updateFinanceChannel(form.id, payload)
      ElMessage.success('支付通道配置已保存')
    }
    dialogVisible.value = false
    await loadChannels()
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void loadChannels()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.keyword"
        placeholder="通道编码 / 名称 / 户名 / 账号"
        clearable
        style="width: 240px"
        @keyup.enter="handleSearch"
      />
      <el-select
        v-model="query.channelType"
        placeholder="通道类型"
        clearable
        style="width: 170px"
        @change="handleSearch"
      >
        <el-option
          v-for="item in CHANNEL_TYPE_OPTIONS"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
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
      <el-button v-perm="'finance:channel:save'" type="success" :icon="Plus" @click="openCreateDialog">
        新增通道
      </el-button>
      <el-button :icon="Document" @click="router.push('/finance/notify-logs')">
        三方回调日志
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="sortOrder" label="排序" width="75" align="center" />
      <el-table-column prop="channelCode" label="通道编码" min-width="130">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ row.channelCode }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="channelName" label="通道名称" min-width="140" />
      <el-table-column label="通道类型" width="145" align="center">
        <template #default="{ row }">
          <el-tag :type="channelTypeMeta(row.channelType).tagType" size="small">
            {{ channelTypeMeta(row.channelType).label }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="业务场景" width="110" align="center">
        <template #default="{ row }">
          <el-tag size="small" type="info" effect="plain">{{ row.bizScene || 'RECHARGE' }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="网关驱动" width="140" align="center">
        <template #default="{ row }">
          <el-tag size="small" :type="row.gatewayCode === 'HMAC_STANDARD' ? 'primary' : 'info'">
            {{ row.gatewayCode || 'MOCK' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="merchantId" label="商户号" min-width="120" show-overflow-tooltip>
        <template #default="{ row }">{{ row.merchantId || '-' }}</template>
      </el-table-column>
      <el-table-column prop="accountName" label="收款户名" min-width="120" show-overflow-tooltip />
      <el-table-column prop="accountNo" label="收款账号/地址" min-width="180" show-overflow-tooltip />
      <el-table-column label="充值限额" min-width="160" align="right">
        <template #default="{ row }">
          {{ formatAmount(row.minAmount, 2) }} ~ {{ formatAmount(row.maxAmount, 2) }}
        </template>
      </el-table-column>
      <el-table-column label="赠送比例" width="135" align="right">
        <template #default="{ row }">
          <span>{{ Number(row.bonusRate || 0).toFixed(4) }}</span>
          <span class="rate-sub">（{{ formatRatePercent(row.bonusRate) }}）</span>
        </template>
      </el-table-column>
      <el-table-column label="手续费率" width="135" align="right">
        <template #default="{ row }">
          <span>{{ Number(row.feeRate || 0).toFixed(4) }}</span>
          <span class="rate-sub">（{{ formatRatePercent(row.feeRate || 0) }}）</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90" align="center">
        <template #default="{ row }">
          <el-tag :type="statusMeta(row.status).type" size="small">
            {{ statusMeta(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">{{ row.remark || '-' }}</template>
      </el-table-column>
      <el-table-column label="更新时间" width="165">
        <template #default="{ row }">{{ formatDateTime(row.updateTime) }}</template>
      </el-table-column>
      <el-table-column label="操作" width="95" fixed="right" align="center">
        <template #default="{ row }">
          <el-button
            v-perm="'finance:channel:save'"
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
      :title="dialogMode === 'create' ? '新增支付通道' : '编辑支付通道'"
      width="680px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="115px">
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="通道编码" prop="channelCode">
              <el-input
                v-model="form.channelCode"
                :disabled="dialogMode === 'edit'"
                placeholder="如 BANK_ICBC / USDT_TRC20"
                clearable
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="通道名称" prop="channelName">
              <el-input v-model="form.channelName" placeholder="如 工商银行专享 / USDT-TRC20" clearable />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="通道类型" prop="channelType">
              <el-select v-model="form.channelType" style="width: 100%">
                <el-option
                  v-for="item in CHANNEL_TYPE_OPTIONS"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="业务场景" prop="bizScene">
              <el-select v-model="form.bizScene" style="width: 100%">
                <el-option
                  v-for="item in BIZ_SCENE_OPTIONS"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="网关驱动" prop="gatewayCode">
              <el-select v-model="form.gatewayCode" filterable allow-create style="width: 100%">
                <el-option
                  v-for="item in GATEWAY_CODE_OPTIONS"
                  :key="item.value"
                  :label="item.label"
                  :value="item.value"
                />
              </el-select>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="商户号" prop="merchantId">
              <el-input v-model="form.merchantId" placeholder="三方网关商户号（可选）" clearable />
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="网关 API 地址" prop="apiBaseUrl">
          <el-input v-model="form.apiBaseUrl" placeholder="如 https://pay.example.com（可选）" clearable />
        </el-form-item>
        <el-form-item label="回调通知 URL" prop="notifyUrl">
          <el-input v-model="form.notifyUrl" placeholder="如 https://api.site.com/api/v1/public/finance/notify/CODE" clearable />
        </el-form-item>
        <el-form-item label="回调 IP 白名单" prop="ipWhitelist">
          <el-input v-model="form.ipWhitelist" placeholder="多个 IP 用英文逗号分隔（可选）" clearable />
        </el-form-item>
        <el-form-item label="网关配置 JSON" prop="gatewayConfigJson">
          <div class="w-full">
            <div class="mb-1.5 flex items-center justify-between">
              <el-button size="small" plain @click="fillGatewayConfigTemplate">
                填充 HMAC_STANDARD 模板
              </el-button>
            </div>
            <el-input
              v-model="form.gatewayConfigJson"
              type="textarea"
              :rows="4"
              placeholder='例如：{"appKey":"","secretKey":"","publicKey":""}'
            />
            <div class="field-hint">
              提示：密钥字段已脱敏掩码回显；编辑保存时保持掩码不变或留空将保留原密钥不覆盖。
            </div>
          </div>
        </el-form-item>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="收款户名" prop="accountName">
              <el-input v-model="form.accountName" placeholder="如 平台收款专户 / TRC20 Wallet" clearable />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="收款账号" prop="accountNo">
              <el-input v-model="form.accountNo" placeholder="银行卡号、极速账号或 USDT 地址" clearable />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="最低限额" prop="minAmount">
              <el-input-number
                v-model="form.minAmount"
                :min="1"
                :precision="2"
                :step="10"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="最高限额" prop="maxAmount">
              <el-input-number
                v-model="form.maxAmount"
                :min="1"
                :precision="2"
                :step="100"
                style="width: 100%"
              />
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="赠送比例" prop="bonusRate">
              <el-input-number
                v-model="form.bonusRate"
                :min="0"
                :max="1"
                :precision="4"
                :step="0.005"
                style="width: 100%"
              />
              <div class="field-hint">
                小数格式（0 ~ 1），当前换算：{{ formatRatePercent(form.bonusRate) }}
              </div>
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="通道手续费率" prop="feeRate">
              <el-input-number
                v-model="form.feeRate"
                :min="0"
                :max="1"
                :precision="4"
                :step="0.001"
                style="width: 100%"
              />
              <div class="field-hint">
                小数格式（0 ~ 1），当前换算：{{ formatRatePercent(form.feeRate) }}
              </div>
            </el-form-item>
          </el-col>
        </el-row>
        <el-row :gutter="16">
          <el-col :span="12">
            <el-form-item label="排序" prop="sortOrder">
              <el-input-number v-model="form.sortOrder" :min="0" :max="9999" style="width: 100%" />
            </el-form-item>
          </el-col>
          <el-col :span="12">
            <el-form-item label="状态" prop="status">
              <el-radio-group v-model="form.status">
                <el-radio :value="1">启用</el-radio>
                <el-radio :value="0">停用</el-radio>
              </el-radio-group>
            </el-form-item>
          </el-col>
        </el-row>
        <el-form-item label="备注" prop="remark">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            placeholder="通道说明或风控提示（可选）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="handleSubmit">
          {{ dialogMode === 'create' ? '确认新增' : '保存修改' }}
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.rate-sub {
  color: #6b7280;
  font-size: 12px;
}

.field-hint {
  margin-top: 4px;
  font-size: 12px;
  color: #6b7280;
  line-height: 1.4;
}
</style>
