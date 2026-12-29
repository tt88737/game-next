<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Delete, Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import Decimal from 'decimal.js'
import { deleteOpsChannel, fetchOpsChannels, saveOpsChannel } from '@/api/ops'
import type { OpsChannelRecord, PageResult } from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<OpsChannelRecord[]>([])

const query = reactive({
  keyword: '',
  status: '' as number | ''
})

const dialogVisible = ref(false)
const submitting = ref(false)
const isEdit = ref(false)
const currentId = ref<string | number | null>(null)
const formRef = ref<FormInstance>()

const form = reactive({
  channelCode: '',
  channelName: '',
  landingDomain: '',
  costAmount: '0.00',
  status: 1
})

const rules: FormRules = {
  channelCode: [
    { required: true, message: '请输入渠道码', trigger: 'blur' },
    {
      pattern: /^[A-Za-z0-9_-]{2,32}$/,
      message: '渠道码仅支持 2-32 位字母、数字、下划线或中划线',
      trigger: 'blur'
    }
  ],
  channelName: [{ required: true, message: '请输入渠道名称', trigger: 'blur' }],
  costAmount: [
    {
      validator: (_rule, value: string, callback) => {
        if (value === '' || value === undefined || value === null) {
          callback(new Error('请输入投放成本'))
          return
        }
        try {
          const dec = new Decimal(String(value).trim())
          if (dec.isNegative()) {
            callback(new Error('投放成本不能为负数'))
            return
          }
          callback()
        } catch {
          callback(new Error('请输入合法的金额数字'))
        }
      },
      trigger: 'blur'
    }
  ],
  status: [{ required: true, message: '请选择启停状态', trigger: 'change' }]
}

function resolveChannelName(row: OpsChannelRecord): string {
  return row.channelName || row.name || '-'
}

function resolveLandingDomain(row: OpsChannelRecord): string {
  return row.domainUrl || row.landingDomain || row.domain || '-'
}

function resolveCost(row: OpsChannelRecord): string | number {
  return row.adCost ?? row.costAmount ?? row.cost ?? 0
}

function resolveRecharge(row: OpsChannelRecord): string | number {
  return row.rechargeTotal ?? row.rechargeAmount ?? row.totalRecharge ?? 0
}

function resolveRoiRaw(row: OpsChannelRecord): string | number {
  if (row.roiPercent !== undefined && row.roiPercent !== null && row.roiPercent !== '') {
    return row.roiPercent
  }
  if (row.roi !== undefined && row.roi !== null && row.roi !== '') {
    return row.roi
  }
  try {
    const cost = new Decimal(resolveCost(row) || 0)
    const recharge = new Decimal(resolveRecharge(row) || 0)
    if (cost.lte(0)) return '0.00'
    return recharge.minus(cost).div(cost).mul(100).toFixed(2)
  } catch {
    return '0.00'
  }
}

function roiClass(row: OpsChannelRecord): string {
  try {
    const val = new Decimal(resolveRoiRaw(row) || 0)
    if (val.gt(0)) return 'amount-positive'
    if (val.lt(0)) return 'amount-negative'
  } catch {
    return ''
  }
  return ''
}

async function loadChannels(): Promise<void> {
  loading.value = true
  try {
    const kw = query.keyword.trim() || undefined
    const res = await fetchOpsChannels({
      keyword: kw,
      status: query.status === '' ? undefined : query.status
    })
    if (Array.isArray(res)) {
      tableData.value = res
    } else {
      const pageRes = res as PageResult<OpsChannelRecord>
      tableData.value = extractPageList(pageRes)
    }
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  void loadChannels()
}

function handleReset(): void {
  query.keyword = ''
  query.status = ''
  void loadChannels()
}

function openCreateDialog(): void {
  isEdit.value = false
  currentId.value = null
  form.channelCode = ''
  form.channelName = ''
  form.landingDomain = ''
  form.costAmount = '0.00'
  form.status = 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEditDialog(row: OpsChannelRecord): void {
  isEdit.value = true
  currentId.value = row.id
  form.channelCode = row.channelCode
  form.channelName = row.channelName || row.name || ''
  form.landingDomain = row.domainUrl || row.landingDomain || row.domain || ''
  form.costAmount = formatAmount(resolveCost(row))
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
    const costValue = new Decimal(String(form.costAmount).trim()).toFixed(2)
    await saveOpsChannel({
      id: isEdit.value && currentId.value !== null ? currentId.value : undefined,
      channelCode: form.channelCode.trim(),
      channelName: form.channelName.trim(),
      domainUrl: form.landingDomain.trim() || '',
      adCost: costValue,
      status: form.status
    })
    ElMessage.success(isEdit.value ? '推广渠道更新成功' : '推广渠道新增成功')
    dialogVisible.value = false
    await loadChannels()
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: OpsChannelRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认删除渠道「${resolveChannelName(row)} (${row.channelCode})」吗？删除后不可恢复。`,
      '删除确认',
      {
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
    await deleteOpsChannel(row.id)
    ElMessage.success('推广渠道已删除')
    await loadChannels()
  } catch (error) {
    if (error !== 'cancel') {
      return
    }
  }
}

onMounted(() => {
  void loadChannels()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar" style="justify-content: space-between">
      <div class="search-bar" style="margin-bottom: 0">
        <el-input
          v-model="query.keyword"
          placeholder="渠道码 / 渠道名称"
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
          <el-option label="启用" :value="1" />
          <el-option label="停用" :value="0" />
        </el-select>
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      </div>

      <el-button
        v-perm="'ops:channel:save'"
        type="primary"
        :icon="Plus"
        @click="openCreateDialog"
      >
        新增渠道
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="channelCode" label="渠道码" min-width="130">
        <template #default="{ row }">
          <el-tag type="info" effect="plain">{{ row.channelCode }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="渠道名称" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">
          {{ resolveChannelName(row) }}
        </template>
      </el-table-column>
      <el-table-column label="落地域名" min-width="180" show-overflow-tooltip>
        <template #default="{ row }">
          {{ resolveLandingDomain(row) }}
        </template>
      </el-table-column>
      <el-table-column label="投放成本" width="130" align="right">
        <template #default="{ row }">
          <span class="amount-neutral">{{ formatAmount(resolveCost(row)) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="注册人数" width="100" align="right">
        <template #default="{ row }">
          {{ row.registerCount ?? 0 }}
        </template>
      </el-table-column>
      <el-table-column label="充值总额" width="130" align="right">
        <template #default="{ row }">
          <span class="amount-positive">{{ formatAmount(resolveRecharge(row)) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="ROI%" width="110" align="right">
        <template #default="{ row }">
          <span :class="roiClass(row)">{{ formatAmount(resolveRoiRaw(row)) }}%</span>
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
          {{ formatDateTime(row.updateTime || row.updatedAt || row.createTime || row.createdAt) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="160" fixed="right">
        <template #default="{ row }">
          <el-button
            v-perm="'ops:channel:save'"
            link
            type="primary"
            :icon="Edit"
            @click="openEditDialog(row)"
          >
            编辑
          </el-button>
          <el-button
            v-perm="'ops:channel:save'"
            link
            type="danger"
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
      :title="isEdit ? '编辑推广渠道' : '新增推广渠道'"
      width="540px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="100px">
        <el-form-item label="渠道码" prop="channelCode">
          <el-input
            v-model="form.channelCode"
            placeholder="例如：fb_in_01"
            :disabled="isEdit"
          />
        </el-form-item>
        <el-form-item label="渠道名称" prop="channelName">
          <el-input v-model="form.channelName" placeholder="例如：Facebook 印度投放一组" />
        </el-form-item>
        <el-form-item label="落地域名" prop="landingDomain">
          <el-input v-model="form.landingDomain" placeholder="例如：https://go.example.com" />
        </el-form-item>
        <el-form-item label="投放成本" prop="costAmount">
          <el-input v-model="form.costAmount" placeholder="0.00" />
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
        <el-button type="primary" :loading="submitting" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>
