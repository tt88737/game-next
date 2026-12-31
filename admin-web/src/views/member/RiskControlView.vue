<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { Delete, Download, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  batchSameDeviceAction,
  createMemberBlacklist,
  deleteMemberBlacklist,
  fetchMemberBlacklist,
  fetchMemberLoginLogs,
  fetchSameDeviceRisk,
  fetchSameIpGroups,
  type SameDeviceBatchActionType
} from '@/api/member'
import BatchResultDialog from '@/components/BatchResultDialog.vue'
import MemberQuickDrawer from '@/components/MemberQuickDrawer.vue'
import type {
  BatchActionResultVO,
  MemberBlacklistRecord,
  MemberBlacklistType,
  MemberLoginLogRecord,
  PageResult,
  SameDeviceGroupRecord,
  SameIpGroupRecord
} from '@/types/api'
import { downloadCsvWithAuth } from '@/utils/download'
import { extractPageList, formatDateTime } from '@/utils/format'

const activeTab = ref<'login-logs' | 'same-ip' | 'same-device' | 'blacklist'>('login-logs')

// Tab 1: 登录日志
const logLoading = ref(false)
const logTableData = ref<MemberLoginLogRecord[]>([])
const logTotal = ref(0)
const logQuery = reactive({
  username: '',
  ip: '',
  page: 1,
  size: 15
})

// Tab 2: 同 IP 关联排查
const sameIpLoading = ref(false)
const sameIpData = ref<SameIpGroupRecord[]>([])

// Tab 3: 同设备指纹关联排查
const sameDeviceLoading = ref(false)
const sameDeviceData = ref<SameDeviceGroupRecord[]>([])
const selectedDeviceRows = ref<SameDeviceGroupRecord[]>([])
const deviceBatchLoading = ref(false)
const batchResultVisible = ref(false)
const batchResult = ref<BatchActionResultVO | null>(null)

const selectedDeviceUserIds = computed<number[]>(() => {
  const set = new Set<number>()
  for (const row of selectedDeviceRows.value) {
    if (Array.isArray(row.userIds)) {
      for (const rawId of row.userIds) {
        const num = Number(rawId)
        if (Number.isInteger(num) && num > 0) {
          set.add(num)
        }
      }
    }
  }
  return Array.from(set)
})

// 会员快捷抽屉
const quickDrawerVisible = ref(false)
const quickDrawerAccount = ref('')

// Tab 4: 黑白名单管理
const blacklistLoading = ref(false)
const blacklistExporting = ref(false)
const blacklistData = ref<MemberBlacklistRecord[]>([])
const blacklistTotal = ref(0)
const blacklistQuery = reactive({
  username: '',
  blockType: '' as MemberBlacklistType | '',
  page: 1,
  size: 15
})

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive({
  username: '',
  blockType: 'ACTIVITY' as MemberBlacklistType,
  reason: ''
})

const formRules: FormRules = {
  username: [{ required: true, message: '请输入会员账号', trigger: 'blur' }],
  blockType: [{ required: true, message: '请选择黑名单类型', trigger: 'change' }]
}

function unwrapList<T>(res: T[] | PageResult<T>): { list: T[]; total: number } {
  if (Array.isArray(res)) {
    return { list: res, total: res.length }
  }
  const list = extractPageList(res)
  return { list, total: res.total ?? list.length }
}

function formatAccounts(raw?: string[] | string): string[] {
  if (!raw) return []
  if (Array.isArray(raw)) return raw
  return raw
    .split(',')
    .map((item) => item.trim())
    .filter(Boolean)
}

function getBlacklistType(row: MemberBlacklistRecord): MemberBlacklistType | string {
  return row.blockType || row.blacklistType || row.type || ''
}

function getBlacklistTypeLabel(type: string): string {
  if (type === 'ACTIVITY') return '活动黑名单'
  if (type === 'BETTING') return '投注黑名单'
  if (type === 'WITHDRAW') return '提现风控观察'
  return type || '-'
}

async function loadLoginLogs(): Promise<void> {
  logLoading.value = true
  try {
    const res = await fetchMemberLoginLogs({
      username: logQuery.username.trim() || undefined,
      ip: logQuery.ip.trim() || undefined,
      page: logQuery.page,
      size: logQuery.size
    })
    const { list, total } = unwrapList(res)
    logTableData.value = list
    logTotal.value = total
  } finally {
    logLoading.value = false
  }
}

function handleLogSearch(): void {
  logQuery.page = 1
  void loadLoginLogs()
}

function handleLogReset(): void {
  logQuery.username = ''
  logQuery.ip = ''
  logQuery.page = 1
  void loadLoginLogs()
}

async function loadSameIpGroups(): Promise<void> {
  sameIpLoading.value = true
  try {
    const res = await fetchSameIpGroups()
    sameIpData.value = unwrapList(res).list
  } finally {
    sameIpLoading.value = false
  }
}

async function loadSameDeviceRisk(): Promise<void> {
  sameDeviceLoading.value = true
  try {
    const res = await fetchSameDeviceRisk()
    sameDeviceData.value = unwrapList(res).list
  } finally {
    sameDeviceLoading.value = false
  }
}

function openQuickDrawer(account: string): void {
  const acc = account.trim()
  if (!acc) return
  quickDrawerAccount.value = acc
  quickDrawerVisible.value = true
}

function openBlacklistForAccount(account: string): void {
  form.username = account.trim()
  form.blockType = 'ACTIVITY'
  form.reason = '同设备指纹多账号关联风控'
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function handleDeviceSelectionChange(rows: SameDeviceGroupRecord[]): void {
  selectedDeviceRows.value = rows
}

async function handleDeviceBatchAction(action: SameDeviceBatchActionType): Promise<void> {
  const userIds = selectedDeviceUserIds.value
  if (userIds.length === 0) {
    ElMessage.warning('所选记录未包含有效会员 ID，请刷新后重试')
    return
  }
  const labelMap: Record<SameDeviceBatchActionType, string> = {
    BLACKLIST_ACTIVITY: '批量加入活动黑名单',
    BLACKLIST_BETTING: '批量加入投注黑名单',
    BLACKLIST_BOTH: '批量双拉黑（活动+投注）',
    FREEZE_WITHDRAW_WATCH: '批量标记提现冻结观察'
  }
  let reason = '同设备指纹多账号关联风控'
  try {
    const { value } = await ElMessageBox.prompt(
      `将对所选设备关联的 ${userIds.length} 个去重会员执行「${labelMap[action]}」，可补充原因备注：`,
      labelMap[action],
      {
        confirmButtonText: '确认执行',
        cancelButtonText: '取消',
        inputValue: reason,
        inputPlaceholder: '请输入风控处置原因'
      }
    )
    reason = (value || reason).trim()
  } catch {
    return
  }

  deviceBatchLoading.value = true
  try {
    batchResult.value = await batchSameDeviceAction({
      userIds,
      action,
      reason: reason || undefined
    })
    batchResultVisible.value = true
    selectedDeviceRows.value = []
    await loadBlacklist()
  } finally {
    deviceBatchLoading.value = false
  }
}

async function handleExportBlacklistCsv(): Promise<void> {
  blacklistExporting.value = true
  try {
    await downloadCsvWithAuth(
      '/admin/member/risk/blacklist/export',
      {
        username: blacklistQuery.username.trim() || undefined,
        blockType: blacklistQuery.blockType || undefined
      },
      'risk-blacklist.csv'
    )
  } finally {
    blacklistExporting.value = false
  }
}

async function loadBlacklist(): Promise<void> {
  blacklistLoading.value = true
  try {
    const res = await fetchMemberBlacklist({
      username: blacklistQuery.username.trim() || undefined,
      blockType: blacklistQuery.blockType || undefined,
      page: blacklistQuery.page,
      size: blacklistQuery.size
    })
    const { list, total } = unwrapList(res)
    blacklistData.value = list
    blacklistTotal.value = total
  } finally {
    blacklistLoading.value = false
  }
}

function handleBlacklistSearch(): void {
  blacklistQuery.page = 1
  void loadBlacklist()
}

function handleBlacklistReset(): void {
  blacklistQuery.username = ''
  blacklistQuery.blockType = ''
  blacklistQuery.page = 1
  void loadBlacklist()
}

function openCreateBlacklist(): void {
  form.username = ''
  form.blockType = 'ACTIVITY'
  form.reason = ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function submitBlacklist(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    await createMemberBlacklist({
      username: form.username.trim(),
      blockType: form.blockType,
      reason: form.reason.trim() || undefined
    })
    ElMessage.success('已加入黑名单')
    dialogVisible.value = false
    await loadBlacklist()
  } finally {
    submitting.value = false
  }
}

async function handleDeleteBlacklist(row: MemberBlacklistRecord): Promise<void> {
  const account = row.username || row.account || String(row.id)
  try {
    await ElMessageBox.confirm(`确认将「${account}」移出黑名单吗？`, '移除黑名单', {
      type: 'warning',
      confirmButtonText: '确认移除',
      cancelButtonText: '取消'
    })
    await deleteMemberBlacklist(row.id)
    ElMessage.success('已移出黑名单')
    await loadBlacklist()
  } catch (error) {
    if (error !== 'cancel') {
      return
    }
  }
}

watch(activeTab, (tab) => {
  if (tab === 'login-logs' && logTableData.value.length === 0) {
    void loadLoginLogs()
  } else if (tab === 'same-ip' && sameIpData.value.length === 0) {
    void loadSameIpGroups()
  } else if (tab === 'same-device' && sameDeviceData.value.length === 0) {
    void loadSameDeviceRisk()
  } else if (tab === 'blacklist' && blacklistData.value.length === 0) {
    void loadBlacklist()
  }
})

onMounted(() => {
  void loadLoginLogs()
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab">
      <el-tab-pane label="登录日志" name="login-logs">
        <div class="search-bar">
          <el-input
            v-model="logQuery.username"
            placeholder="会员账号"
            clearable
            style="width: 190px"
            @keyup.enter="handleLogSearch"
          />
          <el-input
            v-model="logQuery.ip"
            placeholder="登录 IP 地址"
            clearable
            style="width: 190px"
            @keyup.enter="handleLogSearch"
          />
          <el-button type="primary" :icon="Search" @click="handleLogSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleLogReset">重置</el-button>
        </div>

        <el-table v-loading="logLoading" :data="logTableData" border stripe>
          <el-table-column prop="id" label="ID" width="90" />
          <el-table-column label="会员账号" min-width="140">
            <template #default="{ row }">
              {{ row.username || row.account || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="登录 IP" min-width="150">
            <template #default="{ row }">
              {{ row.loginIp || row.ip || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="设备 / User-Agent" min-width="260" show-overflow-tooltip>
            <template #default="{ row }">
              {{ row.userAgent || row.ua || row.deviceInfo || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag
                :type="row.loginStatus === 'FAIL' || row.status === 0 ? 'danger' : 'success'"
                size="small"
              >
                {{ row.loginStatus === 'FAIL' || row.status === 0 ? '失败' : '成功' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="登录时间" width="180">
            <template #default="{ row }">
              {{ formatDateTime(row.loginTime || row.createTime || row.createdAt) }}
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
            @current-change="loadLoginLogs"
            @size-change="loadLoginLogs"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane label="同 IP 关联排查" name="same-ip">
        <div class="search-bar">
          <el-button type="primary" :icon="Refresh" @click="loadSameIpGroups">刷新排查数据</el-button>
        </div>

        <el-table v-loading="sameIpLoading" :data="sameIpData" border stripe>
          <el-table-column label="登录 IP 地址" width="180">
            <template #default="{ row }">
              {{ row.ip || row.loginIp || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="关联账号数" width="120" align="center">
            <template #default="{ row }">
              <el-tag type="warning" size="small">
                {{ row.userCount ?? row.accountCount ?? formatAccounts(row.usernames ?? row.accounts).length }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="关联会员账号" min-width="320">
            <template #default="{ row }">
              <div style="display: flex; flex-wrap: wrap; gap: 6px">
                <el-tag
                  v-for="name in formatAccounts(row.usernames ?? row.accounts)"
                  :key="name"
                  size="small"
                  type="info"
                >
                  {{ name }}
                </el-tag>
                <span v-if="formatAccounts(row.usernames ?? row.accounts).length === 0">-</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="最近登录时间" width="180">
            <template #default="{ row }">
              {{ formatDateTime(row.lastLoginTime) }}
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="同设备指纹关联" name="same-device">
        <div class="search-bar">
          <el-button type="primary" :icon="Refresh" :loading="sameDeviceLoading" @click="loadSameDeviceRisk">
            刷新设备指纹排查
          </el-button>
        </div>

        <div
          v-if="selectedDeviceRows.length > 0"
          class="mb-3 flex flex-wrap items-center gap-2 rounded-lg border border-rose-200 bg-rose-50 px-3 py-2 text-sm dark:border-rose-800/60 dark:bg-rose-950/30"
        >
          <span class="text-slate-700 dark:text-slate-200">
            已选 <strong>{{ selectedDeviceRows.length }}</strong> 条设备记录（关联去重会员
            <strong>{{ selectedDeviceUserIds.length }}</strong> 个）
          </span>
          <el-button
            v-perm="'member:risk:save'"
            type="warning"
            size="small"
            :loading="deviceBatchLoading"
            @click="handleDeviceBatchAction('BLACKLIST_ACTIVITY')"
          >
            批量活动拉黑
          </el-button>
          <el-button
            v-perm="'member:risk:save'"
            type="danger"
            size="small"
            :loading="deviceBatchLoading"
            @click="handleDeviceBatchAction('BLACKLIST_BETTING')"
          >
            批量投注拉黑
          </el-button>
          <el-button
            v-perm="'member:risk:save'"
            type="danger"
            size="small"
            plain
            :loading="deviceBatchLoading"
            @click="handleDeviceBatchAction('BLACKLIST_BOTH')"
          >
            批量双拉黑
          </el-button>
          <el-button
            v-perm="'member:risk:save'"
            type="primary"
            size="small"
            :loading="deviceBatchLoading"
            @click="handleDeviceBatchAction('FREEZE_WITHDRAW_WATCH')"
          >
            提现冻结观察
          </el-button>
        </div>

        <el-table
          v-loading="sameDeviceLoading"
          :data="sameDeviceData"
          border
          stripe
          @selection-change="handleDeviceSelectionChange"
        >
          <el-table-column type="selection" width="46" align="center" />
          <el-table-column label="设备指纹 Hash" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">
              <span class="font-mono text-xs">
                {{ row.deviceFp || row.deviceFingerprint || row.fp || '-' }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="关联账号数" width="120" align="center">
            <template #default="{ row }">
              <el-tag type="danger" size="small">
                {{ row.userCount ?? row.accountCount ?? formatAccounts(row.usernames ?? row.accounts).length }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="关联会员账号（点击查看详情 / 拉黑）" min-width="360">
            <template #default="{ row }">
              <div class="flex flex-wrap items-center gap-2">
                <div
                  v-for="name in formatAccounts(row.usernames ?? row.accounts)"
                  :key="name"
                  class="inline-flex items-center gap-1 rounded border border-slate-200 bg-slate-50 px-2 py-0.5 text-xs dark:border-slate-700 dark:bg-slate-800"
                >
                  <el-button type="primary" link size="small" @click="openQuickDrawer(name)">
                    {{ name }}
                  </el-button>
                  <el-button
                    v-perm="'member:risk:save'"
                    type="danger"
                    link
                    size="small"
                    @click="openBlacklistForAccount(name)"
                  >
                    拉黑
                  </el-button>
                </div>
                <span v-if="formatAccounts(row.usernames ?? row.accounts).length === 0">-</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="最近登录时间" width="180">
            <template #default="{ row }">
              {{ formatDateTime(row.lastLoginTime) }}
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="风控黑名单" name="blacklist">
        <div class="search-bar">
          <el-input
            v-model="blacklistQuery.username"
            placeholder="会员账号"
            clearable
            style="width: 190px"
            @keyup.enter="handleBlacklistSearch"
          />
          <el-select
            v-model="blacklistQuery.blockType"
            placeholder="限制类型"
            clearable
            style="width: 160px"
          >
            <el-option label="活动黑名单" value="ACTIVITY" />
            <el-option label="投注黑名单" value="BETTING" />
            <el-option label="提现风控观察" value="WITHDRAW" />
          </el-select>
          <el-button type="primary" :icon="Search" @click="handleBlacklistSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleBlacklistReset">重置</el-button>
          <el-button
            v-perm="'member:risk:list'"
            :icon="Download"
            :loading="blacklistExporting"
            @click="handleExportBlacklistCsv"
          >
            导出 CSV
          </el-button>
          <el-button
            v-perm="'member:risk:save'"
            type="primary"
            :icon="Plus"
            @click="openCreateBlacklist"
          >
            新增黑名单
          </el-button>
        </div>

        <el-table v-loading="blacklistLoading" :data="blacklistData" border stripe>
          <el-table-column prop="id" label="ID" width="90" />
          <el-table-column label="会员账号" min-width="140">
            <template #default="{ row }">
              {{ row.username || row.account || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="限制类型" width="140" align="center">
            <template #default="{ row }">
              <el-tag
                :type="
                  getBlacklistType(row) === 'BETTING' || getBlacklistType(row) === 'WITHDRAW'
                    ? 'danger'
                    : 'warning'
                "
                size="small"
              >
                {{ getBlacklistTypeLabel(getBlacklistType(row)) }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="拉黑原因" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">
              {{ row.reason || row.remark || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="操作人" width="120">
            <template #default="{ row }">
              {{ row.operator || row.createdBy || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="180">
            <template #default="{ row }">
              {{ formatDateTime(row.createTime || row.createdAt) }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="110" fixed="right" align="center">
            <template #default="{ row }">
              <el-button
                v-perm="'member:risk:save'"
                type="danger"
                link
                :icon="Delete"
                @click="handleDeleteBlacklist(row)"
              >
                移除
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="blacklistQuery.page"
            v-model:page-size="blacklistQuery.size"
            :total="blacklistTotal"
            :page-sizes="[15, 30, 50]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadBlacklist"
            @size-change="loadBlacklist"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-dialog v-model="dialogVisible" title="新增会员黑名单" width="460px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="formRules" label-width="96px">
        <el-form-item label="会员账号" prop="username">
          <el-input v-model="form.username" placeholder="请输入要限制的会员账号" />
        </el-form-item>
        <el-form-item label="限制类型" prop="blockType">
          <el-select v-model="form.blockType" style="width: 100%">
            <el-option label="活动黑名单 (ACTIVITY)" value="ACTIVITY" />
            <el-option label="投注黑名单 (BETTING)" value="BETTING" />
            <el-option label="提现风控观察 (WITHDRAW)" value="WITHDRAW" />
          </el-select>
        </el-form-item>
        <el-form-item label="拉黑原因" prop="reason">
          <el-input
            v-model="form.reason"
            type="textarea"
            :rows="3"
            placeholder="请输入风控原因或备注（可选）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitBlacklist">确认添加</el-button>
      </template>
    </el-dialog>

    <MemberQuickDrawer v-model="quickDrawerVisible" :account="quickDrawerAccount" />

    <BatchResultDialog
      v-model="batchResultVisible"
      title="同设备关联批量风控结果"
      :result="batchResult"
    />
  </div>
</template>
