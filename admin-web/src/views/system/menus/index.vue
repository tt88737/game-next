<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { Delete, Edit, Plus, Refresh, Sort } from '@element-plus/icons-vue'
import {
  ElMessage,
  ElMessageBox,
  type ElTable,
  type FormInstance,
  type FormRules
} from 'element-plus'
import {
  createSystemMenu,
  deleteSystemMenu,
  fetchSystemMenuTree,
  updateSystemMenu
} from '@/api/system'
import type { SysMenuNode } from '@/types/api'

const loading = ref(false)
const tableData = ref<SysMenuNode[]>([])
const isExpanded = ref(true)
const tableRef = ref<InstanceType<typeof ElTable>>()

const dialogVisible = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const submitting = ref(false)
const formRef = ref<FormInstance>()

const form = reactive({
  id: '' as string | number,
  parentId: 0 as string | number,
  menuType: 1,
  menuName: '',
  path: '',
  component: '',
  icon: '',
  permission: '',
  sortOrder: 0,
  visible: 1
})

const rules: FormRules = {
  menuName: [{ required: true, message: '请输入菜单名称', trigger: 'blur' }],
  menuType: [{ required: true, message: '请选择菜单类型', trigger: 'change' }]
}

interface TreeSelectOption {
  id: string | number
  menuName: string
  disabled?: boolean
  children?: TreeSelectOption[]
}

function collectDescendantIds(node: SysMenuNode, set: Set<string>): void {
  set.add(String(node.id))
  if (node.children) {
    for (const child of node.children) {
      collectDescendantIds(child, set)
    }
  }
}

function findMenuNodeById(nodes: SysMenuNode[], targetId: string | number): SysMenuNode | null {
  for (const node of nodes) {
    if (String(node.id) === String(targetId)) return node
    if (node.children) {
      const found = findMenuNodeById(node.children, targetId)
      if (found) return found
    }
  }
  return null
}

function buildParentOptions(nodes: SysMenuNode[], disabledSet: Set<string>): TreeSelectOption[] {
  return nodes
    .filter((n) => n.menuType !== 3)
    .map((n) => ({
      id: n.id,
      menuName: n.menuName,
      disabled: disabledSet.has(String(n.id)),
      children: n.children ? buildParentOptions(n.children, disabledSet) : []
    }))
}

const parentTreeOptions = computed<TreeSelectOption[]>(() => {
  const disabledSet = new Set<string>()
  if (dialogMode.value === 'edit' && form.id !== '') {
    const current = findMenuNodeById(tableData.value, form.id)
    if (current) {
      collectDescendantIds(current, disabledSet)
    }
  }
  return [
    {
      id: 0,
      menuName: '顶级目录',
      children: buildParentOptions(tableData.value, disabledSet)
    }
  ]
})

function menuTypeLabel(menuType: number): string {
  if (menuType === 1) return '目录'
  if (menuType === 2) return '菜单'
  if (menuType === 3) return '按钮'
  return `类型(${menuType})`
}

function menuTypeTag(menuType: number): 'info' | 'primary' | 'warning' {
  if (menuType === 1) return 'info'
  if (menuType === 2) return 'primary'
  return 'warning'
}

function toggleExpandRows(nodes: SysMenuNode[], expand: boolean): void {
  if (!tableRef.value) return
  for (const node of nodes) {
    if (node.children && node.children.length > 0) {
      tableRef.value.toggleRowExpansion(node, expand)
      toggleExpandRows(node.children, expand)
    }
  }
}

function handleToggleExpandAll(): void {
  isExpanded.value = !isExpanded.value
  toggleExpandRows(tableData.value, isExpanded.value)
}

async function loadMenuTree(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchSystemMenuTree()
    tableData.value = Array.isArray(res) ? res : []
  } finally {
    loading.value = false
  }
}

function openCreateDialog(parent?: SysMenuNode): void {
  dialogMode.value = 'create'
  form.id = ''
  form.parentId = parent ? parent.id : 0
  form.menuType = parent ? (parent.menuType === 1 ? 2 : 3) : 1
  form.menuName = ''
  form.path = ''
  form.component = ''
  form.icon = ''
  form.permission = ''
  form.sortOrder = 0
  form.visible = 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

function openEditDialog(row: SysMenuNode): void {
  dialogMode.value = 'edit'
  form.id = row.id
  form.parentId = row.parentId ?? 0
  form.menuType = row.menuType ?? 2
  form.menuName = row.menuName
  form.path = row.path ?? ''
  form.component = row.component ?? ''
  form.icon = row.icon ?? ''
  form.permission = row.permission ?? ''
  form.sortOrder = row.sortOrder ?? 0
  form.visible = row.visible ?? 1
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function handleSubmit(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  const payload = {
    parentId: form.parentId ?? 0,
    menuType: form.menuType,
    menuName: form.menuName.trim(),
    path: form.path.trim() || undefined,
    component: form.component.trim() || undefined,
    icon: form.icon.trim() || undefined,
    permission: form.permission.trim() || undefined,
    sortOrder: form.sortOrder,
    visible: form.visible
  }
  try {
    if (dialogMode.value === 'create') {
      await createSystemMenu(payload)
      ElMessage.success('新增菜单成功')
    } else {
      await updateSystemMenu(form.id, payload)
      ElMessage.success('编辑菜单成功')
    }
    dialogVisible.value = false
    await loadMenuTree()
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: SysMenuNode): Promise<void> {
  if (row.children && row.children.length > 0) {
    ElMessage.warning('存在子菜单，请先删除子菜单后再试')
    return
  }
  try {
    await ElMessageBox.confirm(`确认删除菜单「${row.menuName}」吗？`, '删除菜单确认', {
      confirmButtonText: '确认删除',
      cancelButtonText: '取消',
      type: 'warning'
    })
    await deleteSystemMenu(row.id)
    ElMessage.success('菜单已删除')
    await loadMenuTree()
  } catch {
    // 取消或请求失败
  }
}

onMounted(() => {
  void loadMenuTree()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-button :icon="Refresh" @click="loadMenuTree">刷新菜单树</el-button>
      <el-button :icon="Sort" @click="handleToggleExpandAll">
        {{ isExpanded ? '全部折叠' : '全部展开' }}
      </el-button>
      <el-button v-perm="'system:menu:create'" type="success" :icon="Plus" @click="openCreateDialog()">
        新增顶级目录
      </el-button>
    </div>

    <el-table
      ref="tableRef"
      v-loading="loading"
      :data="tableData"
      row-key="id"
      :default-expand-all="isExpanded"
      :tree-props="{ children: 'children' }"
      border
      stripe
    >
      <el-table-column prop="menuName" label="菜单名称" min-width="180" />
      <el-table-column label="类型" width="90">
        <template #default="{ row }">
          <el-tag :type="menuTypeTag(row.menuType)" size="small">
            {{ menuTypeLabel(row.menuType) }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column prop="path" label="路由路径" min-width="160">
        <template #default="{ row }">
          {{ row.path || '-' }}
        </template>
      </el-table-column>
      <el-table-column prop="icon" label="图标" width="120">
        <template #default="{ row }">
          {{ row.icon || '-' }}
        </template>
      </el-table-column>
      <el-table-column prop="permission" label="权限标识" min-width="160">
        <template #default="{ row }">
          {{ row.permission || '-' }}
        </template>
      </el-table-column>
      <el-table-column prop="sortOrder" label="排序" width="80" />
      <el-table-column label="显隐状态" width="100">
        <template #default="{ row }">
          <el-tag :type="row.visible === 0 ? 'info' : 'success'" size="small">
            {{ row.visible === 0 ? '隐藏' : '显示' }}
          </el-tag>
        </template>
      </el-table-column>
      <el-table-column label="操作" width="230" fixed="right">
        <template #default="{ row }">
          <el-button
            v-if="row.menuType !== 3"
            v-perm="'system:menu:create'"
            type="success"
            link
            :icon="Plus"
            @click="openCreateDialog(row)"
          >
            新增子菜单
          </el-button>
          <el-button v-perm="'system:menu:edit'" type="primary" link :icon="Edit" @click="openEditDialog(row)">
            编辑
          </el-button>
          <el-button v-perm="'system:menu:delete'" type="danger" link :icon="Delete" @click="handleDelete(row)">
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <!-- 新增/编辑菜单弹窗 -->
    <el-dialog
      v-model="dialogVisible"
      :title="dialogMode === 'create' ? '新增菜单' : '编辑菜单'"
      width="540px"
      destroy-on-close
    >
      <el-form ref="formRef" :model="form" :rules="rules" label-width="90px">
        <el-form-item label="上级菜单" prop="parentId">
          <el-tree-select
            v-model="form.parentId"
            :data="parentTreeOptions"
            node-key="id"
            :props="{ label: 'menuName', children: 'children', disabled: 'disabled' }"
            check-strictly
            default-expand-all
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="菜单类型" prop="menuType">
          <el-radio-group v-model="form.menuType">
            <el-radio :value="1">目录</el-radio>
            <el-radio :value="2">菜单</el-radio>
            <el-radio :value="3">按钮</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="菜单名称" prop="menuName">
          <el-input v-model="form.menuName" placeholder="请输入菜单名称" />
        </el-form-item>
        <el-form-item v-if="form.menuType !== 3" label="路由路径" prop="path">
          <el-input v-model="form.path" placeholder="如 /system/menus" />
        </el-form-item>
        <el-form-item v-if="form.menuType === 2" label="组件路径" prop="component">
          <el-input v-model="form.component" placeholder="可选，如 system/menus/index" />
        </el-form-item>
        <el-form-item v-if="form.menuType !== 3" label="图标标识" prop="icon">
          <el-input v-model="form.icon" placeholder="可选，如 system / menu / setting" />
        </el-form-item>
        <el-form-item label="权限标识" prop="permission">
          <el-input v-model="form.permission" placeholder="可选，如 system:menu:list" />
        </el-form-item>
        <el-form-item label="排序权重" prop="sortOrder">
          <el-input-number v-model="form.sortOrder" :min="0" :max="9999" />
        </el-form-item>
        <el-form-item v-if="form.menuType !== 3" label="显隐状态" prop="visible">
          <el-radio-group v-model="form.visible">
            <el-radio :value="1">显示</el-radio>
            <el-radio :value="0">隐藏</el-radio>
          </el-radio-group>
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
