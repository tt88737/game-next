<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Delete, Edit, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import {
  createMemberVisit,
  deleteMemberGroup,
  fetchMemberGroups,
  fetchMemberVisits,
  saveMemberGroup
} from '@/api/member'
import type { MemberGroupRecord, MemberVisitRecord, PageResult } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const activeTab = ref<'groups' | 'visits'>('groups')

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

function handleTabChange(tab: string | number): void {
  if (tab === 'groups') {
    void loadGroups()
  } else if (tab === 'visits') {
    void loadVisits()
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
                v-perm="'member:group:save'"
                type="danger"
                link
                :icon="Delete"
                @click="handleDeleteGroup(row)"
              >
                删除
              </el-button>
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
  </div>
</template>
