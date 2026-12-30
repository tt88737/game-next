<script setup lang="ts">
import { nextTick, onMounted, reactive, ref } from 'vue'
import { CopyDocument, Edit, Key, Lock, Plus, Refresh, Search } from '@element-plus/icons-vue'
import {
  ElMessage,
  ElMessageBox,
  type FormInstance,
  type FormRules,
  type InputInstance
} from 'element-plus'
import {
  createSystemUser,
  enableAdminUserTotp,
  fetchAdminGoogleAuthSwitch,
  fetchSystemRoles,
  fetchSystemUsers,
  resetAdminUserTotp,
  resetSystemUserPassword,
  setupAdminUserTotp,
  updateAdminGoogleAuthSwitch,
  updateAdminUserTotpStatus,
  updateSystemUser,
  updateSystemUserStatus
} from '@/api/system'
import QrCodeSvg from '@/components/QrCodeSvg.vue'
import { useAuthStore } from '@/stores/auth'
import type { SysRole, SysUser } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const authStore = useAuthStore()
const loading = ref(false)
const tableData = ref<SysUser[]>([])
const total = ref(0)
const roles = ref<SysRole[]>([])

// 谷歌二步登录全局开关
const googleAuthSwitch = ref(false)
const googleAuthSwitchLoading = ref(false)
const totpStatusLoadingId = ref<string | number | null>(null)

// 绑定谷歌二步验证弹窗
const totpDialogVisible = ref(false)
const totpSetupLoading = ref(false)
const totpEnableSubmitting = ref(false)
const totpCodeInputRef = ref<InputInstance>()
const totpBindState = reactive({
  userId: '' as string | number,
  username: '',
  secret: '',
  otpauthUrl: '',
  code: ''
})

const query = reactive({
  pageNo: 1,
  pageSize: 10,
  username: '',
  status: '' as number | ''
})

// 新增管理员弹窗
const createDialogVisible = ref(false)
const createSubmitting = ref(false)
const createFormRef = ref<FormInstance>()

const createForm = reactive({
  username: '',
  password: '',
  nickname: '',
  status: 1,
  roleIds: [] as Array<string | number>
})

const createRules: FormRules = {
  username: [{ required: true, message: '请输入登录账号', trigger: 'blur' }],
  password: [
    { required: true, message: '请输入初始密码', trigger: 'blur' },
    { min: 6, message: '密码长度不能少于 6 位', trigger: 'blur' }
  ],
  nickname: [{ required: true, message: '请输入用户昵称', trigger: 'blur' }],
  roleIds: [{ required: true, message: '请至少选择一个角色', trigger: 'change' }]
}

// 编辑管理员弹窗
const editDialogVisible = ref(false)
const editSubmitting = ref(false)
const editFormRef = ref<FormInstance>()
const currentEditUser = ref<SysUser | null>(null)

const editForm = reactive({
  id: '' as string | number,
  username: '',
  nickname: '',
  roleIds: [] as Array<string | number>
})

const editRules: FormRules = {
  nickname: [{ required: true, message: '请输入用户昵称', trigger: 'blur' }],
  roleIds: [{ required: true, message: '请至少选择一个角色', trigger: 'change' }]
}

// 重置密码弹窗
const pwdDialogVisible = ref(false)
const pwdSubmitting = ref(false)
const pwdFormRef = ref<FormInstance>()

const pwdForm = reactive({
  id: '' as string | number,
  username: '',
  newPassword: '',
  confirmPassword: ''
})

const pwdRules: FormRules = {
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, message: '新密码长度不能少于 6 位', trigger: 'blur' }
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_rule, value: string, callback) => {
        if (value !== pwdForm.newPassword) {
          callback(new Error('两次输入的密码不一致'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

function isProtectedUser(row: SysUser): boolean {
  if (row.username === 'admin' || Number(row.id) === 1) {
    return true
  }
  const currentId = authStore.userInfo?.id
  if (currentId !== undefined && currentId !== null && String(currentId) === String(row.id)) {
    return true
  }
  return false
}

function getProtectedReason(row: SysUser): string {
  if (row.username === 'admin' || Number(row.id) === 1) {
    return '超级管理员账号受保护，不允许禁用'
  }
  return '不允许禁用当前登录账号'
}

function resolveUserRoleIds(row: SysUser): Array<string | number> {
  if (Array.isArray(row.roleIds) && row.roleIds.length > 0) {
    return [...row.roleIds]
  }
  if (Array.isArray(row.roleNames) && row.roleNames.length > 0) {
    return roles.value
      .filter((r) => row.roleNames?.includes(r.roleName))
      .map((r) => r.id)
  }
  return []
}

async function loadUsers(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchSystemUsers({
      pageNo: query.pageNo,
      pageSize: query.pageSize,
      username: query.username.trim() || undefined,
      status: query.status === '' ? undefined : query.status
    })
    tableData.value = extractPageList(res)
    total.value = res.total ?? 0
  } finally {
    loading.value = false
  }
}

async function loadRoles(): Promise<void> {
  try {
    const res = await fetchSystemRoles()
    roles.value = Array.isArray(res) ? res : extractPageList(res)
  } catch {
    roles.value = []
  }
}

function handleSearch(): void {
  query.pageNo = 1
  void loadUsers()
}

function handleReset(): void {
  query.username = ''
  query.status = ''
  query.pageNo = 1
  void loadUsers()
}

function openCreateDialog(): void {
  createForm.username = ''
  createForm.password = ''
  createForm.nickname = ''
  createForm.status = 1
  createForm.roleIds = []
  createDialogVisible.value = true
  createFormRef.value?.clearValidate()
}

async function handleCreate(): Promise<void> {
  if (!createFormRef.value) return
  const valid = await createFormRef.value.validate().catch(() => false)
  if (!valid) return

  createSubmitting.value = true
  try {
    await createSystemUser({
      username: createForm.username.trim(),
      password: createForm.password,
      nickname: createForm.nickname.trim(),
      status: createForm.status,
      roleIds: createForm.roleIds
    })
    ElMessage.success('新增系统用户成功')
    createDialogVisible.value = false
    await loadUsers()
  } finally {
    createSubmitting.value = false
  }
}

function openEditDialog(row: SysUser): void {
  currentEditUser.value = row
  editForm.id = row.id
  editForm.username = row.username
  editForm.nickname = row.nickname
  editForm.roleIds = resolveUserRoleIds(row)
  editDialogVisible.value = true
  editFormRef.value?.clearValidate()
}

async function handleEdit(): Promise<void> {
  if (!editFormRef.value) return
  const valid = await editFormRef.value.validate().catch(() => false)
  if (!valid) return

  editSubmitting.value = true
  try {
    await updateSystemUser(editForm.id, {
      nickname: editForm.nickname.trim(),
      roleIds: editForm.roleIds
    })
    ElMessage.success('管理员信息更新成功')
    editDialogVisible.value = false
    await loadUsers()
  } finally {
    editSubmitting.value = false
  }
}

async function handleToggleStatus(row: SysUser): Promise<void> {
  if (isProtectedUser(row) && row.status === 1) {
    ElMessage.warning(getProtectedReason(row))
    return
  }
  const nextStatus = row.status === 1 ? 0 : 1
  const actionLabel = nextStatus === 1 ? '启用' : '禁用'
  try {
    await ElMessageBox.confirm(
      `确认要${actionLabel}管理员「${row.username}」吗？`,
      '状态切换确认',
      {
        confirmButtonText: `确认${actionLabel}`,
        cancelButtonText: '取消',
        type: nextStatus === 1 ? 'success' : 'warning'
      }
    )
    await updateSystemUserStatus(row.id, nextStatus)
    ElMessage.success(`管理员已${actionLabel}`)
    await loadUsers()
  } catch {
    // 取消或请求异常
  }
}

function openResetPwdDialog(row: SysUser): void {
  pwdForm.id = row.id
  pwdForm.username = row.username
  pwdForm.newPassword = ''
  pwdForm.confirmPassword = ''
  pwdDialogVisible.value = true
  pwdFormRef.value?.clearValidate()
}

async function handleResetPwd(): Promise<void> {
  if (!pwdFormRef.value) return
  const valid = await pwdFormRef.value.validate().catch(() => false)
  if (!valid) return

  pwdSubmitting.value = true
  try {
    await resetSystemUserPassword(pwdForm.id, pwdForm.newPassword)
    ElMessage.success(`管理员「${pwdForm.username}」密码重置成功`)
    pwdDialogVisible.value = false
  } finally {
    pwdSubmitting.value = false
  }
}

async function loadGoogleAuthSwitch(): Promise<void> {
  if (!authStore.hasPermission('system:user:totp')) return
  try {
    googleAuthSwitch.value = await fetchAdminGoogleAuthSwitch()
  } catch {
    // 忽略初始化失败，避免阻断用户列表展示
  }
}

async function handleToggleGoogleAuthSwitch(): Promise<boolean> {
  const nextVal = !googleAuthSwitch.value
  const actionLabel = nextVal ? '开启' : '关闭'
  const confirmTip = nextVal
    ? '开启后后台登录强制校验 Google 2FA，未绑定用户将引导强制绑定。确认开启吗？'
    : '关闭后后台登录将不再强制校验 Google 2FA。确认关闭吗？'
  try {
    await ElMessageBox.confirm(confirmTip, `确认${actionLabel}谷歌二步登录`, {
      confirmButtonText: `确认${actionLabel}`,
      cancelButtonText: '取消',
      type: nextVal ? 'warning' : 'info'
    })
  } catch {
    return false
  }

  googleAuthSwitchLoading.value = true
  try {
    await updateAdminGoogleAuthSwitch(nextVal)
    ElMessage.success(`已${actionLabel}管理员谷歌二步登录全局开关`)
    return true
  } catch {
    return false
  } finally {
    googleAuthSwitchLoading.value = false
  }
}

function isUserTotpBound(row: SysUser): boolean {
  return Boolean(row.totpBound ?? row.hasTotpSecret)
}

function isUserTotpEnabled(row: SysUser): boolean {
  return Boolean(row.totpEnabled)
}

async function handleToggleUserTotpStatus(row: SysUser, nextEnabled: boolean): Promise<void> {
  totpStatusLoadingId.value = row.id
  try {
    await updateAdminUserTotpStatus(row.id, nextEnabled)
    row.totpEnabled = nextEnabled
    ElMessage.success(`已${nextEnabled ? '启用' : '停用'}管理员「${row.username}」的谷歌 2FA`)
  } finally {
    totpStatusLoadingId.value = null
  }
}

async function openBindTotpDialog(row: SysUser): Promise<void> {
  totpBindState.userId = row.id
  totpBindState.username = row.username
  totpBindState.secret = ''
  totpBindState.otpauthUrl = ''
  totpBindState.code = ''
  totpDialogVisible.value = true
  totpSetupLoading.value = true
  try {
    const res = await setupAdminUserTotp(row.id)
    totpBindState.secret = res.secret || res.totpSecret || ''
    totpBindState.otpauthUrl = res.otpauthUrl || ''
    await nextTick()
    totpCodeInputRef.value?.focus()
  } catch {
    totpDialogVisible.value = false
  } finally {
    totpSetupLoading.value = false
  }
}

async function copyTotpSecret(): Promise<void> {
  const secret = totpBindState.secret.trim()
  if (!secret) return
  try {
    await navigator.clipboard.writeText(secret)
    ElMessage.success('Base32 密钥已复制到剪贴板')
  } catch {
    ElMessage.info(`请手动复制密钥：${secret}`)
  }
}

async function handleEnableUserTotp(): Promise<void> {
  const code = totpBindState.code.trim()
  if (!/^\d{6}$/.test(code)) {
    ElMessage.warning('请输入 6 位数字动态验证码')
    return
  }
  totpEnableSubmitting.value = true
  try {
    await enableAdminUserTotp(totpBindState.userId, code)
    ElMessage.success(`管理员「${totpBindState.username}」谷歌 2FA 已绑定并启用`)
    totpDialogVisible.value = false
    await loadUsers()
  } finally {
    totpEnableSubmitting.value = false
  }
}

async function handleResetUserTotp(row: SysUser): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认重置管理员「${row.username}」的谷歌 2FA 绑定吗？重置后需重新扫码绑定。`,
      '重置 2FA 确认',
      {
        confirmButtonText: '确认重置',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
    await resetAdminUserTotp(row.id)
    ElMessage.success(`已重置管理员「${row.username}」的谷歌 2FA`)
    await loadUsers()
  } catch {
    // 取消或请求失败
  }
}

onMounted(() => {
  void loadUsers()
  void loadRoles()
  void loadGoogleAuthSwitch()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar" style="justify-content: space-between; flex-wrap: wrap; gap: 12px">
      <div style="display: flex; align-items: center; gap: 10px; flex-wrap: wrap">
        <el-input
          v-model="query.username"
          placeholder="按账号关键词搜索"
          clearable
          style="width: 220px"
          @keyup.enter="handleSearch"
        />
        <el-select v-model="query.status" placeholder="全部状态" clearable style="width: 140px">
          <el-option label="启用" :value="1" />
          <el-option label="禁用" :value="0" />
        </el-select>
        <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
        <el-button :icon="Refresh" @click="handleReset">重置</el-button>
        <el-button v-perm="'system:user:create'" type="success" :icon="Plus" @click="openCreateDialog">
          新增管理员
        </el-button>
      </div>

      <div v-perm="'system:user:totp'" class="totp-global-switch">
        <span class="totp-global-label">谷歌二步登录全局开关</span>
        <el-switch
          v-model="googleAuthSwitch"
          :loading="googleAuthSwitchLoading"
          :before-change="handleToggleGoogleAuthSwitch"
        />
        <span class="totp-global-hint">
          开启后后台登录强制校验 Google 2FA，未绑定用户将引导强制绑定
        </span>
      </div>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="username" label="登录账号" min-width="140" />
      <el-table-column prop="nickname" label="昵称" min-width="140" />
      <el-table-column label="所属角色" min-width="200">
        <template #default="{ row }">
          <el-tag
            v-for="name in row.roleNames || []"
            :key="name"
            size="small"
            style="margin-right: 6px; margin-bottom: 2px"
          >
            {{ name }}
          </el-tag>
          <span v-if="!row.roleNames || row.roleNames.length === 0">-</span>
        </template>
      </el-table-column>
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 1 ? 'success' : 'danger'">
            {{ row.status === 1 ? '启用' : '禁用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="谷歌 2FA" width="180">
        <template #default="{ row }">
          <div style="display: flex; align-items: center; gap: 8px">
            <el-tag :type="isUserTotpBound(row) ? 'success' : 'info'" size="small">
              {{ isUserTotpBound(row) ? '已绑定' : '未绑定' }}
            </el-tag>
            <el-switch
              v-if="isUserTotpBound(row)"
              :model-value="isUserTotpEnabled(row)"
              size="small"
              :loading="totpStatusLoadingId === row.id"
              :disabled="!authStore.hasPermission('system:user:totp')"
              @change="(val: string | number | boolean) => handleToggleUserTotpStatus(row, Boolean(val))"
            />
            <span v-else style="font-size: 12px; color: #94a3b8">点击绑定</span>
          </div>
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="180">
        <template #default="{ row }">
          {{ formatDateTime(row.createTime) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="340" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'system:user:edit'" type="primary" link :icon="Edit" @click="openEditDialog(row)">
            编辑
          </el-button>
          <el-tooltip
            v-if="authStore.hasPermission('system:user:status') && isProtectedUser(row) && row.status === 1"
            :content="getProtectedReason(row)"
            placement="top"
          >
            <span>
              <el-button type="warning" link disabled>禁用</el-button>
            </span>
          </el-tooltip>
          <el-button
            v-else
            v-perm="'system:user:status'"
            :type="row.status === 1 ? 'warning' : 'success'"
            link
            @click="handleToggleStatus(row)"
          >
            {{ row.status === 1 ? '禁用' : '启用' }}
          </el-button>
          <el-button v-perm="'system:user:resetPwd'" type="info" link :icon="Key" @click="openResetPwdDialog(row)">
            重置密码
          </el-button>
          <el-button
            v-if="!isUserTotpBound(row)"
            v-perm="'system:user:totp'"
            type="primary"
            link
            :icon="Lock"
            style="white-space: nowrap"
            @click="openBindTotpDialog(row)"
          >
            绑定 2FA
          </el-button>
          <el-button
            v-else
            v-perm="'system:user:totp'"
            type="danger"
            link
            style="white-space: nowrap"
            @click="handleResetUserTotp(row)"
          >
            重置 2FA
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <div class="pagination-bar">
      <el-pagination
        v-model:current-page="query.pageNo"
        v-model:page-size="query.pageSize"
        :total="total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="loadUsers"
        @size-change="loadUsers"
      />
    </div>

    <!-- 新增管理员弹窗 -->
    <el-dialog v-model="createDialogVisible" title="新增管理员" width="480px" destroy-on-close>
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-width="90px">
        <el-form-item label="登录账号" prop="username">
          <el-input v-model="createForm.username" placeholder="请输入登录账号" />
        </el-form-item>
        <el-form-item label="初始密码" prop="password">
          <el-input
            v-model="createForm.password"
            type="password"
            show-password
            placeholder="请输入至少 6 位初始密码"
          />
        </el-form-item>
        <el-form-item label="用户昵称" prop="nickname">
          <el-input v-model="createForm.nickname" placeholder="请输入用户昵称" />
        </el-form-item>
        <el-form-item label="分配角色" prop="roleIds">
          <el-select
            v-model="createForm.roleIds"
            multiple
            placeholder="请选择角色"
            style="width: 100%"
          >
            <el-option
              v-for="role in roles"
              :key="role.id"
              :label="role.roleName"
              :value="role.id"
            />
          </el-select>
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group v-model="createForm.status">
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">禁用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="createSubmitting" @click="handleCreate">
          确认创建
        </el-button>
      </template>
    </el-dialog>

    <!-- 编辑管理员弹窗 -->
    <el-dialog v-model="editDialogVisible" title="编辑管理员" width="480px" destroy-on-close>
      <el-form ref="editFormRef" :model="editForm" :rules="editRules" label-width="90px">
        <el-form-item label="登录账号">
          <el-input v-model="editForm.username" disabled />
        </el-form-item>
        <el-form-item label="当前角色">
          <template v-if="currentEditUser?.roleNames && currentEditUser.roleNames.length > 0">
            <el-tag
              v-for="name in currentEditUser.roleNames"
              :key="name"
              size="small"
              style="margin-right: 6px"
            >
              {{ name }}
            </el-tag>
          </template>
          <span v-else style="color: #94a3b8">暂未分配角色</span>
        </el-form-item>
        <el-form-item label="用户昵称" prop="nickname">
          <el-input v-model="editForm.nickname" placeholder="请输入用户昵称" />
        </el-form-item>
        <el-form-item label="分配角色" prop="roleIds">
          <el-select
            v-model="editForm.roleIds"
            multiple
            placeholder="请选择角色"
            style="width: 100%"
          >
            <el-option
              v-for="role in roles"
              :key="role.id"
              :label="role.roleName"
              :value="role.id"
            />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="editSubmitting" @click="handleEdit">保存修改</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码弹窗 -->
    <el-dialog v-model="pwdDialogVisible" title="重置管理员密码" width="440px" destroy-on-close>
      <el-form ref="pwdFormRef" :model="pwdForm" :rules="pwdRules" label-width="90px">
        <el-form-item label="登录账号">
          <el-input v-model="pwdForm.username" disabled />
        </el-form-item>
        <el-form-item label="新密码" prop="newPassword">
          <el-input
            v-model="pwdForm.newPassword"
            type="password"
            show-password
            placeholder="请输入至少 6 位新密码"
          />
        </el-form-item>
        <el-form-item label="确认密码" prop="confirmPassword">
          <el-input
            v-model="pwdForm.confirmPassword"
            type="password"
            show-password
            placeholder="请再次输入新密码"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="pwdDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="pwdSubmitting" @click="handleResetPwd">
          确认重置
        </el-button>
      </template>
    </el-dialog>

    <!-- 绑定谷歌二步验证弹窗 -->
    <el-dialog
      v-model="totpDialogVisible"
      :title="`绑定谷歌二步验证 - ${totpBindState.username}`"
      width="440px"
      destroy-on-close
    >
      <div v-loading="totpSetupLoading" class="totp-bind-body">
        <el-alert
          type="info"
          :closable="false"
          show-icon
          title="请使用 Google Authenticator 扫描下方二维码，或手动输入 Base32 密钥，然后填写 6 位动态验证码完成绑定。"
          style="margin-bottom: 16px"
        />
        <div class="totp-qr-box">
          <QrCodeSvg :value="totpBindState.otpauthUrl" :size="180" />
        </div>
        <div class="totp-secret-row">
          <span class="totp-secret-label">Base32 密钥：</span>
          <el-tag type="warning" effect="plain" class="totp-secret-code">
            {{ totpBindState.secret || '-' }}
          </el-tag>
          <el-button
            type="primary"
            link
            :icon="CopyDocument"
            :disabled="!totpBindState.secret"
            @click="copyTotpSecret"
          >
            一键复制
          </el-button>
        </div>
        <el-form label-width="100px" style="margin-top: 16px" @submit.prevent="handleEnableUserTotp">
          <el-form-item label="6 位动态码" required>
            <el-input
              ref="totpCodeInputRef"
              v-model="totpBindState.code"
              maxlength="6"
              placeholder="请输入 6 位数字验证码"
              clearable
              @input="totpBindState.code = totpBindState.code.replace(/\D/g, '')"
              @keyup.enter="handleEnableUserTotp"
            />
          </el-form-item>
        </el-form>
      </div>
      <template #footer>
        <el-button @click="totpDialogVisible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="totpEnableSubmitting"
          :disabled="totpSetupLoading || !totpBindState.secret"
          @click="handleEnableUserTotp"
        >
          验证并启用
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.totp-global-switch {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 6px 12px;
  border-radius: 6px;
  background-color: #f8fafc;
  border: 1px solid #e2e8f0;
}

.totp-global-label {
  font-size: 13px;
  font-weight: 600;
  color: #1e293b;
}

.totp-global-hint {
  font-size: 12px;
  color: #64748b;
}

.totp-bind-body {
  min-height: 220px;
}

.totp-qr-box {
  display: flex;
  justify-content: center;
  margin-bottom: 14px;
}

.totp-secret-row {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: 8px;
  flex-wrap: wrap;
}

.totp-secret-label {
  font-size: 13px;
  color: #475569;
}

.totp-secret-code {
  font-family: ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace;
  letter-spacing: 0.5px;
}
</style>
