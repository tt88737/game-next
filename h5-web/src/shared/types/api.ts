/** 后端统一响应包装 */
export interface Result<T> {
  code: number;
  message: string;
  data: T;
  timestamp?: number;
}

/** 后端统一分页响应（扁平分页） */
export interface PageResult<T> {
  records: T[];
  total: number;
  pageNo: number;
  pageSize: number;
}

/** 扁平分页查询参数 */
export interface PageQuery {
  pageNo: number;
  pageSize: number;
}
