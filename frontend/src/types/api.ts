/** 后端统一 Result 包装；分页接口额外返回 total */
export interface ApiResult<T> {
  code: number
  msg: string
  data: T
  total?: number
}

export function errorMessage(error: unknown, fallback: string): string {
  if (error instanceof Error && error.message) return error.message
  if (error && typeof error === 'object' && 'message' in error) {
    const message = (error as { message?: unknown }).message
    if (typeof message === 'string' && message) return message
  }
  return fallback
}
