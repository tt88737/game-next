import { http } from '@/utils/http';
import type { PageQuery, PageResult } from '@/shared/types/api';
import type {
  CreateFeedbackPayload,
  CreateH5ReplenishmentPayload,
  CreateWorkOrderPayload,
  CustomerServiceItem,
  FeedbackItem,
  H5BannerItem,
  H5ReplenishmentItem,
  HelpArticleItem,
  NoticeItem,
  SiteMessageItem,
  WorkOrderItem,
} from './types';

export type { H5BannerItem };

/** 查询首页启用的 Banner 轮播列表 */
export function fetchH5Banners(): Promise<H5BannerItem[]> {
  return http.get<H5BannerItem[]>('/h5/ops/banners', { skipAuth: true });
}

export const opsApi = {
  /** 查询首页启用的 Banner 轮播列表 */
  getBanners: fetchH5Banners,

  /** 查询公开启用站点公告列表 */
  getNotices(): Promise<NoticeItem[]> {
    return http.get<NoticeItem[]>('/h5/ops/notices');
  },

  /** 查询启用状态多客服分流列表 */
  getCustomerServices(): Promise<CustomerServiceItem[]> {
    return http.get<CustomerServiceItem[]>('/h5/ops/customer-services', {
      skipAuth: true,
    });
  },

  /** 分页查询本人/全员站内信收件箱 */
  getMessages(query: PageQuery): Promise<PageResult<SiteMessageItem>> {
    return http.get<PageResult<SiteMessageItem>>('/h5/ops/messages', {
      params: {
        pageNo: query.pageNo,
        pageSize: query.pageSize,
      },
    });
  },

  /** 标记站内信为已读（非幂等写接口，禁止重放） */
  markMessageRead(id: string | number): Promise<void> {
    return http.post<void>(
      `/h5/ops/messages/${encodeURIComponent(String(id))}/read`,
      undefined,
      { noMutationReplay: true },
    );
  },

  /** 分页查询我的工单列表 */
  getWorkOrders(query: PageQuery): Promise<PageResult<WorkOrderItem>> {
    return http.get<PageResult<WorkOrderItem>>('/h5/ops/work-orders', {
      params: {
        pageNo: query.pageNo,
        pageSize: query.pageSize,
      },
    });
  },

  /** 提交自助工单（非幂等写接口，禁止重放） */
  submitWorkOrder(payload: CreateWorkOrderPayload): Promise<WorkOrderItem> {
    return http.post<WorkOrderItem>('/h5/ops/work-orders', payload, {
      noMutationReplay: true,
    });
  },

  /** 查询工单详情（强校验会员归属） */
  getWorkOrderDetail(id: string | number): Promise<WorkOrderItem> {
    return http.get<WorkOrderItem>(
      `/h5/ops/work-orders/${encodeURIComponent(String(id))}`,
    );
  },

  /** 查询帮助中心文章列表 */
  getHelpArticles(category?: string): Promise<HelpArticleItem[] | { list?: HelpArticleItem[]; records?: HelpArticleItem[] }> {
    return http.get<HelpArticleItem[] | { list?: HelpArticleItem[]; records?: HelpArticleItem[] }>(
      '/h5/ops/help-articles',
      {
        params: category ? { category } : undefined,
      },
    );
  },

  /** 查询我的意见反馈列表 */
  getFeedbacks(): Promise<FeedbackItem[] | { list?: FeedbackItem[]; records?: FeedbackItem[] }> {
    return http.get<FeedbackItem[] | { list?: FeedbackItem[]; records?: FeedbackItem[] }>(
      '/h5/ops/feedbacks',
    );
  },

  /** 提交意见反馈（非幂等写接口，禁止重放） */
  submitFeedback(payload: CreateFeedbackPayload): Promise<FeedbackItem> {
    return http.post<FeedbackItem>('/h5/ops/feedbacks', payload, {
      noMutationReplay: true,
    });
  },

  /** 查询我的自助补单进度列表（无需传 userId，由后端登录态自动识别） */
  getReplenishments(
    query: PageQuery,
  ): Promise<PageResult<H5ReplenishmentItem> | H5ReplenishmentItem[]> {
    return http.get<PageResult<H5ReplenishmentItem> | H5ReplenishmentItem[]>(
      '/h5/ops/replenishments',
      {
        params: {
          pageNo: query.pageNo,
          pageSize: query.pageSize,
        },
      },
    );
  },

  /** 提交充值 UTR 掉单自助补单（非幂等写接口，禁止重放） */
  createReplenishment(payload: CreateH5ReplenishmentPayload): Promise<H5ReplenishmentItem> {
    return http.post<H5ReplenishmentItem>('/h5/ops/replenishments', payload, {
      noMutationReplay: true,
    });
  },
};
