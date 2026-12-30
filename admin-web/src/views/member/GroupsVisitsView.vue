<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Bell, Delete, Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import {
  ElMessage,
  ElMessageBox,
  type FormInstance,
  type FormRules,
  type TableInstance
} from 'element-plus'
import MemberQuickDrawer from '@/components/MemberQuickDrawer.vue'
import {
  createMemberVisit,
  deleteMemberGroup,
  fetchMemberGroups,
  fetchMemberVisits,
  fetchWakeupRadar,
  saveMemberGroup,
  submitWakeupBatch
} from '@/api/member'
import type {
  MemberGroupRecord,
  MemberVisitRecord,
  PageResult,
  WakeupRadarRecord
} from '@/types/api'
import { extractPageList, formatAmount, formatDateTime } from '@/utils/format'

const activeTab = ref<'groups' | 'visits' | 'wakeup'>('groups')

// ==================== Tab 1: 会员分组 ====================
const groupLoading = ref(false)
const groupList = ref<MemberGroupRecord[]>([])

const groupDialogVisible = ref(false)
const groupSubmitting = ref(false)
const groupIsEdit = ref(false)
const groupEditId = ref<string | number | null>(null)
const groupFormRef = ref<FormInstance>()

const groupForm = reactive({
  groupName: '',
  remark: '',
  sortOrder: 0,
  status: 1
})

const groupRules: FormRules = {
  groupName: [{ required: true, message: '请输入分组名称', trigger: 'blur' }]
}

async function loadGroups(): Promise<void> {
  groupLoading.value = true
  try {
    const res = await fetchMemberGroups()
    groupList.value = Array.isArray(res) ? res : extractPageList(res)
  } finally {
    groupLoading.value = false
  }
}

function openCreateGroup(): void {
  groupIsEdit.value = false
  groupEditId.value = null
  groupForm.groupName = ''
  groupForm.remark = ''
  groupForm.sortOrder = 0
  groupForm.status = 1
  groupDialogVisible.value = true
  groupFormRef.value?.clearValidate()
}

function openEditGroup(row: MemberGroupRecord): void {
  groupIsEdit.value = true
  groupEditId.value = row.id
  groupForm.groupName = row.groupName || ''
  groupForm.remark = row.remark || ''
  groupForm.sortOrder = row.sortOrder ?? 0
  groupForm.status = row.status ?? 1
  groupDialogVisible.value = true
  groupFormRef.value?.clearValidate()
}

async function submitGroup(): Promise<void> {
  if (!groupFormRef.value) return
  const valid = await groupFormRef.value.validate().catch(() => false)
  if (!valid) return

  groupSubmitting.value = true
  try {
    await saveMemberGroup({
      id: groupIsEdit.value && groupEditId.value !== null ? groupEditId.value : undefined,
      groupName: groupForm.groupName.trim(),
      remark: groupForm.remark.trim() || undefined,
      sortOrder: groupForm.sortOrder,
      status: groupForm.status
    })
    ElMessage.success(groupIsEdit.value ? '会员分组已更新' : '会员分组已创建')
    groupDialogVisible.value = false
    await loadGroups()
  } finally {
    groupSubmitting.value = false
  }
}

async function handleDeleteGroup(row: MemberGroupRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(`确认删除会员分组「${row.groupName}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消'
    })
    await deleteMemberGroup(row.id)
    ElMessage.success('会员分组已删除')
    await loadGroups()
  } catch (error) {
    if (error !== 'cancel') {
      return
    }
  }
}

// ==================== Tab 2: 用户回访记录 ====================
const visitLoading = ref(false)
const visitList = ref<MemberVisitRecord[]>([])
const visitTotal = ref(0)

const visitQuery = reactive({
  username: '',
  page: 1,
  size: 15
})

const visitDialogVisible = ref(false)
const visitSubmitting = ref(false)
const visitFormRef = ref<FormInstance>()

const visitResultOptions = ['已接通-正常', '已接通-已召回', '未接通', '拒绝沟通', '承诺充值', '其他']

const visitForm = reactive({
  userId: '',
  visitResult: '',
  remark: ''
})

const visitRules: FormRules = {
  userId: [
    { required: true, message: '请输入会员 ID', trigger: 'blur' },
    { pattern: /^\d+$/, message: '会员 ID 必须为正整数', trigger: 'blur' }
  ],
  visitResult: [{ required: true, message: '请选择或输入回访结果', trigger: 'change' }]
}

async function loadVisits(): Promise<void> {
  visitLoading.value = true
  try {
    const res = await fetchMemberVisits({
      username: visitQuery.username.trim() || undefined,
      page: visitQuery.page,
      size: visitQuery.size
    })
    if (Array.isArray(res)) {
      visitList.value = res
      visitTotal.value = res.length
    } else {
      const pageRes = res as PageResult<MemberVisitRecord>
      visitList.value = extractPageList(pageRes)
      visitTotal.value = pageRes.total ?? visitList.value.length
    }
  } finally {
    visitLoading.value = false
  }
}

function handleVisitSearch(): void {
  visitQuery.page = 1
  void loadVisits()
}

function handleVisitReset(): void {
  visitQuery.username = ''
  visitQuery.page = 1
  void loadVisits()
}

function openCreateVisit(): void {
  visitForm.userId = ''
  visitForm.visitResult = ''
  visitForm.remark = ''
  visitDialogVisible.value = true
  visitFormRef.value?.clearValidate()
}

async function submitVisit(): Promise<void> {
  if (!visitFormRef.value) return
  const valid = await visitFormRef.value.validate().catch(() => false)
  if (!valid) return

  visitSubmitting.value = true
  try {
    await createMemberVisit({
      userId: Number(visitForm.userId.trim()),
      visitResult: visitForm.visitResult.trim(),
      remark: visitForm.remark.trim() || undefined
    })
    ElMessage.success('回访记录登记成功')
    visitDialogVisible.value = false
    await loadVisits()
  } finally {
    visitSubmitting.value = false
  }
}

// ==================== Tab 3: 流失唤醒雷达 ====================
const wakeupLoading = ref(false)
const wakeupList = ref<WakeupRadarRecord[]>([])
const wakeupTotal = ref(0)
const wakeupTableRef = ref<TableInstance>()
const selectedWakeupRows = ref<WakeupRadarRecord[]>([])

const wakeupQuery = reactive({
  inactiveDays: 7 as number | undefined,
  onlyNeverRecharged: false,
  minHistoryRecharge: undefined as number | undefined,
  pageNo: 1,
  pageSize: 15
})

const inactiveDayOptions = [
  { label: '3 天未登录', value: 3 },
  { label: '7 天未登录', value: 7 },
  { label: '14 天未登录', value: 14 },
  { label: '30 天未登录', value: 30 }
]

const memberDrawerVisible = ref(false)
const drawerUserId = ref<string | number | null>(null)
const drawerAccount = ref('')

const wakeupDialogVisible = ref(false)
const wakeupSubmitting = ref(false)
const wakeupFormRef = ref<FormInstance>()
const wakeupTargetUsers = ref<WakeupRadarRecord[]>([])

const messageTemplates = [
  {
    key: 'return_gift',
    label: '老友回归礼金',
    title: '老友回归专属礼金已到账',
    content: '亲爱的会员，好久不见！平台为您准备了专属回归唤醒礼金，登录即可查收，祝您游戏愉快！'
  },
  {
    key: 'first_recharge',
    label: '注册未首充专享',
    title: '新手首充专享加赠福利',
    content: '欢迎加入我们！现在完成首次充值即可解锁新手加赠与首充兜底保障，千万别错过哦！'
  },
  {
    key: 'vip_recall',
    label: 'VIP 专属召回',
    title: 'VIP 专属回归礼遇邀请',
    content: '尊贵的会员，您的专属客服为您预留了回归体验彩金，欢迎随时回归体验全新热门赛事与活动！'
  }
]

const wakeupForm = reactive({
  sendSiteMessage: true,
  templateKey: '',
  messageTitle: '老友回归专属礼金已到账',
  messageContent:
    '亲爱的会员，好久不见！平台为您准备了专属回归唤醒礼金，登录即可查收，祝您游戏愉快！',
  grantBonus: false,
  bonusAmount: 18,
  turnoverMultiplier: 1
})

const wakeupTargetSummary = computed(() => {
  const names = wakeupTargetUsers.value
    .slice(0, 5)
    .map((item) => resolveWakeupAccount(item))
    .join('、')
  if (wakeupTargetUsers.value.length > 5) {
    return `${names} 等 ${wakeupTargetUsers.value.length} 位会员`
  }
  return `${names}（共 ${wakeupTargetUsers.value.length} 位）`
})

function resolveWakeupUserId(row: WakeupRadarRecord): string | number {
  return row.userId ?? row.id ?? ''
}

function resolveWakeupAccount(row: WakeupRadarRecord): string {
  return row.account || row.username || row.memberAccount || String(resolveWakeupUserId(row))
}

function openMemberDrawer(row: WakeupRadarRecord): void {
  drawerUserId.value = resolveWakeupUserId(row)
  drawerAccount.value = resolveWakeupAccount(row)
  memberDrawerVisible.value = true
}

function handleWakeupSelectionChange(rows: WakeupRadarRecord[]): void {
  selectedWakeupRows.value = rows
}

async function loadWakeupRadar(): Promise<void> {
  wakeupLoading.value = true
  try {
    const res = await fetchWakeupRadar({
      inactiveDays: wakeupQuery.inactiveDays,
      onlyNeverRecharged: wakeupQuery.onlyNeverRecharged || undefined,
      minHistoryRecharge:
        wakeupQuery.minHistoryRecharge !== undefined && wakeupQuery.minHistoryRecharge > 0
          ? wakeupQuery.minHistoryRecharge
          : undefined,
      pageNo: wakeupQuery.pageNo,
      pageSize: wakeupQuery.pageSize
    })
    if (Array.isArray(res)) {
      wakeupList.value = res
      wakeupTotal.value = res.length
    } else {
      const pageRes = res as PageResult<WakeupRadarRecord>
      wakeupList.value = extractPageList(pageRes)
      wakeupTotal.value = pageRes.total ?? wakeupList.value.length
    }
  } finally {
    wakeupLoading.value = false
  }
}

function handleWakeupSearch(): void {
  wakeupQuery.pageNo = 1
  void loadWakeupRadar()
}

function handleWakeupReset(): void {
  wakeupQuery.inactiveDays = 7
  wakeupQuery.onlyNeverRecharged = false
  wakeupQuery.minHistoryRecharge = undefined
  wakeupQuery.pageNo = 1
  void loadWakeupRadar()
}

function openWakeupDialog(targets?: WakeupRadarRecord[]): void {
  const list = targets && targets.length > 0 ? targets : selectedWakeupRows.value
  if (list.length === 0) {
    ElMessage.warning('请先勾选需要唤醒的沉默会员')
    return
  }
  wakeupTargetUsers.value = list
  wakeupForm.sendSiteMessage = true
  wakeupForm.templateKey = 'return_gift'
  wakeupForm.messageTitle = messageTemplates[0].title
  wakeupForm.messageContent = messageTemplates[0].content
  wakeupForm.grantBonus = false
  wakeupForm.bonusAmount = 18
  wakeupForm.turnoverMultiplier = 1
  wakeupDialogVisible.value = true
  wakeupFormRef.value?.clearValidate()
}

function handleTemplateChange(key: string): void {
  const tpl = messageTemplates.find((item) => item.key === key)
  if (!tpl) return
  wakeupForm.messageTitle = tpl.title
  wakeupForm.messageContent = tpl.content
}

async function submitWakeup(): Promise<void> {
  if (!wakeupForm.sendSiteMessage && !wakeupForm.grantBonus) {
    ElMessage.warning('请至少勾选「发送站内信」或「发放唤醒彩金」之一')
    return
  }
  if (wakeupForm.sendSiteMessage) {
    if (!wakeupForm.messageTitle.trim()) {
      ElMessage.warning('请输入站内信标题')
      return
    }
    if (!wakeupForm.messageContent.trim()) {
      ElMessage.warning('请输入站内信内容')
      return
    }
  }
  if (wakeupForm.grantBonus && (!wakeupForm.bonusAmount || wakeupForm.bonusAmount <= 0)) {
    ElMessage.warning('请输入大于 0 的唤醒彩金金额')
    return
  }

  const userIds = wakeupTargetUsers.value
    .map((item) => resolveWakeupUserId(item))
    .filter((id) => id !== '')

  if (userIds.length === 0) {
    ElMessage.warning('目标会员列表为空')
    return
  }

  wakeupSubmitting.value = true
  try {
    await submitWakeupBatch({
      userIds,
      sendSiteMessage: wakeupForm.sendSiteMessage,
      messageTitle: wakeupForm.sendSiteMessage ? wakeupForm.messageTitle.trim() : undefined,
      messageContent: wakeupForm.sendSiteMessage ? wakeupForm.messageContent.trim() : undefined,
      bonusAmount: wakeupForm.grantBonus ? wakeupForm.bonusAmount : 0,
      turnoverMultiplier: wakeupForm.grantBonus ? wakeupForm.turnoverMultiplier : 0
    })
    ElMessage.success(`已向 ${userIds.length} 位会员发送唤醒任务`)
    wakeupDialogVisible.value = false
    wakeupTableRef.value?.clearSelection()
    selectedWakeupRows.value = []
    await loadWakeupRadar()
  } finally {
    wakeupSubmitting.value = false
  }
}

function handleTabChange(tab: string | number): void {
  if (tab === 'groups') {
    void loadGroups()
  } else if (tab === 'visits') {
    void loadVisits()
  } else if (tab === 'wakeup') {
    void loadWakeupRadar()
  }
}

onMounted(() => {
  void loadGroups()
  void loadVisits()
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab" @tab-change="handleTabChange">
      <el-tab-pane label="会员分组" name="groups">
        <div class="search-bar" style="justify-content: space-between">
          <el-button :icon="Refresh" @click="loadGroups">刷新分组</el-button>
          <el-button
            v-perm="'member:group:save'"
            type="primary"
            :icon="Plus"
            @click="openCreateGroup"
          >
            新增分组
          </el-button>
        </div>

        <el-table v-loading="groupLoading" :data="groupList" border stripe>
          <template #empty>
            <el-empty description="暂无会员分组" />
          </template>
          <el-table-column prop="id" label="ID" width="80" align="center" />
          <el-table-column prop="groupName" label="分组名称" min-width="160" />
          <el-table-column label="分组描述" min-width="220" show-overflow-tooltip>
            <template #default="{ row }">{{ row.remark || '-' }}</template>
          </el-table-column>
          <el-table-column label="排序" width="90" align="center">
            <template #default="{ row }">{{ row.sortOrder ?? 0 }}</template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="row.status === 0 ? 'info' : 'success'" size="small">
                {{ row.status === 0 ? '已停用' : '已启用' }}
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
                v-perm="'member:group:save'"
                type="primary"
                link
                :icon="Edit"
                @click="openEditGroup(row)"
              >
                编辑
              </el-button>
              <el-button
                v-if="row.groupName !== '普通会员' && Number(row.id) !== 1"
                v-perm="'member:group:save'"
                type="danger"
                link
                :icon="Delete"
                @click="handleDeleteGroup(row)"
              >
                删除
              </el-button>
              <span v-else class="text-xs text-slate-400" style="margin-left: 8px">默认分组</span>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="用户回访记录" name="visits">
        <div class="search-bar" style="justify-content: space-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-input
              v-model="visitQuery.username"
              placeholder="会员账号"
              clearable
              style="width: 220px"
              @keyup.enter="handleVisitSearch"
            />
            <el-button type="primary" :icon="Search" @click="handleVisitSearch">查询</el-button>
            <el-button :icon="Refresh" @click="handleVisitReset">重置</el-button>
          </div>
          <el-button
            v-perm="'member:group:save'"
            type="primary"
            :icon="Plus"
            @click="openCreateVisit"
          >
            新增回访
          </el-button>
        </div>

        <el-table v-loading="visitLoading" :data="visitList" border stripe>
          <template #empty>
            <el-empty description="暂无用户回访记录" />
          </template>
          <el-table-column prop="id" label="ID" width="80" align="center" />
          <el-table-column prop="userId" label="会员ID" width="100" align="center" />
          <el-table-column label="会员账号" min-width="140">
            <template #default="{ row }">{{ row.username || row.account || '-' }}</template>
          </el-table-column>
          <el-table-column label="回访结果" min-width="150">
            <template #default="{ row }">
              <el-tag size="small" type="primary">{{ row.visitResult }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="回访备注" min-width="240" show-overflow-tooltip>
            <template #default="{ row }">{{ row.remark || '-' }}</template>
          </el-table-column>
          <el-table-column label="操作人" width="130">
            <template #default="{ row }">
              {{ row.operatorName || row.operator || row.createdBy || '-' }}
            </template>
          </el-table-column>
          <el-table-column label="回访时间" width="175">
            <template #default="{ row }">
              {{ formatDateTime(row.visitTime || row.createTime || row.createdAt) }}
            </template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="visitQuery.page"
            v-model:page-size="visitQuery.size"
            :total="visitTotal"
            :page-sizes="[15, 30, 50, 100]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadVisits"
            @size-change="loadVisits"
          />
        </div>
      </el-tab-pane>

      <el-tab-pane label="流失唤醒雷达" name="wakeup">
        <div class="search-bar" style="justify-content: space-between; flex-wrap: wrap; gap: 10px">
          <div class="search-bar" style="margin-bottom: 0; flex-wrap: wrap; gap: 10px">
            <el-select
              v-model="wakeupQuery.inactiveDays"
              placeholder="未登录天数"
              clearable
              style="width: 150px"
            >
              <el-option
                v-for="item in inactiveDayOptions"
                :key="item.value"
                :label="item.label"
                :value="item.value"
              />
            </el-select>
            <el-checkbox v-model="wakeupQuery.onlyNeverRecharged">
              仅看“注册未首充”
            </el-checkbox>
            <el-input-number
              v-model="wakeupQuery.minHistoryRecharge"
              :min="0"
              :precision="2"
              :controls="false"
              placeholder="历史最低充值门槛"
              style="width: 170px"
            />
            <el-button type="primary" :icon="Search" @click="handleWakeupSearch">筛选</el-button>
            <el-button :icon="Refresh" @click="handleWakeupReset">重置</el-button>
          </div>
          <el-button
            type="warning"
            :icon="Bell"
            :disabled="selectedWakeupRows.length === 0"
            @click="openWakeupDialog()"
          >
            一键批量唤醒（已选 {{ selectedWakeupRows.length }}）
          </el-button>
        </div>

        <el-table
          ref="wakeupTableRef"
          v-loading="wakeupLoading"
          :data="wakeupList"
          border
          stripe
          @selection-change="handleWakeupSelectionChange"
        >
          <template #empty>
            <el-empty description="暂无符合条件的高潜流失会员" />
          </template>
          <el-table-column type="selection" width="55" align="center" />
          <el-table-column label="会员ID" width="100" align="center">
            <template #default="{ row }">{{ resolveWakeupUserId(row) }}</template>
          </el-table-column>
          <el-table-column label="会员账号" min-width="150">
            <template #default="{ row }">
              <el-button type="primary" link @click="openMemberDrawer(row)">
                {{ resolveWakeupAccount(row) }}
              </el-button>
            </template>
          </el-table-column>
          <el-table-column label="最后登录时间" width="175">
            <template #default="{ row }">
              {{ row.lastLoginTime ? formatDateTime(row.lastLoginTime) : '从未登录' }}
            </template>
          </el-table-column>
          <el-table-column label="注册时间" width="175">
            <template #default="{ row }">
              {{ formatDateTime(row.registerTime || row.createTime) }}
            </template>
          </el-table-column>
          <el-table-column label="首充状态" width="110" align="center">
            <template #default="{ row }">
              <el-tag
                v-if="row.neverRecharged || Number(row.historyRecharge ?? row.totalRecharge ?? 0) <= 0"
                type="warning"
                size="small"
              >
                未首充
              </el-tag>
              <el-tag v-else type="success" size="small">已首充</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="历史总充值" width="140" align="right">
            <template #default="{ row }">
              {{ formatAmount(row.historyRecharge ?? row.totalRecharge ?? 0, 2) }}
            </template>
          </el-table-column>
          <el-table-column label="可用余额" width="130" align="right">
            <template #default="{ row }">
              {{ formatAmount(row.balance ?? 0, 2) }}
            </template>
          </el-table-column>
          <el-table-column label="操作" width="110" align="center" fixed="right">
            <template #default="{ row }">
              <el-button type="warning" link :icon="Bell" @click="openWakeupDialog([row])">
                唤醒
              </el-button>
            </template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="wakeupQuery.pageNo"
            v-model:page-size="wakeupQuery.pageSize"
            :total="wakeupTotal"
            :page-sizes="[15, 30, 50, 100]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadWakeupRadar"
            @size-change="loadWakeupRadar"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <!-- 新增/编辑会员分组弹窗 -->
    <el-dialog
      v-model="groupDialogVisible"
      :title="groupIsEdit ? '编辑会员分组' : '新增会员分组'"
      width="480px"
      destroy-on-close
    >
      <el-form ref="groupFormRef" :model="groupForm" :rules="groupRules" label-width="90px">
        <el-form-item label="分组名称" prop="groupName">
          <el-input
            v-model="groupForm.groupName"
            maxlength="50"
            show-word-limit
            placeholder="请输入分组名称，如：高净值VIP"
          />
        </el-form-item>
        <el-form-item label="分组描述">
          <el-input
            v-model="groupForm.remark"
            type="textarea"
            :rows="3"
            maxlength="200"
            show-word-limit
            placeholder="请输入分组说明（选填）"
          />
        </el-form-item>
        <el-form-item label="排序权重">
          <el-input-number v-model="groupForm.sortOrder" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item label="状态">
          <el-radio-group v-model="groupForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="groupDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="groupSubmitting" @click="submitGroup">保存</el-button>
      </template>
    </el-dialog>

    <!-- 新增用户回访弹窗 -->
    <el-dialog v-model="visitDialogVisible" title="新增用户回访" width="480px" destroy-on-close>
      <el-form ref="visitFormRef" :model="visitForm" :rules="visitRules" label-width="90px">
        <el-form-item label="会员 ID" prop="userId">
          <el-input v-model="visitForm.userId" placeholder="请输入目标会员 ID（如 10001）" />
        </el-form-item>
        <el-form-item label="回访结果" prop="visitResult">
          <el-select
            v-model="visitForm.visitResult"
            filterable
            allow-create
            default-first-option
            placeholder="请选择或输入回访结果"
            style="width: 100%"
          >
            <el-option
              v-for="item in visitResultOptions"
              :key="item"
              :label="item"
              :value="item"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="回访备注">
          <el-input
            v-model="visitForm.remark"
            type="textarea"
            :rows="3"
            maxlength="500"
            show-word-limit
            placeholder="请输入回访沟通详情（选填）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="visitDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="visitSubmitting" @click="submitVisit">确认提交</el-button>
      </template>
    </el-dialog>

    <!-- 一键批量唤醒弹窗 -->
    <el-dialog v-model="wakeupDialogVisible" title="一键批量唤醒沉默会员" width="560px" destroy-on-close>
      <el-form ref="wakeupFormRef" :model="wakeupForm" label-width="115px">
        <el-form-item label="目标会员">
          <el-text type="primary">{{ wakeupTargetSummary }}</el-text>
        </el-form-item>

        <el-form-item label="发送站内信">
          <el-switch v-model="wakeupForm.sendSiteMessage" />
        </el-form-item>

        <template v-if="wakeupForm.sendSiteMessage">
          <el-form-item label="话术模板">
            <el-select
              v-model="wakeupForm.templateKey"
              placeholder="选择话术模板快速填充"
              clearable
              style="width: 100%"
              @change="handleTemplateChange"
            >
              <el-option
                v-for="tpl in messageTemplates"
                :key="tpl.key"
                :label="tpl.label"
                :value="tpl.key"
              />
            </el-select>
          </el-form-item>
          <el-form-item label="站内信标题" required>
            <el-input
              v-model="wakeupForm.messageTitle"
              maxlength="80"
              show-word-limit
              placeholder="请输入站内信标题"
            />
          </el-form-item>
          <el-form-item label="站内信内容" required>
            <el-input
              v-model="wakeupForm.messageContent"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              placeholder="请输入站内信正文话术"
            />
          </el-form-item>
        </template>

        <el-divider />

        <el-form-item label="发放唤醒彩金">
          <el-switch v-model="wakeupForm.grantBonus" />
        </el-form-item>

        <template v-if="wakeupForm.grantBonus">
          <el-form-item label="彩金金额" required>
            <el-input-number
              v-model="wakeupForm.bonusAmount"
              :min="0.01"
              :precision="2"
              :step="5"
              style="width: 200px"
            />
          </el-form-item>
          <el-form-item label="打码倍数" required>
            <el-input-number
              v-model="wakeupForm.turnoverMultiplier"
              :min="0"
              :precision="2"
              :step="1"
              style="width: 200px"
            />
            <el-text type="info" size="small" style="margin-left: 10px">
              0 倍表示无需额外打码
            </el-text>
          </el-form-item>
        </template>
      </el-form>
      <template #footer>
        <el-button @click="wakeupDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="wakeupSubmitting" @click="submitWakeup">
          确认执行唤醒
        </el-button>
      </template>
    </el-dialog>

    <MemberQuickDrawer
      v-model="memberDrawerVisible"
      :user-id="drawerUserId"
      :account="drawerAccount"
    />
  </div>
</template>
