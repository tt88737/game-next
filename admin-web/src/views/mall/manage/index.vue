<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { Plus, Refresh, Search, Van } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import { createMallProduct, fetchMallOrders, fetchMallProducts, shipMallOrder } from '@/api/mall'
import type { MallOrderRecord, MallProductRecord } from '@/types/api'
import { extractPageList, formatAmount, formatDateTime, isValidPositiveAmount } from '@/utils/format'

const activeTab = ref<'products' | 'orders'>('products')

// ==================== Tab1: 商品与夺宝活动管理 ====================
const productLoading = ref(false)
const productTable = ref<MallProductRecord[]>([])
const productTotal = ref(0)

const productQuery = reactive({
  pageNo: 1,
  pageSize: 15,
  title: '',
  kind: '' as number | '',
  status: '' as number | ''
})

const createDialogVisible = ref(false)
const createSubmitting = ref(false)
const createFormRef = ref<FormInstance>()

const createForm = reactive({
  kind: 1 as 1 | 2,
  title: '',
  scoreCost: 100,
  stock: 50,
  taskNum: 5,
  prizeCash: '100.00',
  presetCode: '',
  coverUrl: ''
})

const createRules: FormRules = {
  title: [{ required: true, message: '请输入商品或夺宝活动名称', trigger: 'blur' }],
  scoreCost: [{ required: true, message: '请输入所需积分', trigger: 'blur' }],
  stock: [
    {
      validator: (_rule, value: number, callback) => {
        if (createForm.kind === 1 && (!Number.isInteger(value) || value < 0)) {
          callback(new Error('请输入大于等于 0 的整数库存'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ],
  taskNum: [
    {
      validator: (_rule, value: number, callback) => {
        if (createForm.kind === 2 && (!Number.isInteger(value) || value < 1)) {
          callback(new Error('夺宝总票数必须为大于等于 1 的整数'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ],
  prizeCash: [
    {
      validator: (_rule, value: string, callback) => {
        if (createForm.kind === 2 && !isValidPositiveAmount(value)) {
          callback(new Error('请输入大于 0 的合法开奖奖金'))
        } else {
          callback()
        }
      },
      trigger: 'blur'
    }
  ]
}

function productStatusMeta(row: MallProductRecord): { text: string; type: 'success' | 'info' } {
  if (row.kind === 2) {
    return row.status === 1
      ? { text: '已开奖', type: 'info' }
      : { text: '进行中', type: 'success' }
  }
  return row.status === 1
    ? { text: '已下架', type: 'info' }
    : { text: '已上架', type: 'success' }
}

async function loadProducts(): Promise<void> {
  productLoading.value = true
  try {
    const res = await fetchMallProducts({
      pageNo: productQuery.pageNo,
      pageSize: productQuery.pageSize,
      title: productQuery.title.trim() || undefined,
      kind: productQuery.kind === '' ? undefined : productQuery.kind,
      status: productQuery.status === '' ? undefined : productQuery.status
    })
    if (Array.isArray(res)) {
      productTable.value = res
      productTotal.value = res.length
    } else {
      productTable.value = extractPageList(res)
      productTotal.value = res.total ?? productTable.value.length
    }
  } finally {
    productLoading.value = false
  }
}

function handleProductSearch(): void {
  productQuery.pageNo = 1
  void loadProducts()
}

function handleProductReset(): void {
  productQuery.title = ''
  productQuery.kind = ''
  productQuery.status = ''
  productQuery.pageNo = 1
  void loadProducts()
}

function openCreateDialog(): void {
  createForm.kind = 1
  createForm.title = ''
  createForm.scoreCost = 100
  createForm.stock = 50
  createForm.taskNum = 5
  createForm.prizeCash = '100.00'
  createForm.presetCode = ''
  createForm.coverUrl = ''
  createDialogVisible.value = true
  createFormRef.value?.clearValidate()
}

async function submitCreateProduct(): Promise<void> {
  if (!createFormRef.value) return
  const valid = await createFormRef.value.validate().catch(() => false)
  if (!valid) return

  createSubmitting.value = true
  try {
    await createMallProduct({
      kind: createForm.kind,
      title: createForm.title.trim(),
      scoreCost: createForm.scoreCost,
      stock: createForm.kind === 1 ? createForm.stock : undefined,
      taskNum: createForm.kind === 2 ? createForm.taskNum : undefined,
      prizeCash: createForm.kind === 2 ? createForm.prizeCash.trim() : undefined,
      presetCode: createForm.kind === 2 && createForm.presetCode.trim() ? createForm.presetCode.trim() : undefined,
      coverUrl: createForm.coverUrl.trim() || undefined
    })
    ElMessage.success(createForm.kind === 1 ? '实物商品创建成功' : '夺宝活动创建成功')
    createDialogVisible.value = false
    await loadProducts()
  } finally {
    createSubmitting.value = false
  }
}

// ==================== Tab2: 兑换与夺宝订单管理 ====================
const orderLoading = ref(false)
const shipActionId = ref<string | number | null>(null)
const orderTable = ref<MallOrderRecord[]>([])
const orderTotal = ref(0)

const orderQuery = reactive({
  pageNo: 1,
  pageSize: 15,
  orderNo: '',
  userId: '',
  kind: '' as number | '',
  status: '' as number | ''
})

function orderStatusMeta(row: MallOrderRecord): { text: string; type: 'warning' | 'success' | 'info' } {
  if (row.kind === 2) {
    return row.status === 1
      ? { text: '已开奖', type: 'info' }
      : { text: '参与中', type: 'warning' }
  }
  return row.status === 1
    ? { text: '已发货', type: 'success' }
    : { text: '待发货', type: 'warning' }
}

async function loadOrders(): Promise<void> {
  orderLoading.value = true
  try {
    const res = await fetchMallOrders({
      pageNo: orderQuery.pageNo,
      pageSize: orderQuery.pageSize,
      orderNo: orderQuery.orderNo.trim() || undefined,
      userId: orderQuery.userId.trim() || undefined,
      kind: orderQuery.kind === '' ? undefined : orderQuery.kind,
      status: orderQuery.status === '' ? undefined : orderQuery.status
    })
    orderTable.value = extractPageList(res)
    orderTotal.value = res.total ?? 0
  } finally {
    orderLoading.value = false
  }
}

function handleOrderSearch(): void {
  orderQuery.pageNo = 1
  void loadOrders()
}

function handleOrderReset(): void {
  orderQuery.orderNo = ''
  orderQuery.userId = ''
  orderQuery.kind = ''
  orderQuery.status = ''
  orderQuery.pageNo = 1
  void loadOrders()
}

async function handleShipOrder(row: MallOrderRecord): Promise<void> {
  try {
    await ElMessageBox.confirm(
      `确认对实物兑换订单【${row.orderNo}】（商品：${row.productTitle || row.productId}）执行一键发货吗？`,
      '发货确认',
      { confirmButtonText: '确认发货', cancelButtonText: '取消', type: 'warning' }
    )
  } catch {
    return
  }

  shipActionId.value = row.id
  try {
    await shipMallOrder(row.id, { remark: '后台确认发货' })
    ElMessage.success(`订单【${row.orderNo}】已发货`)
    await loadOrders()
  } finally {
    shipActionId.value = null
  }
}

function handleTabChange(name: string | number): void {
  if (name === 'orders' && orderTable.value.length === 0) {
    void loadOrders()
  }
}

onMounted(() => {
  void loadProducts()
  void loadOrders()
})
</script>

<template>
  <div class="page-card">
    <el-tabs v-model="activeTab" @tab-change="handleTabChange">
      <!-- Tab1: 商品与夺宝活动管理 -->
      <el-tab-pane label="商品与夺宝活动管理" name="products">
        <div class="search-bar" style="justify-content: space-between">
          <div class="search-bar" style="margin-bottom: 0">
            <el-input
              v-model="productQuery.title"
              placeholder="商品 / 活动名称"
              clearable
              style="width: 200px"
              @keyup.enter="handleProductSearch"
            />
            <el-select v-model="productQuery.kind" placeholder="类型" clearable style="width: 140px">
              <el-option label="实物兑换" :value="1" />
              <el-option label="夺宝活动" :value="2" />
            </el-select>
            <el-select v-model="productQuery.status" placeholder="状态" clearable style="width: 140px">
              <el-option label="已上架 / 进行中" :value="0" />
              <el-option label="已下架 / 已开奖" :value="1" />
            </el-select>
            <el-button type="primary" :icon="Search" @click="handleProductSearch">查询</el-button>
            <el-button :icon="Refresh" @click="handleProductReset">重置</el-button>
          </div>
          <el-button type="primary" :icon="Plus" @click="openCreateDialog">新建商品 / 夺宝</el-button>
        </div>

        <el-table v-loading="productLoading" :data="productTable" border stripe>
          <el-table-column prop="id" label="ID" width="80" />
          <el-table-column prop="title" label="商品 / 夺宝名称" min-width="180" />
          <el-table-column label="类型" width="110" align="center">
            <template #default="{ row }">
              <el-tag :type="row.kind === 2 ? 'warning' : 'primary'" size="small">
                {{ row.kind === 2 ? '夺宝活动' : '实物兑换' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="所需积分" width="120" align="right">
            <template #default="{ row }">
              <span class="amount-neutral">{{ row.scoreCost }} 分</span>
            </template>
          </el-table-column>
          <el-table-column label="库存 / 夺宝进度" width="150" align="center">
            <template #default="{ row }">
              <span v-if="row.kind === 2">{{ row.soldNum ?? 0 }} / {{ row.taskNum ?? 0 }} 票</span>
              <span v-else>{{ row.stock }} 件</span>
            </template>
          </el-table-column>
          <el-table-column label="夺宝奖金" width="120" align="right">
            <template #default="{ row }">
              <span v-if="row.kind === 2" class="amount-positive">
                {{ formatAmount(row.prizeCash, 2) }}
              </span>
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column label="预设 / 开奖号" min-width="150">
            <template #default="{ row }">
              <span v-if="row.kind === 2">
                {{ row.winCode ? `开奖：${row.winCode}` : row.presetCode ? `预设：${row.presetCode}` : '随机开奖' }}
              </span>
              <span v-else>-</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="productStatusMeta(row).type" size="small">
                {{ productStatusMeta(row).text }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="创建时间" width="175">
            <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="productQuery.pageNo"
            v-model:page-size="productQuery.pageSize"
            :total="productTotal"
            :page-sizes="[15, 30, 50, 100]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadProducts"
            @size-change="loadProducts"
          />
        </div>
      </el-tab-pane>

      <!-- Tab2: 兑换与夺宝订单管理 -->
      <el-tab-pane label="兑换与夺宝订单管理" name="orders">
        <div class="search-bar">
          <el-input
            v-model="orderQuery.orderNo"
            placeholder="订单号"
            clearable
            style="width: 200px"
            @keyup.enter="handleOrderSearch"
          />
          <el-input
            v-model="orderQuery.userId"
            placeholder="会员ID"
            clearable
            style="width: 140px"
            @keyup.enter="handleOrderSearch"
          />
          <el-select v-model="orderQuery.kind" placeholder="订单类型" clearable style="width: 140px">
            <el-option label="实物兑换" :value="1" />
            <el-option label="夺宝购票" :value="2" />
          </el-select>
          <el-select v-model="orderQuery.status" placeholder="状态" clearable style="width: 140px">
            <el-option label="待发货 / 参与中" :value="0" />
            <el-option label="已发货 / 已开奖" :value="1" />
          </el-select>
          <el-button type="primary" :icon="Search" @click="handleOrderSearch">查询</el-button>
          <el-button :icon="Refresh" @click="handleOrderReset">重置</el-button>
        </div>

        <el-table v-loading="orderLoading" :data="orderTable" border stripe>
          <el-table-column prop="orderNo" label="订单号" min-width="190" />
          <el-table-column prop="userId" label="会员ID" width="95" />
          <el-table-column label="会员账号" min-width="120">
            <template #default="{ row }">{{ row.memberAccount || '-' }}</template>
          </el-table-column>
          <el-table-column label="商品 / 活动" min-width="160">
            <template #default="{ row }">{{ row.productTitle || row.productId }}</template>
          </el-table-column>
          <el-table-column label="类型" width="105" align="center">
            <template #default="{ row }">
              <el-tag :type="row.kind === 2 ? 'warning' : 'primary'" size="small">
                {{ row.kind === 2 ? '夺宝购票' : '实物兑换' }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="数量" width="80" align="center">
            <template #default="{ row }">{{ row.quantity ?? 1 }}</template>
          </el-table-column>
          <el-table-column label="消耗积分" width="110" align="right">
            <template #default="{ row }">
              <span class="amount-negative">-{{ row.scoreSpent }}</span>
            </template>
          </el-table-column>
          <el-table-column label="票号 / 收货信息" min-width="200">
            <template #default="{ row }">
              <span v-if="row.kind === 2">票号：{{ row.ticketCodes || '-' }}</span>
              <span v-else>{{ row.receiverInfo || '-' }}</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <el-tag :type="orderStatusMeta(row).type" size="small">
                {{ orderStatusMeta(row).text }}
              </el-tag>
            </template>
          </el-table-column>
          <el-table-column label="下单时间" width="175">
            <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
          </el-table-column>
          <el-table-column label="操作" width="125" fixed="right">
            <template #default="{ row }">
              <el-button
                v-if="row.kind === 1 && row.status === 0"
                type="primary"
                size="small"
                :icon="Van"
                :loading="shipActionId === row.id"
                @click="handleShipOrder(row)"
              >
                一键发货
              </el-button>
              <span v-else style="color: #94a3b8; font-size: 12px">无需操作</span>
            </template>
          </el-table-column>
        </el-table>

        <div class="pagination-bar">
          <el-pagination
            v-model:current-page="orderQuery.pageNo"
            v-model:page-size="orderQuery.pageSize"
            :total="orderTotal"
            :page-sizes="[15, 30, 50, 100]"
            layout="total, sizes, prev, pager, next"
            @current-change="loadOrders"
            @size-change="loadOrders"
          />
        </div>
      </el-tab-pane>
    </el-tabs>

    <!-- 新建商品 / 夺宝弹窗 -->
    <el-dialog v-model="createDialogVisible" title="新建商品 / 夺宝活动" width="520px" destroy-on-close>
      <el-form ref="createFormRef" :model="createForm" :rules="createRules" label-width="110px">
        <el-form-item label="类型" prop="kind">
          <el-radio-group v-model="createForm.kind">
            <el-radio :value="1">实物兑换</el-radio>
            <el-radio :value="2">夺宝活动</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="名称" prop="title">
          <el-input v-model="createForm.title" placeholder="请输入商品或夺宝活动名称" maxlength="64" />
        </el-form-item>
        <el-form-item label="所需积分" prop="scoreCost">
          <el-input-number v-model="createForm.scoreCost" :min="1" :step="10" style="width: 100%" />
        </el-form-item>

        <template v-if="createForm.kind === 1">
          <el-form-item label="初始库存" prop="stock">
            <el-input-number v-model="createForm.stock" :min="0" :step="1" style="width: 100%" />
          </el-form-item>
        </template>

        <template v-else>
          <el-form-item label="总票数" prop="taskNum">
            <el-input-number v-model="createForm.taskNum" :min="1" :step="1" style="width: 100%" />
          </el-form-item>
          <el-form-item label="开奖奖金" prop="prizeCash">
            <el-input v-model="createForm.prizeCash" placeholder="例如：100.00" />
          </el-form-item>
          <el-form-item label="预设中奖码" prop="presetCode">
            <el-input v-model="createForm.presetCode" placeholder="可选，留空则满票后随机开奖" />
          </el-form-item>
        </template>

        <el-form-item label="封面图URL" prop="coverUrl">
          <el-input v-model="createForm.coverUrl" placeholder="可选" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createDialogVisible = false">取消</el-button>
        <el-button type="primary" :loading="createSubmitting" @click="submitCreateProduct">
          确认创建
        </el-button>
      </template>
    </el-dialog>
  </div>
</template>
