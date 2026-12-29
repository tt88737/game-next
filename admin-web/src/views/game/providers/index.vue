<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { Document, Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { createGameProvider, fetchGameProviders, updateGameProvider } from '@/api/game'
import type { GameProviderRecord, PageResult } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const router = useRouter()
const loading = ref(false)
const tableData = ref<GameProviderRecord[]>([])

const query = reactive({
  keyword: '',
  status: '' as number | ''
})

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const submitting = ref(false)
const formRef = ref<FormInstance>()

const WALLET_MODE_OPTIONS = [
  { label: '无缝钱包 (SEAMLESS)', value: 'SEAMLESS' },
  { label: '转账钱包 (TRANSFER)', value: 'TRANSFER' }
] as const

const form = reactive({
  id: '' as string | number,
  providerCode: '',
  providerName: '',
  walletMode: 'SEAMLESS',
  apiGateway: '',
  merchantCode: '',
  appId: '',
  apiSecret: '',
  callbackSecret: '',
  ipWhitelist: '',
  feeRate: 0,
  sortOrder: 0,
  status: 1,
  remark: ''
})

const rules: FormRules = {
  providerCode: [{ required: true, message: '请输入厂商编码（如 PG / JILI）', trigger: 'blur' }],
  providerName: [{ required: true, message: '请输入厂商名称', trigger: 'blur' }],
  feeRate: [
    {
      validator: (_rule, value: number, callback) => {
        if (value === undefined || value === null || Number.isNaN(Number(value))) {
          callback(new Error('请输入费率'))
          return
        }
        if (Number(value) < 0 || Number(value) > 1) {
          callback(new Error('费率范围应为 0 ~ 1（如 0.1200）'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ],
  status: [{ required: true, message: '请选择状态', trigger: 'change' }]
}

function extractList(res: GameProviderRecord[] | PageResult<GameProviderRecord>): GameProviderRecord[] {
  return Array.isArray(res) ? res : extractPageList(res)
}

function statusMeta(status: number): { text: string; type: 'success' | 'info' } {
  return status === 1 ? { text: '启用', type: 'success' } : { text: '停用', type: 'info' }
}

async function loadProviders(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchGameProviders({
      keyword: query.keyword.trim() || undefined,
      status: query.status === '' ? undefined : query.status
    })
    tableData.value = extractList(res)
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  void loadProviders()
}

function handleReset(): void {
  query.keyword = ''
  query.status = ''
  void loadProviders()
}

function openCreateDialog(): void {
  dialogMode.value = 'create'
  form.id = ''
  form.providerCode = ''
  form.providerName = ''
  form.walletMode = 'SEAMLESS'
  form.apiGateway = ''
  form.merchantCode = ''
  form.appId = ''
  form.apiSecret = ''
  form.callbackSecret = ''
  form.ipWhitelist = ''
  form.feeRate = 0
  form.sortOrder = 0
  form.status = 1
  form.remark = ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEditDialog(row: GameProviderRecord): void {
  dialogMode.value = 'edit'
  form.id = row.id
  form.providerCode = row.providerCode
  form.providerName = row.providerName
  form.walletMode = row.walletMode || 'SEAMLESS'
  form.apiGateway = row.apiGateway || ''
  form.merchantCode = row.merchantCode || ''
  form.appId = row.appId || ''
  form.apiSecret = row.apiSecret || ''
  form.callbackSecret = row.callbackSecret || ''
  form.ipWhitelist = row.ipWhitelist || ''
  form.feeRate = Number(row.feeRate ?? 0)
  form.sortOrder = row.sortOrder ?? 0
  form.status = row.status ?? 1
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
    const payload = {
      providerCode: form.providerCode.trim().toUpperCase(),
      providerName: form.providerName.trim(),
      walletMode: form.walletMode || 'SEAMLESS',
      apiGateway: form.apiGateway.trim() || undefined,
      merchantCode: form.merchantCode.trim() || undefined,
      appId: form.appId.trim() || undefined,
      apiSecret: form.apiSecret.trim() || undefined,
      callbackSecret: form.callbackSecret.trim() || undefined,
      ipWhitelist: form.ipWhitelist.trim() || undefined,
      feeRate: Number(form.feeRate ?? 0),
      sortOrder: Number(form.sortOrder) || 0,
      status: form.status,
      remark: form.remark.trim() || undefined
    }
    if (dialogMode.value === 'create') {
      await createGameProvider(payload)
      ElMessage.success('三方厂商创建成功')
    } else {
      await updateGameProvider(form.id, payload)
      ElMessage.success('三方厂商更新成功')
    }
    dialogVisible.value = false
    await loadProviders()
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void loadProviders()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.keyword"
        placeholder="厂商编码 / 名称"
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
      <el-button v-perm="'game:provider:save'" type="success" :icon="Plus" @click="openCreateDialog">
        新增厂商
      </el-button>
      <el-button :icon="Document" @click="router.push('/game/third-error-logs')">
        三方故障日志
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="sortOrder" label="排序" width="80" align="center">
        <template #default="{ row }">{{ row.sortOrder ?? 0 }}</template>
      </el-table-column>
      <el-table-column prop="providerCode" label="厂商编码" width="130">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ row.providerCode }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="providerName" label="厂商名称" min-width="140" />
      <el-table-column label="钱包模式" width="120" align="center">
        <template #default="{ row }">
          <el-tag :type="row.walletMode === 'TRANSFER' ? 'warning' : 'primary'" size="small" effect="plain">
            {{ row.walletMode || 'SEAMLESS' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="apiGateway" label="API 网关" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.apiGateway">{{ row.apiGateway }}</span>
          <span v-else class="muted-text">-</span>
        </template>
      </el-table-column>
      <el-table-column prop="merchantCode" label="商户号" min-width="120" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.merchantCode">{{ row.merchantCode }}</span>
          <span v-else class="muted-text">-</span>
        </template>
      </el-table-column>
      <el-table-column prop="appId" label="App ID" min-width="120" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.appId">{{ row.appId }}</span>
          <span v-else class="muted-text">-</span>
        </template>
      </el-table-column>
      <el-table-column prop="ipWhitelist" label="IP 白名单" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.ipWhitelist">{{ row.ipWhitelist }}</span>
          <span v-else class="muted-text">-</span>
        </template>
      </el-table-column>
      <el-table-column label="抽成费率" width="110" align="right">
        <template #default="{ row }">
          <span class="amount-neutral">{{ row.feeRate ?? 0 }}</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="95" align="center">
        <template #default="{ row }">
          <el-tag :type="statusMeta(row.status).type" size="small">
            {{ statusMeta(row.status).text }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注" min-width="140" show-overflow-tooltip>
        <template #default="{ row }">
          <span v-if="row.remark">{{ row.remark }}</span>
          <span v-else class="muted-text">-</span>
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
            v-perm="'game:provider:save'"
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
      :title="dialogMode === 'create' ? '新增三方厂商' : '编辑三方厂商'"
      width="620px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="106px">
        <el-form-item label="厂商编码" prop="providerCode">
          <el-input
            v-model="form.providerCode"
            :disabled="dialogMode === 'edit'"
            placeholder="如 PG / JILI / SPRIBE"
            clearable
          />
        </el-form-item>
        <el-form-item label="厂商名称" prop="providerName">
          <el-input v-model="form.providerName" placeholder="如 PG Soft" clearable />
        </el-form-item>
        <el-form-item label="钱包模式" prop="walletMode">
          <el-select v-model="form.walletMode" style="width: 100%">
            <el-option
              v-for="item in WALLET_MODE_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="API 网关" prop="apiGateway">
          <el-input v-model="form.apiGateway" placeholder="如 https://api.provider.com（可选）" clearable />
        </el-form-item>
        <el-form-item label="商户号" prop="merchantCode">
          <el-input v-model="form.merchantCode" placeholder="厂商分配的商户标识（可选）" clearable />
        </el-form-item>
        <el-form-item label="App ID" prop="appId">
          <el-input v-model="form.appId" placeholder="厂商分配的 App ID（可选）" clearable />
        </el-form-item>
        <el-form-item label="API Secret" prop="apiSecret">
          <el-input
            v-model="form.apiSecret"
            placeholder="出站请求密钥（编辑时保持掩码或留空不覆盖）"
            clearable
          />
        </el-form-item>
        <el-form-item label="回调验签密钥" prop="callbackSecret">
          <el-input
            v-model="form.callbackSecret"
            placeholder="Seamless 回调验签密钥（编辑时保持掩码或留空不覆盖）"
            clearable
          />
          <div class="mt-1 text-xs leading-5 text-slate-500">
            提示：密钥字段已脱敏掩码回显，编辑保存时保持掩码不变或留空将保留原密钥不覆盖。
          </div>
        </el-form-item>
        <el-form-item label="IP 白名单" prop="ipWhitelist">
          <el-input v-model="form.ipWhitelist" placeholder="回调 IP 白名单，多个用英文逗号分隔（可选）" clearable />
        </el-form-item>
        <el-form-item label="抽成费率" prop="feeRate">
          <el-input-number
            v-model="form.feeRate"
            :min="0"
            :max="1"
            :precision="4"
            :step="0.01"
            style="width: 100%"
          />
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
        <el-form-item label="备注" prop="remark">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="2"
            placeholder="厂商接入或结算说明（可选）"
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

<style scoped>
.muted-text {
  color: var(--el-text-color-secondary);
}
</style>
