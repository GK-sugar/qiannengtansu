import request from '@/utils/request'

/** 后端 maxLimit=100：单页永远不超过 100，避免 size 被截断或返回 400。 */
export const PAGE_SIZE = 100

export interface ApiPage<T> {
  records?: T[]
  total?: number
}

export interface PageChunk<T> {
  rows: T[]
  total: number | null
}

/** 兼容分页对象与旧版数组响应。 */
export function readPageChunk<T>(body: unknown): PageChunk<T> {
  if (Array.isArray(body)) {
    return { rows: body as T[], total: body.length }
  }
  const page = (body ?? {}) as ApiPage<T>
  const total = Number(page.total)
  return {
    rows: Array.isArray(page.records) ? page.records : [],
    total: Number.isFinite(total) ? total : null
  }
}

/**
 * 逐页拉取列表，单页固定 100。用于需要全量数据做本地聚合的页面，
 * 既满足后端 size 上限，又不会像 size=200 那样被截断或 400。
 */
export async function fetchAllPages<T>(
  url: string,
  params: Record<string, unknown> = {},
  maxPages = 50
): Promise<T[]> {
  const rows: T[] = []
  for (let page = 1; page <= maxPages; page++) {
    const response: any = await request.get(url, { params: { ...params, page, size: PAGE_SIZE } })
    const chunk = readPageChunk<T>(response?.data)
    rows.push(...chunk.rows)
    if (chunk.rows.length < PAGE_SIZE) break
    if (chunk.total != null && rows.length >= chunk.total) break
  }
  return rows
}
