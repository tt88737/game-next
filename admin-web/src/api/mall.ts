import { http } from '@/utils/http'
import type {
  CreateMallProductParams,
  MallOrderRecord,
  MallProductRecord,
  PageQuery,
  PageResult,
  ShipMallOrderParams
} from '@/types/api'

export interface MallProductQuery extends PageQuery {
  title?: string
  kind?: number | ''
  status?: number | ''
}

export interface MallOrderQuery extends PageQuery {
  orderNo?: string
  userId?: string
  memberAccount?: string
  kind?: number | ''
  status?: number | ''
}

/**
 * 分页查询商城商品与夺宝活动列表（兼容 PageResult 与数组响应）
 */
export function fetchMallProducts(
  params: MallProductQuery
): Promise<PageResult<MallProductRecord> | MallProductRecord[]> {
  return http.get<PageResult<MallProductRecord> | MallProductRecord[]>('/admin/mall/products', {
    params
  })
}

/**
 * 新建商城商品或夺宝活动
 */
export function createMallProduct(
  data: CreateMallProductParams
): Promise<MallProductRecord | void> {
  return http.post<MallProductRecord | void, CreateMallProductParams>(
    '/admin/mall/products/create',
    data,
    { noMutationReplay: true }
  )
}

/**
 * 分页查询商城兑换与夺宝订单
 */
export function fetchMallOrders(params: MallOrderQuery): Promise<PageResult<MallOrderRecord>> {
  return http.get<PageResult<MallOrderRecord>>('/admin/mall/orders', { params })
}

/**
 * 实物兑换订单一键发货
 */
export function shipMallOrder(
  id: string | number,
  data?: ShipMallOrderParams
): Promise<void> {
  return http.post<void, ShipMallOrderParams>(`/admin/mall/orders/${id}/ship`, data ?? {}, {
    noMutationReplay: true
  })
}
