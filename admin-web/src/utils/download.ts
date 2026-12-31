import axios from 'axios'
import { ElMessage } from 'element-plus'
import { clearAuthStorage, getAccessToken } from '@/utils/token'

function parseFilenameFromDisposition(disposition?: string | null): string | null {
  if (!disposition) return null
  const utf8Match = disposition.match(/filename\*=UTF-8''([^;\s]+)/i)
  if (utf8Match?.[1]) {
    try {
      return decodeURIComponent(utf8Match[1].replace(/["']/g, ''))
    } catch {
      return utf8Match[1].replace(/["']/g, '')
    }
  }
  const plainMatch = disposition.match(/filename="?([^";]+)"?/i)
  return plainMatch?.[1]?.trim() || null
}

async function readBlobErrorMessage(data: unknown, fallback: string): Promise<string> {
  if (data instanceof Blob) {
    try {
      const text = await data.text()
      const parsed = JSON.parse(text) as { message?: string }
      if (parsed?.message) return parsed.message
    } catch {
      // 非 JSON 错误体，回退默认提示
    }
  }
  return fallback
}

function cleanParams(
  params?: Record<string, string | number | boolean | null | undefined>
): Record<string, string | number | boolean> | undefined {
  if (!params) return undefined
  const out: Record<string, string | number | boolean> = {}
  for (const [k, v] of Object.entries(params)) {
    if (v !== undefined && v !== null && v !== '') {
      out[k] = v
    }
  }
  return out
}

export interface CsvDownloadResult {
  filename: string
  truncated: boolean
  total: number | null
}

/**
 * 携带鉴权 Token 以 Blob 方式流式下载服务端 CSV，
 * 自动读取 X-Export-Truncated / X-Export-Total 响应头并在截断时弹出警告。
 */
export async function downloadCsvWithAuth(
  url: string,
  params?: Record<string, string | number | boolean | null | undefined>,
  defaultFilename = 'export.csv'
): Promise<CsvDownloadResult> {
  const token = getAccessToken()
  const baseURL = import.meta.env.VITE_API_BASE_URL || '/api/v1'
  const normalizedUrl = url.startsWith('http') ? url : `${baseURL}${url.startsWith('/') ? '' : '/'}${url}`

  try {
    const response = await axios.get<Blob>(normalizedUrl, {
      params: cleanParams(params),
      responseType: 'blob',
      timeout: 60000,
      headers: token ? { Authorization: `Bearer ${token}` } : undefined
    })

    const headers = response.headers ?? {}
    const contentType = String(headers['content-type'] || '')
    if (contentType.includes('application/json')) {
      const msg = await readBlobErrorMessage(response.data, '导出失败')
      ElMessage.error(msg)
      throw new Error(msg)
    }

    const truncatedRaw = String(
      headers['x-export-truncated'] ?? headers['X-Export-Truncated'] ?? ''
    ).toLowerCase()
    const truncated = truncatedRaw === 'true' || truncatedRaw === '1'
    const totalRaw = headers['x-export-total'] ?? headers['X-Export-Total']
    const totalNum = totalRaw !== undefined && totalRaw !== null && totalRaw !== '' ? Number(totalRaw) : null
    const total = totalNum !== null && Number.isFinite(totalNum) ? totalNum : null

    const headerFilename = parseFilenameFromDisposition(
      (headers['content-disposition'] as string | undefined) ||
        (headers['Content-Disposition'] as string | undefined)
    )
    const filename = (headerFilename || defaultFilename).endsWith('.csv')
      ? headerFilename || defaultFilename
      : `${headerFilename || defaultFilename}.csv`

    const blob = new Blob([response.data], { type: 'text/csv;charset=utf-8;' })
    const objectUrl = URL.createObjectURL(blob)
    const link = document.createElement('a')
    link.href = objectUrl
    link.download = filename
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    URL.revokeObjectURL(objectUrl)

    if (truncated) {
      ElMessage.warning('已截断导出前 10000 条（仍有更多符合条件数据未导出），请缩小筛选范围后分批导出')
    } else {
      ElMessage.success(total !== null ? `导出成功，共 ${total} 条记录` : '导出成功')
    }

    return { filename, truncated, total }
  } catch (err: unknown) {
    if (axios.isAxiosError(err)) {
      const status = err.response?.status
      if (status === 401) {
        clearAuthStorage()
        window.dispatchEvent(new CustomEvent('admin:unauthorized'))
        ElMessage.error('登录状态已过期，请重新登录')
      } else {
        const msg = await readBlobErrorMessage(
          err.response?.data,
          status ? `导出失败（HTTP ${status}）` : '导出失败，请检查网络连接'
        )
        ElMessage.error(msg)
      }
    }
    throw err
  }
}
