<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import Decimal from 'decimal.js'
import { Delete, Plus, Refresh, Search, WarningFilled } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  deleteThirdBlacklist,
  fetchGameProviders,
  fetchThirdBlacklist,
  fetchThirdHighWinAlerts,
  saveThirdBlacklist
} from '@/api/game'
import MemberQuickDrawer from '@/components/MemberQuickDrawer.vue'
import type {
  GameProviderRecord,
  PageResult,
  ThirdBlacklistRecord,
  ThirdBlacklistSaveParams,
  ThirdHighWinAlertRecord
} from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

defineOptions({ name: 'GameThirdRisk' })

const activeTab = ref<'alerts' | 'blacklist'>('alerts')

// ==================== 厂商选项 ====================
const providerOptions = ref<Array<{ label: string; value: string }>>([])

async function loadProviders(): Promise<void> {
  try {
    const res = await fetchGameProviders()
    const list = Array.isArray(res) ? res : extractPageList(res as PageResult<GameProviderRecord>)
    providerOptions.value = list.map((item) => ({
      label: item.providerName ? `${item.providerName} (${item.providerCode})` : item.providerCode,
      value: item.providerCode
    }))
  } catch {
    providerOptions.value = []
  }
}

// ==================== 会员全景抽屉 ====================
const memberDrawerVisible = ref(false)
const drawerUserId = ref<string | number | null>(null)
const drawerAccount = ref('')

function openMemberDrawer(row: {
  userId?: string | number
  account?: string
  username?: string
  memberAccount?: string
}): void {
  if (!row.userId && !row.account && !row.username && !row.memberAccount) {
    return
  }
  drawerUserId.value = row.userId ?? null
  drawerAccount.value = row.account || row.username || row.memberAccount || ''
  memberDrawerVisible.value = true
}

function resolveAccountDisplay(row: {
  account?: string
  username?: string
  memberAccount?: string
}): string {
  return row.account || row.username || row.memberAccount || '-'
}

// ==================== Tab 1: 三方异常大额盈利告警 ====================
const alertsLoading = ref(false)
const alertsList = ref<ThirdHighWinAlertRecord[]>([])
const alertsTotal = ref(0)
const blockingAlertKey = ref('')

const alertQuery = reactive({
  pageNo: 1,
  pageSize: 15,
  minWinAmount: 500 as number | undefined,
  providerCode: ''
})

function calcNetProfit(row: ThirdHighWinAlertRecord): Decimal {
  if (row.netProfit !== undefined && row.netProfit !== null && row.netProfit !== '') {
    try {
      return new Decimal(row.netProfit)
    } catch {
      return new Decimal(0)
    }
  }
  try {
    return new Decimal(row.winAmount || 0).minus(new Decimal(row.betAmount || 0))
  } catch {
    return new Decimal(0)
  }
}

function netProfitMeta(row: ThirdHighWinAlertRecord): {
  text: string
  type: 'success' | 'danger' | 'info'
} {
  const net = calcNetProfit(row)
  if (net.gt(0)) {
    return { text: `+${net.toFixed(2)}`, type: 'success' }
  }
  if (net.lt(0)) {
    return { text: net.toFixed(2), type: 'danger' }
  }
  return { text: '0.00', type: 'info' }
}

function formatMultiplier(row: ThirdHighWinAlertRecord): string {
  if (row.multiplier !== undefined && row.multiplier !== null && row.multiplier !== '') {
    try {
      return `${new Decimal(row.multiplier).toFixed(2)}x`
    } catch {
      return `${row.multiplier}x`
    }
  }
  try {
    const bet = new Decimal(row.betAmount || 0)
    const win = new Decimal(row.winAmount || 0)
    if (bet.lte(0)) return '-'
    return `${win.div(bet).toFixed(2)}x`
  } catch {
    return '-'
  }
}

async function loadAlerts(): Promise<void> {
  alertsLoading.value = true
  try {
    const res = await fetchThirdHighWinAlerts({
      pageNo: alertQuery.pageNo,
      pageSize: alertQuery.pageSize,
      minWinAmount:
        alertQuery.minWinAmount !== undefined && alertQuery.minWinAmount !== null
          ? alertQuery.minWinAmount
          : undefined,
      providerCode: alertQuery.providerCode.trim() || undefined
    })
    if (Array.isArray(res)) {
      alertsList.value = res
      alertsTotal.value = res.length
    } else {
      const pageRes = res as PageResult<ThirdHighWinAlertRecord>
      alertsList.value = extractPageList(pageRes)
      alertsTotal.value = pageRes.total ?? alertsList.value.length
    }
  } finally {
    alertsLoading.value = false
  }
}

function handleAlertSearch(): void {
  alertQuery.pageNo = 1
  void loadAlerts()
}

function handleAlertReset(): void {
  alertQuery.minWinAmount = 500
  alertQuery.providerCode = ''
  alertQuery.pageNo = 1
  void loadAlerts()
}

async function handleBlockFromAlert(row: ThirdHighWinAlertRecord): Promise<void> {
  const displayAccount = resolveAccountDisplay(row)
  const key = `${row.userId}_${row.providerCode}_${row.roundOrderNo}`
  try {
    const { value: reason } = await ElMessageBox.prompt(
      `确认将「${displayAccount} (#${row.userId})」拉入厂商「${row.providerCode}」准入黑名单？`,
      '拉黑该厂商',
      {
        confirmButtonText: '确认封禁',
        cancelButtonText: '取消',
        inputPlaceholder: '请输入封禁原因',
        inputValue: `大额异常盈利告警封禁（局号: ${row.roundOrderNo}）`,
        inputValidator: (val) => {
          if (!val || !val.trim()) {
            return '请填写封禁原因'
          }
          return true
        }
      }
    )

    blockingAlertKey.value = key
    const payload: ThirdBlacklistSaveParams = {
      userId: row.userId,
      account: displayAccount !== '-' ? displayAccount : undefined,
      providerCode: row.providerCode,
      reason: reason.trim()
    }
    await saveThirdBlacklist(payload)
    ElMessage.success(`已将该会员拉入 ${row.providerCode} 黑名单`)
    if (blacklistLoadedOnce.value) {
      void loadBlacklist()
    }
  } catch (err) {
    if (err !== 'cancel' && err !== 'close') {
      throw err
    }
  } finally {
    blockingAlertKey.value = ''
  }
}

// ==================== Tab 2: 厂商级准入黑名单 ====================
const blacklistLoading = ref(false)
const blacklistList = ref<ThirdBlacklistRecord[]>([])
const blacklistTotal = ref(0)
const blacklistLoadedOnce = ref(false)
const deletingId = ref<string | number | null>(null)

const blacklistQuery = reactive({
  pageNo: 1,
  pageSize: 15,
  keyword: '',
  providerCode: ''
})

async function loadBlacklist(): Promise<void> {
  blacklistLoading.value = true
  try {
    const kw = blacklistQuery.keyword.trim()
    const isNumericId = /^\d+$/.test(kw)
    const res = await fetchThirdBlacklist({
      pageNo: blacklistQuery.pageNo,
      pageSize: blacklistQuery.pageSize,
      keyword: kw || undefined,
      userId: isNumericId ? kw : undefined,
      account: kw && !isNumericId ? kw : undefined,
      providerCode: blacklistQuery.providerCode.trim() || undefined
    })
    if (Array.isArray(res)) {
      blacklistList.value = res
      blacklistTotal.value = res.length
    } else {
      const pageRes = res as PageResult<ThirdBlacklistRecord>
      blacklistList.value = extractPageList(pageRes)
      blacklistTotal.value = pageRes.total ?? blacklistList.value.length
    }
    blacklistLoadedOnce.value = true
  } finally {
    blacklistLoading.value = false
  }
}

function handleBlacklistSearch(): void {
  blacklistQuery.pageNo = 1
  void loadBlacklist()
}

function handleBlacklistReset(): void {
  blacklistQuery.keyword = ''
  blacklistQuery.providerCode = ''
  blacklistQuery.pageNo = 1
  void loadBlacklist()
}

async function handleDeleteBlacklist(row: ThirdBlacklistRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认解除会员「${resolveAccountDisplay(row)} (#${row.userId})」在厂商「${row.providerCode}」的封禁状态？`,
      '解除封禁',
      {
        type: 'warning',
        confirmButtonText: '确认解除',
        cancelButtonText: '取消'
      }
    )
    deletingId.value = row.id
    await deleteThirdBlacklist(row.id)
    ElMessage.success('已解除厂商封禁')
    await loadBlacklist()
  } catch (err) {
    if (err !== 'cancel' && err !== 'close') {
      throw err
    }
  } finally {
    deletingId.value = null
  }
}

// ==================== 新增厂商封禁弹窗 ====================
const createDialogVisible = ref(false)
const createSubmitting = ref(false)
const createFormRef = ref<FormInstance>()

const createForm = reactive({
  memberKey: '',
  providerCode: 'ALL',
  reason: ''
})

const createRules: FormRules = {
  memberKey: [{ required: true, message: '请输入会员ID或会员账号', trigger: 'blur' }],
  providerCode: [{ required: true, message: '请选择封禁厂商', trigger: 'change' }],
  reason: [{ required: true, message: '请输入封禁原因', trigger: 'blur' }]
}

function openCreateDialog(): void {
  createForm.memberKey = ''
  createForm.providerCode = 'ALL'
  createForm.reason = ''
  createDialogVisible.value = true
  createFormRef.value?.clearValidate()
}

async function submitCreateBlacklist(): Promise<void> {
  const valid = await createFormRef.value?.validate().catch(() => false)
  if (!valid) return

  const key = createForm.memberKey.trim()
  const isNumericId = /^\d+$/.test(key)
  const payload: ThirdBlacklistSaveParams = {
    userId: isNumericId ? Number(key) : undefined,
    account: !isNumericId ? key : undefined,
    providerCode: createForm.providerCode.trim().toUpperCase(),
    reason: createForm.reason.trim()
  }

  createSubmitting.value = true
  try {
    await saveThirdBlacklist(payload)
    ElMessage.success('新增厂商封禁成功')
    createDialogVisible.value = false
    await loadBlacklist()
  } finally {
    createSubmitting.value = false
  }
}

function handleTabChange(name: string | number): void {
  if (name === 'blacklist' && !blacklistLoadedOnce.value) {
    void loadBlacklist()
  }
}

onMounted(() => {
  void loadProviders()
  void loadAlerts()
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab" @tab-change="handleTabChange">
      <!-- Tab 1: 三方异常大额盈利告警 -->
      <el-tab-pane label="三方异常大额盈利告警" name="alerts">
        <div class="search-bar">
          <div class="flex items-center gap-2">
            <span class="text-sm text-slate-600">最低派彩金额</span>
            <el-input-number
              v-model="alertQuery.minWinAmount"
              :min="0"
              :step="100"
              :precision="2"
              controls-position="right"
              placeholder="默认 500"
              style="width: 150px"
              @keyup.enter="handleAlertSearch"
            />
          </div>
          <el-select
            v-model="alertQuery.providerCode"
            placeholder="筛选厂商"
            clearable
            filterable
            allow-create
            default-first-option
            style="width: 200px"
            @change="handleAlertSearch"
          >
            <el-option
              v-for="item in providerOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
          <el-button type="primary" :icon="Search" @click="handleAlertSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleAlertReset">重置</el-button>
        </div>

        <el-table v-loading="alertsLoading" :data="alertsList" border stripe>
          <el-table-column prop="roundOrderNo" label="局号" min-width="180" show-overflow-tooltip />
          <el-table-column label="会员" min-width="150" show-overflow-tooltip>
            <template #default="{ row }">
              <el-button link type="primary" @click="openMemberDrawer(row)">
                {{ resolveAccountDisplay(row) }}
                <span class="ml-1 text-xs text-slate-400">(#{{ row.userId }})</span>
              </el-button>
            </template>
          </el-table-column>
          <el-table-column label="游戏 / 厂商" min-width="170" show-overflow-tooltip>
            <template #default="{ row }">
              <div class="flex items-center gap-1.5">
                <el-tag size="small" type="info">{{ row.providerCode }}</el-tag>
                <span class="truncate">{{ row.gameName || row.gameCode || '-' }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="下注额" width="120" align="right">
            <template #default="{ row }">{{ formatAmount(row.betAmount) }}</template>
          </el-table-column>
          <el-table-column label="派彩金额" width="130" align="right">
            <template #default="{ row }">
              <span class="font-semibold text-amber-600">{{ formatAmount(row.winAmount) }}</span>
            </template>
          </el-table-column>
          <el-table-column label="净盈亏" width="125" align="right">
            <template #default="{ row }">
              <el-tag :type="netProfitMeta(row).type" size="small" effect="plain">
                {{ netProfitMeta(row).text }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="倍数" width="100" align="right">
            <template #default="{ row }">
              <el-tag type="warning" size="small" effect="light">
                {{ formatMultiplier(row) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="时间" width="170">
            <template #default="{ row }">
              {{ formatDateTime(row.settleTime || row.createTime) }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="130" fixed="right" align="center">
            <template #default="{ row }">
              <el-button
                v-perm="'game:thirdrisk:save'"
                type="danger"
                link
                :icon="WarningFilled"
                :loading="blockingAlertKey === `${row.userId}_${row.providerCode}_${row.roundOrderNo}`"
                @click="handleBlockFromAlert(row)"
              >
                拉黑该厂商
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="alertQuery.pageNo"
            v-model:page-size="alertQuery.pageSize"
            :total="alertsTotal"
            :page-sizes="[15, 30, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadAlerts"
            @size-change="handleAlertSearch"
          />
        </div>
      </el-tab-pane>

      <!-- Tab 2: 厂商级准入黑名单 -->
      <el-tab-pane label="厂商级准入黑名单" name="blacklist">
        <div class="search-bar flex-wrap justify-between">
          <div class="flex flex-wrap items-center gap-2">
            <el-input
              v-model="blacklistQuery.keyword"
              placeholder="会员ID / 会员账号"
              clearable
              style="width: 180px"
              @keyup.enter="handleBlacklistSearch"
            />
            <el-select
              v-model="blacklistQuery.providerCode"
              placeholder="厂商编码"
              clearable
              filterable
              allow-create
              default-first-option
              style="width: 200px"
              @change="handleBlacklistSearch"
            >
              <el-option label="全部厂商 (ALL)" value="ALL" />
              <el-option
                v-for="item in providerOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
            <el-button type="primary" :icon="Search" @click="handleBlacklistSearch">查询</el-button>
            <el-button :icon="Refresh" @click="handleBlacklistReset">重置</el-button>
          </div>
          <el-button
            v-perm="'game:thirdrisk:save'"
            type="primary"
            :icon="Plus"
            @click="openCreateDialog"
          >
            新增厂商封禁
          </el-button>
        </div>

        <el-table v-loading="blacklistLoading" :data="blacklistList" border stripe>
          <el-table-column prop="id" label="ID" width="90" align="center" />
          <el-table-column label="会员" min-width="160" show-overflow-tooltip>
            <template #default="{ row }">
              <el-button link type="primary" @click="openMemberDrawer(row)">
                {{ resolveAccountDisplay(row) }}
                <span class="ml-1 text-xs text-slate-400">(#{{ row.userId }})</span>
              </el-button>
            </template>
          </el-table-column>
          <el-table-column label="厂商编码" width="150" align="center">
            <template #default="{ row }">
              <el-tag :type="row.providerCode === 'ALL' ? 'danger' : 'warning'" size="small">
                {{ row.providerCode === 'ALL' ? 'ALL (全部厂商)' : row.providerCode }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="reason" label="封禁原因" min-width="220" show-overflow-tooltip />
          <el-table-column prop="operatorName" label="操作人" width="130" show-overflow-tooltip />
          <el-table-column label="创建时间" width="170">
            <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="120" fixed="right" align="center">
            <template #default="{ row }">
              <el-button
                v-perm="'game:thirdrisk:save'"
                type="success"
                link
                :icon="Delete"
                :loading="deletingId === row.id"
                @click="handleDeleteBlacklist(row)"
              >
                解除封禁
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="blacklistQuery.pageNo"
            v-model:page-size="blacklistQuery.pageSize"
            :total="blacklistTotal"
            :page-sizes="[15, 30, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadBlacklist"
            @size-change="handleBlacklistSearch"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <!-- 新增厂商封禁弹窗 -->
    <el-dialog
      v-model="createDialogVisible"
      title="新增厂商封禁"
      width="480px"
      destroy-on-close
    >
      <el-form
        ref="createFormRef"
        :model="createForm"
        :rules="createRules"
        label-width="100px"
      >
        <el-form-item label="会员ID/账号" prop="memberKey">
          <el-input
            v-model="createForm.memberKey"
            placeholder="请输入会员ID或会员账号"
            clearable
          />
        </el-form-item>
        <el-form-item label="封禁厂商" prop="providerCode">
          <el-select
            v-model="createForm.providerCode"
            placeholder="请选择厂商或 ALL"
            filterable
            allow-create
            default-first-option
            style="width: 100%"
          >
            <el-option label="ALL - 全部三方厂商" value="ALL" />
            <el-option
              v-for="item in providerOptions"
              :key="item.value"
              :label="item.label"
              :value="item.value"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="封禁原因" prop="reason">
          <el-input
            v-model="createForm.reason"
            type="textarea"
            :rows="3"
            maxlength="255"
            show-word-limit
            placeholder="请输入封禁原因"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="createSubmitting" @click="submitCreateBlacklist">
          确认封禁
        </el-button>
      </template>
    </el-dialog>

    <!-- 会员全景抽屉 -->
    <MemberQuickDrawer
      v-model="memberDrawerVisible"
      :user-id="drawerUserId"
      :account="drawerAccount"
    />
  </div>
</template>
