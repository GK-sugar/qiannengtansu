<template>
  <div class="page ai-page">
    <div class="hero-banner">
      <div class="title">{{ t('AI 碳管家', 'AI Carbon Assistant') }}</div>
      <div class="sub">{{ t('企业碳智能问答：政策解读 · 核算方法 · 异常解释 · 建议生成', 'Enterprise carbon Q&A: policy interpretation · accounting methods · anomaly explanation · recommendation generation') }}</div>
    </div>

    <div class="chat-card">
      <div class="chat-side">
        <div class="side-block">
          <div class="side-title"><el-icon><MagicStick /></el-icon> {{ t('建议问题', 'Suggested Questions') }}</div>
          <button v-for="q in quickQs" :key="q.zh" class="q-chip" @click="ask(q.zh)">{{ locale === 'zh' ? q.zh : q.en }}</button>
        </div>
        <div class="side-block">
          <div class="side-title"><el-icon><InfoFilled /></el-icon> {{ t('企业上下文', 'Enterprise Context') }}</div>
          <div class="ctx-list">
            <div class="ctx-item"><span class="dot"></span>{{ t('活动数据与排放记录由后端实时读取', 'Activity data & emission records read from backend in real time') }}</div>
            <div class="ctx-item"><span class="dot"></span>{{ t('现行因子与待处理预警由后端组装', 'Current factors & pending alerts assembled by backend') }}</div>
          </div>
        </div>
        <div class="side-foot">
          {{ modeText }}<br />
          <span class="dim">{{ t('前端不保存本地答案，也不在接口失败后生成替代回答', 'No local answers cached; no fallback when API fails') }}</span>
        </div>
      </div>

      <div class="chat-main">
        <div ref="msgBox" class="msg-list">
          <div class="msg welcome">
            <img src="@/assets/ai/mascot.png" class="bot-avatar" :alt="t('黔能碳溯', 'Qian-Neng Carbon Trace')" />
            <div class="welcome-text">{{ t('您好，我是您的 AI 碳管家。可以询问核算方法、法规政策，或请后端结合企业数据解释排放波动。', 'Hi, I am your AI Carbon Assistant. Ask about accounting methods, regulations, or let the backend explain emission fluctuations with your data.') }}</div>
          </div>
          <el-alert v-if="chatError" class="chat-error" type="error" :closable="false" show-icon :title="chatError" />
          <div v-for="(m, i) in messages" :key="i" class="msg" :class="m.role">
            <img v-if="m.role === 'ai'" src="@/assets/ai/mascot.png" class="bot-avatar" :alt="t('黔能碳溯', 'Qian-Neng Carbon Trace')" />
            <div v-if="m.role === 'ai'" class="msg-body">
              <div v-if="m.content" class="bubble">{{ m.content }}</div>
              <div v-if="m.nav?.length" class="ai-navs">
                <button v-for="n in m.nav" :key="n.path" class="ai-nav" @click="go(n)">
                  <span>{{ navLabel(n) }}</span><span class="ai-nav-arrow">→</span>
                </button>
              </div>
            </div>
            <div v-else class="bubble">{{ m.content }}</div>
          </div>
          <div v-if="typing && !hasStreamingContent" class="msg ai">
            <img src="@/assets/ai/mascot.png" class="bot-avatar" :alt="t('黔能碳溯', 'Qian-Neng Carbon Trace')" />
            <div class="bubble typing"><span></span><span></span><span></span></div>
          </div>
        </div>
        <div class="input-bar">
          <el-input v-model="draft" type="textarea" :rows="2" resize="none"
            :placeholder="t('输入你的问题，Enter 发送，Shift+Enter 换行', 'Type your question. Enter to send, Shift+Enter for newline')"
            @keydown.enter.exact.prevent="send" />
          <el-button type="primary" class="send-btn" :loading="typing" :aria-label="t('发送消息', 'Send message')" @click="send">
            <el-icon><Promotion /></el-icon>
          </el-button>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { MagicStick, InfoFilled, Promotion } from '@element-plus/icons-vue'
import { locale, t } from '@/utils/i18n'
import { fetchAssistantHistory, type AssistantNav } from '@/utils/aiChat'

interface Msg { role: 'user' | 'ai'; content: string; nav?: AssistantNav[] }

const router = useRouter()

const SESSION_KEY = 'qnct_ai_page_session_id'
function newSessionId() {
  try {
    return crypto.randomUUID()
  } catch {
    return 'ai-page-' + Date.now() + '-' + Math.random().toString(36).slice(2, 10)
  }
}
function readSessionId() {
  try {
    let sid = sessionStorage.getItem(SESSION_KEY) || ''
    if (!sid) {
      sid = newSessionId()
      sessionStorage.setItem(SESSION_KEY, sid)
    }
    return sid
  } catch {
    return newSessionId()
  }
}
const sessionId = readSessionId()
const messages = ref<Msg[]>([])
const draft = ref('')
const typing = ref(false)
const chatError = ref('')
const msgBox = ref<HTMLElement>()
/** 初始文案：跟随 locale；SSE done 事件可通过 setter 动态切换 */
const _modeLocal = ref<string | null>(null)
const modeText = computed({
  get: () => _modeLocal.value ?? (locale.value === 'zh' ? '回答由后端 AI 服务生成' : 'Answers from backend AI service'),
  set: (v: string) => { _modeLocal.value = v }
})
const hasStreamingContent = computed(() => {
  const last = messages.value[messages.value.length - 1]
  return !!last && last.role === 'ai' && (!!last.content || !!last.nav?.length)
})
const quickQs = [
  { zh: '本期排放环比变化的原因是什么？', en: 'What caused the emission change this period?' },
  { zh: '欧盟 CBAM 对煤炭出口有何要求？', en: 'What are CBAM requirements for coal exports?' },
  { zh: '化验单低位发热量如何影响范围一核算？', en: 'How does NCV affect Scope 1 accounting?' },
  { zh: '如何降低外购电力的范围二排放？', en: 'How to reduce Scope 2 emissions from purchased electricity?' }
]

function navLabel(n: AssistantNav) {
  return locale.value === 'zh' ? n.title : (n.titleEn || n.title)
}

function go(n: AssistantNav) {
  void router.push(n.path)
}

async function scrollBottom() {
  await nextTick()
  if (msgBox.value) msgBox.value.scrollTop = msgBox.value.scrollHeight
}

async function backendReply(text: string) {
  const token = localStorage.getItem('qnct_token')
  const ctrl = new AbortController()
  const timer = setTimeout(() => ctrl.abort(), 120000)
  try {
    const history = messages.value.slice(-7, -1).map((m) => ({
      role: m.role === 'ai' ? 'assistant' : 'user', content: m.content
    }))
    const resp = await fetch('/api/v1/ai/chat', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', ...(token ? { Authorization: `Bearer ${token}` } : {}) },
      body: JSON.stringify({ message: text, history, page: '/enterprise/ai', locale: locale.value, sessionId }),
      signal: ctrl.signal
    })
    if (!resp.ok || !resp.body) {
      let detail = ''
      try { detail = await resp.text() } catch { /* ignore read failure */ }
      throw new Error(t('AI 服务请求失败（HTTP ', 'AI service request failed (HTTP ') + resp.status + ')' + (detail ? '：' + detail.slice(0, 160) : ''))
    }

    const reader = resp.body.getReader()
    const decoder = new TextDecoder()
    let buffer = ''
    let answer = ''
    let streamError = ''
    let sawNav = false
    let liveMsg: Msg | null = null

    const consume = (line: string) => {
      if (!line.startsWith('data:')) return
      const payload = line.slice(5).trim()
      if (!payload || payload === '[DONE]') return
      try {
        const obj = JSON.parse(payload)
        if (obj.error) {
          streamError = String(obj.error)
          return
        }
        if (obj.delta) {
          if (!liveMsg) {
            messages.value.push({ role: 'ai', content: '' })
            liveMsg = messages.value[messages.value.length - 1]
          }
          answer += String(obj.delta)
          liveMsg.content = answer
          void scrollBottom()
        }
        if (Array.isArray(obj.nav) && obj.nav.length) {
          if (!liveMsg) {
            messages.value.push({ role: 'ai', content: '' })
            liveMsg = messages.value[messages.value.length - 1]
          }
          liveMsg.nav = obj.nav
          sawNav = true
          void scrollBottom()
        }
        if (obj.done && typeof obj.live === 'boolean') {
          modeText.value = obj.live ? t('后端实时模型 · 结合数据库上下文', 'Backend real-time model with database context') : t('后端知识库引擎 · 结合数据库上下文', 'Backend knowledge engine with database context')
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
    if (!answer.trim() && !sawNav) throw new Error(t('AI 服务未返回有效回答', 'AI service returned no content'))
  } catch (e: any) {
    const last = messages.value[messages.value.length - 1]
    if (last?.role === 'ai' && !last.content && !last.nav?.length) messages.value.pop()
    const message = e?.name === 'AbortError' ? t('AI 服务请求超时，请稍后重试', 'AI service timeout, please try again') : (e?.message || t('AI 服务请求失败，请稍后重试', 'AI service failed, please try again'))
    chatError.value = message
    throw e
  } finally {
    clearTimeout(timer)
  }
}

onMounted(async () => {
  try {
    const rows = await fetchAssistantHistory(sessionId)
    if (rows.length && !messages.value.length) {
      messages.value = rows.map((r) => ({
        role: r.role === 'assistant' ? 'ai' as const : 'user' as const,
        content: r.content
      }))
      await scrollBottom()
    }
  } catch {
    /* 历史加载失败不阻断新对话 */
  }
})

async function ask(q: string) {
  draft.value = q
  await send()
}

async function send() {
  const text = draft.value.trim()
  if (!text || typing.value) return
  messages.value.push({ role: 'user', content: text })
  draft.value = ''
  chatError.value = ''
  typing.value = true
  await scrollBottom()
  try {
    await backendReply(text)
  } catch {
    // error displayed in chat area
  } finally {
    typing.value = false
    await scrollBottom()
  }
}
</script>

<style scoped lang="scss">
.ai-page { min-height: calc(100vh - 180px); }
.chat-card {
  display: flex;
  flex: 1;
  height: calc(100vh - 280px);
  min-height: 520px;
  background: var(--qn-card);
  border: 1px solid var(--qn-border);
  border-radius: 16px;
  overflow: hidden;
  box-shadow: var(--qn-shadow);
}
.chat-side {
  width: 240px;
  flex-shrink: 0;
  padding: 18px 14px;
  background: linear-gradient(180deg, #f7fafc 0%, #f0f5f9 100%);
  border-right: 1px solid var(--qn-border);
  display: flex;
  flex-direction: column;
  gap: 14px;
}
.side-title { display: flex; align-items: center; gap: 6px; font-size: 13px; font-weight: 600; color: var(--qn-text); margin-bottom: 10px; }
.q-chip {
  display: block;
  width: 100%;
  text-align: left;
  padding: 9px 12px;
  margin-bottom: 8px;
  font-size: 12.5px;
  color: var(--qn-text-2);
  background: #fff;
  border: 1px solid var(--qn-border);
  border-radius: 10px;
  cursor: pointer;
  transition: all 0.2s;
  &:hover { color: var(--qn-primary); border-color: var(--qn-primary); transform: translateX(2px); }
}
.ctx-item { display: flex; gap: 8px; align-items: center; font-size: 12px; color: var(--qn-text-2); margin-bottom: 8px;
  .dot { width: 6px; height: 6px; border-radius: 50%; background: var(--qn-primary); } }
.side-foot { margin-top: auto; font-size: 11px; color: var(--qn-text-2); line-height: 1.7;
  .dim { color: var(--qn-text-3); } }
.chat-main { flex: 1; display: flex; flex-direction: column; min-width: 0; }
.msg-list { flex: 1; overflow-y: auto; padding: 22px 26px; }
.chat-error { margin-bottom: 16px; }
.msg { display: flex; gap: 10px; margin-bottom: 18px; max-width: 80%;
  &.user { margin-left: auto; flex-direction: row-reverse;
    .bubble { background: linear-gradient(120deg, #00b581, #00c9a7); color: #fff; border-radius: 14px 4px 14px 14px; } }
  &.ai .bubble { background: #f2f6fa; color: var(--qn-text); border-radius: 4px 14px 14px 14px; } }
.bot-avatar { width: 34px; height: 34px; border-radius: 50%; flex-shrink: 0; box-shadow: 0 0 0 2px rgba(0,181,129,.2); }
.msg-body { display: flex; flex-direction: column; gap: 6px; min-width: 0; max-width: 100%; }
.ai-navs { display: flex; flex-direction: column; gap: 6px; }
.ai-nav {
  display: flex; align-items: center; justify-content: space-between; gap: 10px;
  padding: 8px 11px; border-radius: 9px; cursor: pointer;
  font-size: 12.5px; font-weight: 600; text-align: left;
  color: #006b52; background: #ecfbf4; border: 1px solid #b9ead7;
  transition: all .18s;
  &:hover { background: #ddf7ec; border-color: #7fd6b8; transform: translateX(2px); }
  .ai-nav-arrow { color: #00a67a; }
}
.bubble { padding: 11px 15px; font-size: 13.5px; line-height: 1.75; white-space: pre-wrap; }
.welcome-text { background: #f2f6fa; padding: 11px 15px; border-radius: 4px 14px 14px 14px; font-size: 13.5px; color: var(--qn-text); line-height: 1.8; }
.typing { display: inline-flex; gap: 4px; padding: 14px 16px;
  span { width: 6px; height: 6px; border-radius: 50%; background: #9db2c8; animation: blink 1.2s infinite;
    &:nth-child(2) { animation-delay: 0.2s; } &:nth-child(3) { animation-delay: 0.4s; } } }
@keyframes blink { 0%, 80%, 100% { opacity: 0.25; } 40% { opacity: 1; } }
.input-bar { display: flex; gap: 12px; padding: 14px 18px; border-top: 1px solid var(--qn-border);
  .send-btn { width: 44px; height: 100%; border-radius: 10px; } }
@media (max-width: 900px) { .chat-side { display: none; } }
</style>
