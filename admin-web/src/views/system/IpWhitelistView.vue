<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Delete, Plus, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { createIpWhitelist, deleteIpWhitelist, fetchIpWhitelist } from '@/api/system'
import type { PageResult, SysIpWhitelistRecord } from '@/types/api'
import { extractPageList, formatDateTime } from '@/utils/format'

const loading = ref(false)
const tableData = ref<SysIpWhitelistRecord[]>([])

const query = reactive({
  ip: ''
})

const dialogVisible = ref(false)
const submitting = ref(false)
const formRef = ref<FormInstance>()

const form = reactive({
  ip: '',
  remark: ''
})

const rules: FormRules = {
  ip: [
    { required: true, message: '请输入白名单 IP 地址', trigger: 'blur' },
    {
      pattern: /^(\d{1,3}\.){3}\d{1,3}(\/\d{1,2})?$/,
      message: '请输入合法的 IPv4 地址或 CIDR 网段（如 192.168.1.1）',
      trigger: 'blur'
    }
  ]
}

async function loadIpWhitelist(): Promise<void> {
  loading.value = true
  try {
    const res = await fetchIpWhitelist({
      ipAddress: query.ip.trim() || undefined
    })
    if (Array.isArray(res)) {
      tableData.value = res
    } else {
      const pageRes = res as PageResult<SysIpWhitelistRecord>
      tableData.value = extractPageList(pageRes)
    }
  } finally {
    loading.value = false
  }
}

function handleSearch(): void {
  void loadIpWhitelist()
}

function handleReset(): void {
  query.ip = ''
  void loadIpWhitelist()
}

function openCreateDialog(): void {
  form.ip = ''
  form.remark = ''
  dialogVisible.value = true
  formRef.value?.clearValidate()
}

async function submitForm(): Promise<void> {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  submitting.value = true
  try {
    const ipVal = form.ip.trim()
    await createIpWhitelist({
      ip: ipVal,
      ipAddress: ipVal,
      remark: form.remark.trim() || undefined
    })
    ElMessage.success('IP 白名单添加成功')
    dialogVisible.value = false
    await loadIpWhitelist()
  } finally {
    submitting.value = false
  }
}

async function handleDelete(row: SysIpWhitelistRecord): Promise<void> {
  const ipLabel = row.ipAddress || row.ip || String(row.id)
  try {
    await ElMessageBox.confirm(`确认删除白名单 IP「${ipLabel}」吗？`, '删除确认', {
      type: 'warning',
      confirmButtonText: '确认删除',
      cancelButtonText: '取消'
    })
    await deleteIpWhitelist(row.id)
    ElMessage.success('已删除白名单 IP')
    await loadIpWhitelist()
  } catch (error) {
    if (error !== 'cancel') {
      return
    }
  }
}

onMounted(() => {
  void loadIpWhitelist()
})
</script>

<template>
  <div class="page-card">
    <div class="search-bar">
      <el-input
        v-model="query.ip"
        placeholder="搜索 IP 地址"
        clearable
        style="width: 220px"
        @keyup.enter="handleSearch"
      />
      <el-button type="primary" :icon="Search" @click="handleSearch">查询</el-button>
      <el-button :icon="Refresh" @click="handleReset">重置</el-button>
      <el-button
        v-perm="'system:ipwhitelist:save'"
        type="primary"
        :icon="Plus"
        @click="openCreateDialog"
      >
        新增白名单 IP
      </el-button>
    </div>

    <el-table v-loading="loading" :data="tableData" border stripe>
      <el-table-column prop="id" label="ID" width="90" />
      <el-table-column label="IP 地址 / 网段" min-width="180">
        <template #default="{ row }">
          {{ row.ipAddress || row.ip || '-' }}
        </template>
      </el-table-column>
      <el-table-column label="备注说明" min-width="240" show-overflow-tooltip>
        <template #default="{ row }">
          {{ row.remark || row.description || '-' }}
        </template>
      </el-table-column>
      <el-table-column label="操作人" width="140">
        <template #default="{ row }">
          {{ row.createdBy || row.operator || '-' }}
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
            v-perm="'system:ipwhitelist:save'"
            type="danger"
            link
            :icon="Delete"
            @click="handleDelete(row)"
          >
            删除
          </el-button>
        </template>
      </el-table-column>
    </el-table>

    <el-dialog v-model="dialogVisible" title="新增后台 IP 白名单" width="460px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-width="96px">
        <el-form-item label="IP 地址" prop="ip">
          <el-input v-model="form.ip" placeholder="例如 192.168.1.100 或 10.0.0.0/24" />
        </el-form-item>
        <el-form-item label="备注说明" prop="remark">
          <el-input
            v-model="form.remark"
            type="textarea"
            :rows="3"
            placeholder="请输入用途或归属地说明（可选）"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="submitting" @click="submitForm">确认提交</el-button>
      </template>
    </el-dialog>
  </div>
</template>
