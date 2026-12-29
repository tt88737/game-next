<script setup lang="ts">
import { nextTick, onMounted, reactive, ref } from 'vue'
import { Delete, Edit, Plus, Refresh, Setting } from '@element-plus/icons-vue'
import {
  ElMessage,
  ElMessageBox,
  type ElTree,
  type FormInstance,
  type FormRules
} from 'element-plus'
import {
  createSystemRole,
  deleteSystemRole,
  fetchRoleMenuIds,
  fetchSystemMenuTree,
  fetchSystemRoles,
  updateRoleMenus,
  updateSystemRole
} from '@/api/system'
import { useAuthStore } from '@/stores/auth'
import type { SysMenuNode, SysRole } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const authStore = useAuthStore()

const loading = ref(false)
const tableData = ref<SysRole[]>([])

// 新增/编辑角色弹窗
const roleDialogVisible = ref(false)
const roleDialogMode = ref<'create' | 'edit'>('create')
const roleSubmitting = ref(false)
const roleFormRef = ref<FormInstance>()

const roleForm = reactive({
  id: '' as string | number,
  roleCode: '',
  roleName: '',
  status: 1,
  remark: ''
})

const roleRules: FormRules = {
  roleCode: [{ required: true, message: '请输入角色编码（如 OPERATOR）', trigger: 'blur' }],
  roleName: [{ required: true, message: '请输入角色名称', trigger: 'blur' }]
}

// 分配权限弹窗
const permDialogVisible = ref(false)
const permLoading = ref(false)
const permSubmitting = ref(false)
const permRole = ref<SysRole | null>(null)
const menuTree = ref<SysMenuNode[]>([])
const checkStrictly = ref(false)
const treeRef = ref<InstanceType<typeof ElTree>>()

function isBuiltInRole(role: SysRole): boolean {
  return role.roleCode === 'SUPER_ADMIN' || Number(role.id) === 1
}

function collectLeafIds(nodes: SysMenuNode[], selectedSet: Set<string>): Array<string | number> {
  const leafIds: Array<string | number> = []
  for (const node of nodes) {
    if (node.children && node.children.length > 0) {
      leafIds.push(...collectLeafIds(node.children, selectedSet))
    } else if (selectedSet.has(String(node.id))) {
      leafIds.push(node.id)
    }
  }
  return leafIds
}

function collectAllIds(nodes: SysMenuNode[]): Array<string | number> {
  const ids: Array<string | number> = []
  for (const node of nodes) {
    ids.push(node.id)
    if (node.children && node.children.length > 0) {
      ids.push(...collectAllIds(node.children))
    }
  }
  return ids
}

async function loadRoles(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchSystemRoles({ pageNo: 1, pageSize: 100 })
    tableData.value = Array.isArray(res) ? res : extractPageList(res)
  } finally {
    loading.value = false
  }
}

function openCreateDialog(): void {
  roleDialogMode.value = 'create'
  roleForm.id = ''
  roleForm.roleCode = ''
  roleForm.roleName = ''
  roleForm.status = 1
  roleForm.remark = ''
  roleDialogVisible.value = true
  roleFormRef.value?.clearValidate()
}

function openEditDialog(row: SysRole): void {
  roleDialogMode.value = 'edit'
  roleForm.id = row.id
  roleForm.roleCode = row.roleCode
  roleForm.roleName = row.roleName
  roleForm.status = row.status ?? 1
  roleForm.remark = row.remark ?? ''
  roleDialogVisible.value = true
  roleFormRef.value?.clearValidate()
}

async function handleRoleSubmit(): Promise<void> {
  if (!roleFormRef.value) return
  const valid = await roleFormRef.value.validate().catch(() => false)
  if (!valid) return

  roleSubmitting.value = true
  try {
    if (roleDialogMode.value === 'create') {
      await createSystemRole({
        roleCode: roleForm.roleCode.trim(),
        roleName: roleForm.roleName.trim(),
        status: roleForm.status,
        remark: roleForm.remark.trim() || undefined
      })
      ElMessage.success('新增角色成功')
    } else {
      await updateSystemRole(roleForm.id, {
        roleCode: roleForm.roleCode.trim(),
        roleName: roleForm.roleName.trim(),
        status: roleForm.status,
        remark: roleForm.remark.trim() || undefined
      })
      ElMessage.success('编辑角色成功')
    }
    roleDialogVisible.value = false
    await loadRoles()
  } finally {
    roleSubmitting.value = false
  }
}

async function handleDeleteRole(row: SysRole): Promise<void> {
  if (isBuiltInRole(row)) {
    ElMessage.warning('内置超级管理员角色不可删除')
    return
  }
  try {
    await ElMessageBox.confirm(
      `确认删除角色「${row.roleName} (${row.roleCode})」吗？删除后不可恢复。`,
      '删除角色确认',
      {
        confirmButtonText: '确认删除',
        cancelButtonText: '取消',
        type: 'warning'
      }
    )
    await deleteSystemRole(row.id)
    ElMessage.success('角色已删除')
    await loadRoles()
  } catch {
    // 取消或请求失败
  }
}

async function openPermDialog(row: SysRole): Promise<void> {
  permRole.value = row
  permDialogVisible.value = true
  permLoading.value = true
  checkStrictly.value = false

  try {
    const [tree, checkedIds] = await Promise.all([
      fetchSystemMenuTree(),
      fetchRoleMenuIds(row.id)
    ])
    menuTree.value = Array.isArray(tree) ? tree : []

    await nextTick()
    if (treeRef.value) {
      const selectedSet = new Set(checkedIds.map((id) => String(id)))
      const leafIds = collectLeafIds(menuTree.value, selectedSet)
      treeRef.value.setCheckedKeys(leafIds, false)
    }
  } finally {
    permLoading.value = false
  }
}

function handleSelectAll(checked: boolean): void {
  if (!treeRef.value) return
  if (checked) {
    treeRef.value.setCheckedKeys(collectAllIds(menuTree.value), false)
  } else {
    treeRef.value.setCheckedKeys([], false)
  }
}

async function handleSavePerms(): Promise<void> {
  if (!permRole.value || !treeRef.value) return

  const checkedKeys = treeRef.value.getCheckedKeys(false) as Array<string | number>
  const halfCheckedKeys = checkStrictly.value
    ? []
    : (treeRef.value.getHalfCheckedKeys() as Array<string | number>)
  const finalIds = Array.from(new Set([...checkedKeys, ...halfCheckedKeys]))

  permSubmitting.value = true
  try {
    await updateRoleMenus(permRole.value.id, finalIds)
    ElMessage.success(`角色「${permRole.value.roleName}」权限分配已保存`)
    permDialogVisible.value = false
  } finally {
    permSubmitting.value = false
  }
}

onMounted(() => {
  void loadRoles()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-button :icon="Refresh" @click="loadRoles">刷新列表</el-button>
      <el-button v-perm="'system:role:create'" type="success" :icon="Plus" @click="openCreateDialog">
        新增角色
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="id" label="ID" width="80" />
      <el-table-column prop="roleCode" label="角色编码" min-width="150" />
      <el-table-column prop="roleName" label="角色名称" min-width="150" />
      <el-table-column label="状态" width="90">
        <template #default="{ row }">
          <el-tag :type="row.status === 0 ? 'danger' : 'success'">
            {{ row.status === 0 ? '停用' : '启用' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="remark" label="备注说明" min-width="200">
        <template #default="{ row }">
          {{ row.remark || '-' }}
        </template>
      </el-table-column>
      <el-table-column label="创建时间" width="180">
        <template #default="{ row }">
          {{ formatDateTime(row.createTime) }}
        </template>
      </el-table-column>
      <el-table-column label="操作" width="240" fixed="right">
        <template #default="{ row }">
          <el-button v-perm="'system:role:assign'" type="primary" link :icon="Setting" @click="openPermDialog(row)">
            分配权限
          </el-button>
          <el-button v-perm="'system:role:edit'" type="primary" link :icon="Edit" @click="openEditDialog(row)">
            编辑
          </el-button>
          <el-tooltip
            v-if="authStore.hasPermission('system:role:delete') && isBuiltInRole(row)"
            content="内置超级管理员角色不可删除"
            placement="top"
          >
            <span>
              <el-button type="danger" link :icon="Delete" disabled>删除</el-button>
            </span>
          </el-tooltip>
          <el-button
            v-else
            v-perm="'system:role:delete'"
            type="danger"
            link
            :icon="Delete"
            @click="handleDeleteRole(row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 新增/编辑角色弹窗 -->
    <el-dialog
      v-model="roleDialogVisible"
      :title="roleDialogMode === 'create' ? '新增角色' : '编辑角色'"
      width="460px"
      destroy-on-close
    >
      <el-form ref="roleFormRef" :model="roleForm" :rules="roleRules" label-width="90px">
        <el-form-item label="角色编码" prop="roleCode">
          <el-input
            v-model="roleForm.roleCode"
            :disabled="roleDialogMode === 'edit'"
            placeholder="请输入角色编码，如 OPERATOR"
          />
        </el-form-item>
        <el-form-item label="角色名称" prop="roleName">
          <el-input v-model="roleForm.roleName" placeholder="请输入角色名称" />
        </el-form-item>
        <el-form-item label="状态" prop="status">
          <el-radio-group
            v-model="roleForm.status"
            :disabled="roleDialogMode === 'edit' && roleForm.roleCode === 'SUPER_ADMIN'"
          >
            <el-radio :value="1">启用</el-radio>
            <el-radio :value="0">停用</el-radio>
          </el-radio-group>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="roleDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="roleSubmitting" @click="handleRoleSubmit">
          {{ roleDialogMode === 'create' ? '确认创建' : '保存修改' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 分配菜单权限弹窗 -->
    <el-dialog
      v-model="permDialogVisible"
      :title="`分配权限 - ${permRole?.roleName || ''}`"
      width="520px"
      destroy-on-close
    >
      <div class="perm-toolbar">
        <div class="perm-actions">
          <el-button size="small" @click="handleSelectAll(true)">全选</el-button>
          <el-button size="small" @click="handleSelectAll(false)">清空</el-button>
        </div>
        <el-checkbox v-model="checkStrictly">父子独立勾选（取消联动）</el-checkbox>
      </div>

      <div v-loading="permLoading" class="perm-tree-box">
        <el-tree
          ref="treeRef"
          :data="menuTree"
          node-key="id"
          show-checkbox
          default-expand-all
          :check-strictly="checkStrictly"
          :props="{ label: 'menuName', children: 'children' }"
          empty-text="暂无菜单数据"
        />
      </div>

      <template #footer>
        <el-button @click="permDialogVisible = false">取消</el-button>
        <el-button
          type="primary"
          :loading="permSubmitting"
          :disabled="permLoading"
          @click="handleSavePerms"
        >
          保存权限
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.perm-toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  padding-bottom: 10px;
  border-bottom: 1px solid #e2e8f0;
}

.perm-actions {
  display: flex;
  gap: 8px;
}

.perm-tree-box {
  max-height: 400px;
  overflow-y: auto;
  border: 1px solid #e2e8f0;
  border-radius: 6px;
  padding: 10px;
}
</style>
