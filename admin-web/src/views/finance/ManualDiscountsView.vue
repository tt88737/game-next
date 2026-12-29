<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import Decimal from 'decimal.js'
import { Delete, Plus, Present, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { batchGrantDiscounts, fetchDiscountRecords } from '@/api/finance'
import type {
  BatchGrantDiscountItem,
  DiscountGiftRecord,
  DiscountType,
  PageResult
} from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const DISCOUNT_TYPE_OPTIONS: Array<{ label: string; value: DiscountType }> = [
  { label: '人工彩金 (MANUAL_BONUS)', value: 'MANUAL_BONUS' },
  { label: 'VIP 礼金 (VIP_GIFT)', value: 'VIP_GIFT' },
  { label: '客诉补偿 (COMPENSATION)', value: 'COMPENSATION' },
  { label: '活动奖励 (ACTIVITY)', value: 'ACTIVITY' }
]

function discountTypeLabel(type?: string): string {
  const matched = DISCOUNT_TYPE_OPTIONS.find((item) => item.value === type)
  return matched ? matched.label : type || '-'
}

// ==================== 台账列表 ====================
const loading = ref(false)
const tableData = ref<DiscountGiftRecord[]>([])
const total = ref(0)

const query = reactive({
  pageNo: 1,
  pageSize: 15,
  batchNo: '',
  account: '',
  discountType: ''
})

async function loadRecords(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchDiscountRecords({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      batchNo: query.batchNo.trim() || undefined,
      account: query.account.trim() || undefined,
      discountType: query.discountType || undefined
    })
    if (Array.isArray(res)) {
      tableData.value = res
      total.value = res.length
    } else {
      const pageRes = res as PageResult<DiscountGiftRecord>
      tableData.value = extractPageList(pageRes)
      total.value = pageRes.total ?? tableData.value.length
    }
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadRecords()
}

function handleReset(): void {
  query.batchNo = ''
  query.account = ''
  query.discountType = ''
  query.pageNo = 1
  void loadRecords()
}

// ==================== 批量发放优惠弹窗 ====================
const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const inputMode = ref<'csv' | 'manual'>('csv')
const csvText = ref('')

const grantForm = reactive({
  discountType: 'MANUAL_BONUS' as DiscountType,
  turnoverMultiplier: 1,
  remark: '',
  manualItems: [{ account: '', amount: 10 }] as Array<{ account: string; amount: number }>
})

const formRules: FormRules = {
  discountType: [{ required: true, message: '请选择优惠类型', trigger: 'change' }],
  turnoverMultiplier: [
    { required: true, message: '请输入打码倍数', trigger: 'change' },
    {
      validator: (_rule, value: number, callback) => {
        if (Number.isNaN(Number(value)) || Number(value) < 0) {
          callback(new Error('打码倍数不能小于 0'))
          return
        }
        callback()
      },
      trigger: 'change'
    }
  ]
}

interface ParsedPreviewResult {
  validItems: BatchGrantDiscountItem[]
  invalidLines: Array<{ lineNo: number; raw: string; reason: string }>
}

const parsedCsvResult = computed<ParsedPreviewResult>(() => {
  const validItems: BatchGrantDiscountItem[] = []
  const invalidLines: Array<{ lineNo: number; raw: string; reason: string }> = []
  const lines = csvText.value.split(/\r?\n/)

  lines.forEach((line, idx) => {
    const trimmed = line.trim()
    if (!trimmed) return
    const parts = trimmed.split(/[\s,;\t]+/).filter(Boolean)
    if (parts.length < 2) {
      invalidLines.push({ lineNo: idx + 1, raw: trimmed, reason: '缺少金额字段' })
      return
    }
    const account = parts[0].trim()
    const amountNum = Number(parts[1])
    if (!account) {
      invalidLines.push({ lineNo: idx + 1, raw: trimmed, reason: '会员账号为空' })
      return
    }
    if (Number.isNaN(amountNum) || amountNum <= 0) {
      invalidLines.push({ lineNo: idx + 1, raw: trimmed, reason: '金额必须为大于 0 的数字' })
      return
    }
    validItems.push({ account, amount: amountNum })
  })

  return { validItems, invalidLines }
})

const activeItems = computed<BatchGrantDiscountItem[]>(() => {
  if (inputMode.value === 'csv') {
    return parsedCsvResult.value.validItems
  }
  return grantForm.manualItems
    .filter((item) => item.account.trim() && Number(item.amount) > 0)
    .map((item) => ({
      account: item.account.trim(),
      amount: Number(item.amount)
    }))
})

const previewTotalAmount = computed(() => {
  return activeItems.value
    .reduce((acc, item) => acc.plus(new Decimal(item.amount || 0)), new Decimal(0))
    .toFixed(2)
})

function openBatchGrant(): void {
  grantForm.discountType = 'MANUAL_BONUS'
  grantForm.turnoverMultiplier = 1
  grantForm.remark = ''
  grantForm.manualItems = [{ account: '', amount: 10 }]
  csvText.value = ''
  inputMode.value = 'csv'
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function addManualRow(): void {
  grantForm.manualItems.push({ account: '', amount: 10 })
}

function removeManualRow(index: number): void {
  if (grantForm.manualItems.length <= 1) return
  grantForm.manualItems.splice(index, 1)
}

async function submitBatchGrant(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  if (inputMode.value === 'csv' && parsedCsvResult.value.invalidLines.length > 0) {
    ElMessage.warning(`存在 ${parsedCsvResult.value.invalidLines.length} 行格式错误，请先修正`)
    return
  }
  if (activeItems.value.length === 0) {
    ElMessage.warning('请至少录入一条有效的会员账号与发放金额')
    return
  }

  submitting.value = true
  try {
    await batchGrantDiscounts({
      discountType: grantForm.discountType,
      turnoverMultiplier: Number(grantForm.turnoverMultiplier),
      remark: grantForm.remark.trim() || undefined,
      items: activeItems.value
    })
    ElMessage.success(`批量发放成功，共发放 ${activeItems.value.length} 笔`)
    dialogVisible.value = false
    await loadRecords()
  } finally {
    submitting.value = false
  }
}

onMounted(() => {
  void loadRecords()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.batchNo"
        placeholder="发放批次号"
        clearable
        style="width: 190px"
        @keyup.enter="handleSearch"
      />
      <el-input
        v-model="query.account"
        placeholder="会员账号 / ID"
        clearable
        style="width: 160px"
        @keyup.enter="handleSearch"
      />
      <el-select
        v-model="query.discountType"
        placeholder="优惠类型"
        clearable
        style="width: 190px"
        @change="handleSearch"
      >
        <el-option
          v-for="item in DISCOUNT_TYPE_OPTIONS"
          :key="item.value"
          :label="item.label"
          :value="item.value"
        />
      </el-select>
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button
        v-perm="'finance:discount:grant'"
        type="success"
        :icon="Present"
        @click="openBatchGrant"
      >
        批量发放优惠
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="batchNo" label="批次号" min-width="180" show-overflow-tooltip />
      <el-table-column label="会员账号 / ID" min-width="150">
        <template #default="{ row }">
          <span>{{ row.username || '-' }}</span>
          <span class="ml-1 text-xs text-slate-400">(#{{ row.userId }})</span>
        </template>
      </el-table-column>
      <el-table-column label="优惠类型" width="180">
        <template #default="{ row }">
          <el-tag size="small" effect="plain">{{ discountTypeLabel(row.discountType) }}</el-tag>
        </template>
      </el-table-column>
      <el-table-column label="发放金额" width="120" align="right">
        <template #default="{ row }">
          <span class="font-semibold text-emerald-600">+{{ formatAmount(row.amount) }}</span>
        </template>
      </el-table-column>
      <el-table-column label="打码倍数" width="100" align="center">
        <template #default="{ row }">{{ row.turnoverMultiplier }}x</template>
      </el-table-column>
      <el-table-column label="所需打码量" width="130" align="right">
        <template #default="{ row }">{{ formatAmount(row.requiredTurnover) }}</template>
      </el-table-column>
      <el-table-column prop="operatorName" label="操作人" width="110" />
      <el-table-column prop="remark" label="备注" min-width="150" show-overflow-tooltip>
        <template #default="{ row }">{{ row.remark || '-' }}</template>
      </el-table-column>
      <el-table-column label="发放时间" width="170">
        <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[15, 30, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadRecords"
        @size-change="handleSearch"
      />
    </div>

    <el-dialog v-model="dialogVisible" title="批量发放优惠彩金" width="680px" destroy-on-close>
      <el-form ref="formRef" :model="grantForm" :rules="formRules" label-width="105px">
        <el-form-item label="优惠类型" prop="discountType">
          <el-select v-model="grantForm.discountType" style="width: 100%">
            <el-option
              v-for="item in DISCOUNT_TYPE_OPTIONS"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="打码倍数" prop="turnoverMultiplier">
          <el-input-number
            v-model="grantForm.turnoverMultiplier"
            :min="0"
            :precision="2"
            :step="1"
            style="width: 220px"
          />
          <span class="ml-2 text-xs text-slate-500">所需打码量 = 发放金额 × 打码倍数</span>
        </el-form-item>
        <el-form-item label="备注说明">
          <el-input v-model="grantForm.remark" placeholder="可选，如：周末VIP回馈彩金" maxlength="200" />
        </el-form-item>
        <el-form-item label="录入方式">
          <el-radio-group v-model="inputMode">
            <el-radio-button value="csv">多行文本 / CSV 粘贴导入</el-radio-button>
            <el-radio-button value="manual">逐行手动录入</el-radio-button>
          </el-radio-group>
        </el-form-item>

        <template v-if="inputMode === 'csv'">
          <el-form-item label="导入明细">
            <el-input
              v-model="csvText"
              type="textarea"
              :rows="6"
              placeholder="每行一条记录，支持逗号/空格/Tab分隔，例如：&#10;player6460,100&#10;player6461,50.5"
            />
            <div class="mt-2 flex flex-wrap items-center gap-3 text-xs">
              <span class="text-slate-600">
                已解析有效行数：<strong class="text-emerald-600">{{ activeItems.length }}</strong> 行
              </span>
              <span class="text-slate-600">
                合计发放金额：<strong class="text-amber-600">{{ previewTotalAmount }}</strong>
              </span>
              <span v-if="parsedCsvResult.invalidLines.length > 0" class="text-rose-600">
                格式异常：{{ parsedCsvResult.invalidLines.length }} 行（第
                {{ parsedCsvResult.invalidLines.map((i) => i.lineNo).join('、') }} 行）
              </span>
            </div>
          </el-form-item>
        </template>

        <template v-else>
          <el-form-item label="发放列表">
            <div class="w-full space-y-2">
              <div
                v-for="(item, index) in grantForm.manualItems"
                :key="index"
                class="flex items-center gap-2"
              >
                <el-input v-model="item.account" placeholder="会员账号 / ID" style="flex: 1" />
                <el-input-number v-model="item.amount" :min="0.01" :precision="2" style="width: 160px" />
                <el-button
                  type="danger"
                  link
                  :icon="Delete"
                  :disabled="grantForm.manualItems.length <= 1"
                  @click="removeManualRow(index)"
                />
              </div>
              <div class="flex items-center justify-between pt-1">
                <el-button type="primary" link :icon="Plus" @click="addManualRow">添加一行</el-button>
                <span class="text-xs text-slate-600">
                  有效 {{ activeItems.length }} 笔，合计
                  <strong class="text-amber-600">{{ previewTotalAmount }}</strong>
                </span>
              </div>
            </div>
          </el-form-item>
        </template>
      </el-form>

      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitBatchGrant">
          确认一键发放
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>
