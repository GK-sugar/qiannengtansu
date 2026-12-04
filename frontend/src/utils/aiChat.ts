/** 全站 AI 助手 SSE 客户端：解析 delta / nav / done 事件，供悬浮助手与企业 AI 页共用 */

export interface AssistantNav {
  path: string
  title: string
  titleEn?: string
}

export interface AssistantHistoryItem {
  role: 'user' | 'assistant'
  content: string
}

export interface AssistantChatPayload {
  message: string
  history: AssistantHistoryItem[]
  page?: string
  locale?: string
  sessionId?: string
}

export interface AssistantHandlers {
  onDelta?: (chunk: string) => void
  onNav?: (navs: AssistantNav[]) => void
  onDone?: (live: boolean) => void
}

export async function streamAssistantChat(
  payload: AssistantChatPayload,
  handlers: AssistantHandlers,
  signal?: AbortSignal
): Promise<void> {
  const token = localStorage.getItem('qnct_token')
  const resp = await fetch('/api/v1/ai/chat', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {})
    },
    body: JSON.stringify(payload),
    signal
  })
  if (!resp.ok || !resp.body) {
    let detail = ''
    try { detail = await resp.text() } catch { /* ignore */ }
    throw new Error(`HTTP ${resp.status}${detail ? '：' + detail.slice(0, 160) : ''}`)
  }

  const reader = resp.body.getReader()
  const decoder = new TextDecoder()
  let buffer = ''
  let answer = ''
  let sawNav = false
  let streamError = ''

  const consume = (line: string) => {
    if (!line.startsWith('data:')) return
    const raw = line.slice(5).trim()
    if (!raw || raw === '[DONE]') return
    try {
      const obj = JSON.parse(raw)
      if (obj.error) {
        streamError = String(obj.error)
        return
      }
      if (obj.delta) {
        answer += String(obj.delta)
        handlers.onDelta?.(String(obj.delta))
      }
      if (Array.isArray(obj.nav) && obj.nav.length) {
        sawNav = true
        handlers.onNav?.(obj.nav)
      }
      if (obj.done && typeof obj.live === 'boolean') {
        handlers.onDone?.(obj.live)
      }
    } catch {
      // SSE heartbeat or non-JSON line
    }
  }

  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    const lines = buffer.split('\n')
    buffer = lines.pop() || ''
    lines.forEach(consume)
  }
  buffer += decoder.decode()
  if (buffer.trim()) consume(buffer.trim())

  if (streamError) throw new Error(streamError)
  if (!answer.trim() && !sawNav) throw new Error('EMPTY')
}

export async function fetchAssistantHistory(sessionId: string): Promise<AssistantHistoryItem[]> {
  if (!sessionId) return []
  const token = localStorage.getItem('qnct_token')
  const resp = await fetch(`/api/v1/ai/history?sessionId=${encodeURIComponent(sessionId)}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {}
  })
  if (!resp.ok) return []
  const json = await resp.json().catch(() => null)
  const rows = Array.isArray(json?.data) ? json.data : []
  return rows.map((r: any) => ({
    role: r?.role === 'ASSISTANT' ? 'assistant' : 'user',
    content: String(r?.content ?? '')
  }))
}
