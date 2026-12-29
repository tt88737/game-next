import { http } from '@/utils/http'
import type { CommonUploadResult } from '@/types/api'

/**
 * 通用图片/文件上传，返回可访问的 URL
 */
export async function uploadCommonImage(file: File): Promise<string> {
  const formData = new FormData()
  formData.append('file', file)
  const res = await http.post<CommonUploadResult | string, FormData>(
    '/admin/common/upload',
    formData,
    {
      headers: { 'Content-Type': 'multipart/form-data' },
      noMutationReplay: true
    }
  )
  if (typeof res === 'string') {
    return res
  }
  if (res && typeof res.url === 'string') {
    return res.url
  }
  throw new Error('上传响应缺少图片地址')
}
