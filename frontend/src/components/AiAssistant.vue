<template>
  <div v-if="visible" class="ai-assist">
    <transition name="ai-pop">
      <section v-if="open" ref="panelRef" class="ai-panel" role="dialog" aria-modal="true"
               aria-label="AI Assistant" tabindex="-1"
               @keydown.escape.stop.prevent="closePanel" @keydown.tab="trapFocus">
        <header class="ai-head">
          <img :src="mascot" class="ai-head-avatar" :alt="t('小碳', 'Xiaotan')" />
          <div class="ai-head-meta">
            <div class="ai-head-name">{{ t('小碳 · AI 碳管家', 'Xiaotan · AI Assistant') }}</div>
            <div class="ai-head-sub"><i class="ai-dot"></i>{{ modeText }}</div>
          </div>
          <button class="ai-close" :title="t('收起', 'Close')" :aria-label="t('收起', 'Close')" @click="closePanel">✕</button>
        </header>

        <div ref="msgBox" class="ai-msgs">
          <div v-if="!messages.length" class="ai-msg ai">
            <img :src="mascot" class="ai-avatar" alt="" />
            <div class="ai-bubble">{{ welcome }}</div>
          </div>
          <template v-for="(m, i) in messages" :key="i">
            <div class="ai-msg" :class="m.role">
              <img v-if="m.role === 'ai'" :src="mascot" class="ai-avatar" alt="" />
              <div class="ai-body">
                <div v-if="m.content" class="ai-bubble">{{ m.content }}</div>
                <div v-if="m.nav?.length" class="ai-navs">
                  <button v-for="n in m.nav" :key="n.path" class="ai-nav" @click="go(n)">
                    <span class="ai-nav-icon">↗</span>
                    <span class="ai-nav-text">{{ navLabel(n) }}</span>
                    <span class="ai-nav-arrow">→</span>
                  </button>
                </div>
              </div>
            </div>
          </template>
          <div v-if="typing && !hasStreaming" class="ai-msg ai">
            <img :src="mascot" class="ai-avatar" alt="" />
            <div class="ai-bubble ai-typing"><span></span><span></span><span></span></div>
          </div>
          <div v-if="error" class="ai-error">{{ error }}</div>
        </div>

        <div class="ai-quick">
          <button v-for="q in quickAsks" :key="q.label" class="ai-chip" :disabled="typing" @click="send(q.ask)">
            {{ q.label }}
          </button>
        </div>

        <footer class="ai-input">
          <textarea v-model="draft" rows="1" :placeholder="t('问功能、问数据，或让我打开某个页面…', 'Ask about features, data, or ask me to open a page…')"
            @keydown.enter.exact.prevent="send()" />
          <button class="ai-send" :disabled="!draft.trim() || typing" :title="t('发送', 'Send')" :aria-label="t('发送', 'Send')" @click="send()">
            <el-icon><Promotion /></el-icon>
          </button>
        </footer>
      </section>
    </transition>

    <button ref="fabRef" class="ai-fab" :class="{ active: open }" :title="t('AI 碳管家', 'AI Assistant')"
      :aria-label="t('打开 AI 碳管家', 'Open AI Assistant')" @click="open = !open">
      <img :src="mascot" :alt="t('小碳', 'Xiaotan')" />
      <span v-if="!open" class="ai-fab-ping"></span>
      <span v-if="!open" class="ai-fab-tag">{{ t('问我', 'Ask me') }}</span>
    </button>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Promotion } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { locale, t } from '@/utils/i18n'
import { fetchAssistantHistory, streamAssistantChat, type AssistantNav } from '@/utils/aiChat'
import mascot from '@/assets/ai/mascot.png'

interface Msg {
  role: 'user' | 'ai'
  content: string
  nav?: AssistantNav[]
}

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const open = ref(false)
const messages = ref<Msg[]>([])
const draft = ref('')
const typing = ref(false)
const error = ref('')
const msgBox = ref<HTMLElement>()
const panelRef = ref<HTMLElement>()
const fabRef = ref<HTMLButtonElement>()
const liveMode = ref<boolean | null>(null)
let ctrl: AbortController | null = null

const SESSION_KEY = 'qnct_ai_session_id'
function newSessionId() {
  try {
    return crypto.randomUUID()
  } catch {
    return 'ai-' + Date.now() + '-' + Math.random().toString(36).slice(2, 10)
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
let historyLoaded = false
async function loadHistory() {
  if (historyLoaded) return
  // 登录页/公开页不调用受保护接口，避免控制台 401；登录后由 visible 侦听补加载
  if (!auth.isLoggedIn || route.meta.public) return
  historyLoaded = true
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
}

const visible = computed(() =>
  auth.isLoggedIn && !route.meta.public && route.path !== '/enterprise/ai'
)
const roleKey = computed(() => auth.user?.key || 'enterprise')
const welcome = computed(() => t(
  '您好，我是小碳，黔能碳溯的 AI 碳管家。可以问我平台功能与数据，或直接说“打开碳排核算与报告”，我会带您跳转。',
  'Hi, I am Xiaotan, your AI assistant for Qian-Neng Carbon Trace. Ask about features or data, or say "Open Calculation & Report" and I will take you there.'
))
const modeText = computed(() => {
  if (liveMode.value === true) return t('实时模型 · 项目知识与数据库', 'Live model · project knowledge & database')
  if (liveMode.value === false) return t('知识库引擎 · 项目知识与数据库', 'Knowledge engine · project knowledge & database')
  return t('已接入后端 AI 服务', 'Connected to backend AI service')
})
const hasStreaming = computed(() => {
  const last = messages.value[messages.value.length - 1]
  return !!last && last.role === 'ai' && (!!last.content || !!last.nav?.length)
})

const navSuggestion = computed(() => {
  const map: Record<string, { zh: string; en: string }> = {
    enterprise: { zh: '打开碳排核算与报告', en: 'Open Calculation & Report' },
    gov: { zh: '打开态势感知大屏', en: 'Open Big Screen' },
    agency: { zh: '打开数据包接收', en: 'Open Package Inbox' },
    national: { zh: '打开终审与发证中心', en: 'Open Final Review & Issuing' },
    admin: { zh: '打开系统监控看板', en: 'Open System Monitor' }
  }
  return map[roleKey.value] ?? map.enterprise
})

const navAsk = computed(() => locale.value === 'zh' ? navSuggestion.value.zh : navSuggestion.value.en)
const quickAsks = computed(() => [
  { label: t('你能做什么？', 'What can you do?'), ask: t('你能做什么？', 'What can you do?') },
  { label: navAsk.value, ask: navAsk.value },
  { label: t('这个页面能做什么？', 'What can this page do?'), ask: t('这个页面能做什么？', 'What can this page do?') },
  { label: t('结合数据库：有哪些待处理事项？', 'From the database: what is pending?'), ask: t('结合数据库回答：当前有哪些待处理事项？', 'Based on the database, what items are pending now?') }
])

function navLabel(n: AssistantNav) {
  return locale.value === 'zh' ? n.title : (n.titleEn || n.title)
}

async function scrollBottom() {
  await nextTick()
  if (msgBox.value) msgBox.value.scrollTop = msgBox.value.scrollHeight
}

async function send(text?: string) {
  const content = (text ?? draft.value).trim()
  if (!content || typing.value) return
  messages.value.push({ role: 'user', content })
  draft.value = ''
  error.value = ''
  typing.value = true
  await scrollBottom()

  ctrl = new AbortController()
  const timer = window.setTimeout(() => ctrl?.abort(), 120_000)
  const reply: { msg: Msg | null } = { msg: null }
  try {
    const history = messages.value.slice(0, -1).slice(-8).map((m) => ({
      role: m.role === 'ai' ? 'assistant' as const : 'user' as const,
      content: m.content
    }))
    await streamAssistantChat(
      { message: content, history, page: route.path, locale: locale.value, sessionId },
      {
        onDelta(chunk) {
          if (!reply.msg) {
            reply.msg = { role: 'ai', content: '' }
            messages.value.push(reply.msg)
          }
          reply.msg.content += chunk
          void scrollBottom()
        },
        onNav(navs) {
          if (!reply.msg) {
            reply.msg = { role: 'ai', content: '' }
            messages.value.push(reply.msg)
          }
          reply.msg.nav = navs
          void scrollBottom()
        },
        onDone(live) {
          liveMode.value = live
        }
      },
      ctrl.signal
    )
    if (reply.msg && !reply.msg.content && reply.msg.nav?.length) {
      reply.msg.content = t('已为您找到可跳转页面：', 'Here are the pages you can open:')
    }
  } catch (e: any) {
    if (reply.msg && !reply.msg.content && !reply.msg.nav?.length) messages.value.pop()
    if (e?.name === 'AbortError') {
      error.value = t('回答超时，请稍后重试', 'Request timed out, please try again')
    } else if (e?.message === 'EMPTY') {
      error.value = t('AI 服务未返回有效回答', 'AI service returned no content')
    } else {
      error.value = t('AI 服务请求失败：', 'AI service failed: ') + (e?.message || '')
    }
  } finally {
    window.clearTimeout(timer)
    ctrl = null
    typing.value = false
    await scrollBottom()
  }
}

function go(nav: AssistantNav) {
  if (nav.path === route.path) {
    open.value = false
    return
  }
  void router.push(nav.path)
  open.value = false
}

function closePanel() {
  open.value = false
}
function trapFocus(event: KeyboardEvent) {
  if (event.key !== 'Tab' || !panelRef.value) return
  const nodes = Array.from(panelRef.value.querySelectorAll<HTMLElement>(
    'button,textarea,input,select,a[href],[tabindex]:not([tabindex="-1"])'))
    .filter((el) => !el.hasAttribute('disabled') && el.offsetParent !== null)
  if (!nodes.length) return
  const first = nodes[0]
  const last = nodes[nodes.length - 1]
  if (event.shiftKey && document.activeElement === first) {
    event.preventDefault()
    last.focus()
  } else if (!event.shiftKey && document.activeElement === last) {
    event.preventDefault()
    first.focus()
  }
}
function onGlobalKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && open.value) {
    event.preventDefault()
    closePanel()
  }
}
watch(open, (value) => {
  nextTick(() => {
    if (value) panelRef.value?.focus()
    else fabRef.value?.focus()
  })
})

onMounted(() => {
  loadHistory()
  window.addEventListener('keydown', onGlobalKeydown)
})
watch(visible, (v) => { if (v) void loadHistory() })

onBeforeUnmount(() => {
  ctrl?.abort()
  window.removeEventListener('keydown', onGlobalKeydown)
})
</script>

<style scoped lang="scss">
.ai-assist { position: fixed; right: 26px; bottom: 26px; z-index: 2200; }
.ai-fab {
  position: relative;
  width: 62px;
  height: 62px;
  padding: 0;
  border: none;
  border-radius: 50%;
  cursor: pointer;
  background: radial-gradient(circle at 30% 20%, #eafff7, #c9f5e3 60%, #9fe8cd);
  box-shadow: 0 10px 28px rgba(0, 116, 88, 0.28), 0 0 0 4px rgba(255, 255, 255, 0.85);
  transition: transform 0.2s ease, box-shadow 0.2s ease;
  img { width: 100%; height: 100%; object-fit: cover; border-radius: 50%; display: block; }
  &:hover { transform: translateY(-2px) scale(1.03); box-shadow: 0 14px 32px rgba(0, 116, 88, 0.34), 0 0 0 4px #fff; }
  &.active { transform: scale(0.92); }
  .ai-fab-ping {
    position: absolute; inset: -6px; border-radius: 50%;
    border: 2px solid rgba(0, 181, 129, 0.55);
    animation: ai-ping 2.4s ease-out infinite; pointer-events: none;
  }
  .ai-fab-tag {
    position: absolute; right: 70px; top: 50%; transform: translateY(-50%);
    white-space: nowrap; font-size: 12px; font-weight: 700; color: #006b52;
    background: #fff; border: 1px solid #bfead9; border-radius: 999px;
    padding: 5px 11px; box-shadow: 0 4px 14px rgba(0, 80, 60, 0.12); pointer-events: none;
  }
}
@keyframes ai-ping {
  0% { transform: scale(0.9); opacity: 0.9; }
  70% { transform: scale(1.35); opacity: 0; }
  100% { transform: scale(1.35); opacity: 0; }
}
.ai-panel {
  position: fixed; right: 26px; bottom: 100px;
  width: 384px; height: min(600px, calc(100vh - 132px));
  display: flex; flex-direction: column; overflow: hidden;
  background: #fff; border: 1px solid #dcebe4; border-radius: 18px;
  box-shadow: 0 22px 60px rgba(4, 43, 34, 0.22);
}
.ai-head {
  display: flex; align-items: center; gap: 10px; padding: 12px 14px;
  background: linear-gradient(120deg, #073c31, #0a5a45 55%, #0a6b57);
  color: #fff;
}
.ai-head-avatar { width: 38px; height: 38px; border-radius: 50%; border: 2px solid rgba(255,255,255,.7); object-fit: cover; }
.ai-head-meta { flex: 1; min-width: 0; }
.ai-head-name { font-size: 14px; font-weight: 700; letter-spacing: .3px; }
.ai-head-sub { display: flex; align-items: center; gap: 5px; font-size: 10.5px; color: #a9e6d1; margin-top: 2px; }
.ai-dot { width: 6px; height: 6px; border-radius: 50%; background: #38e6a8; animation: ai-blink 1.8s ease infinite; }
@keyframes ai-blink { 0%,100% { opacity: 1; } 50% { opacity: .35; } }
.ai-close { border: none; background: rgba(255,255,255,.12); color: #d9fff1; width: 26px; height: 26px; border-radius: 8px; cursor: pointer; font-size: 12px;
  &:hover { background: rgba(255,255,255,.22); } }
.ai-msgs { flex: 1; overflow-y: auto; padding: 14px 12px 8px; background: linear-gradient(180deg, #f6fbf9, #fff 40%); }
.ai-msg { display: flex; gap: 8px; margin-bottom: 12px; align-items: flex-start;
  &.user { justify-content: flex-end; }
  .ai-avatar { width: 28px; height: 28px; border-radius: 50%; object-fit: cover; flex: none; box-shadow: 0 0 0 2px rgba(0,181,129,.16); }
  &.user .ai-bubble { background: linear-gradient(120deg, #00b581, #00c9a7); color: #fff; border-radius: 14px 4px 14px 14px; }
  &.ai .ai-bubble { background: #f0f6f3; color: #17352c; border-radius: 4px 14px 14px 14px; }
}
.ai-body { display: flex; flex-direction: column; gap: 6px; max-width: 82%; }
.ai-bubble { padding: 9px 12px; font-size: 13px; line-height: 1.7; white-space: pre-wrap; word-break: break-word; }
.ai-navs { display: flex; flex-direction: column; gap: 6px; }
.ai-nav {
  display: flex; align-items: center; gap: 7px; width: 100%; text-align: left;
  padding: 8px 10px; border-radius: 10px; cursor: pointer;
  background: #ecfbf4; color: #006b52; border: 1px solid #b9ead7; font-size: 12.5px; font-weight: 600;
  transition: all .18s;
  &:hover { background: #ddf7ec; border-color: #7fd6b8; transform: translateX(2px); }
  .ai-nav-icon { font-weight: 800; color: #00a67a; }
  .ai-nav-text { flex: 1; }
  .ai-nav-arrow { color: #00a67a; }
}
.ai-typing { display: inline-flex; gap: 4px; padding: 13px 14px;
  span { width: 6px; height: 6px; border-radius: 50%; background: #8fbfae; animation: ai-jump 1.2s infinite;
    &:nth-child(2) { animation-delay: .2s; } &:nth-child(3) { animation-delay: .4s; } } }
@keyframes ai-jump { 0%,80%,100% { opacity: .25; transform: translateY(0); } 40% { opacity: 1; transform: translateY(-3px); } }
.ai-error { margin: 4px 2px 10px; padding: 8px 10px; border-radius: 9px; background: #fff2f0; border: 1px solid #ffd6d0; color: #c0392b; font-size: 12px; line-height: 1.6; }
.ai-quick { display: flex; gap: 6px; overflow-x: auto; padding: 8px 12px; border-top: 1px solid #eef4f1; flex: none;
  &::-webkit-scrollbar { display: none; } }
.ai-chip {
  flex: none; padding: 5px 10px; border-radius: 999px; cursor: pointer;
  font-size: 11.5px; color: #0a6b57; background: #f2fbf7; border: 1px solid #cdeee2; white-space: nowrap;
  &:hover:not(:disabled) { background: #e3f8ef; border-color: #8fdcbf; }
  &:disabled { opacity: .5; cursor: default; }
}
.ai-input { display: flex; align-items: flex-end; gap: 8px; padding: 10px 12px 12px; border-top: 1px solid #eef4f1; flex: none;
  textarea {
    flex: 1; resize: none; min-height: 38px; max-height: 96px; padding: 9px 11px;
    border: 1px solid #d6e7df; border-radius: 11px; outline: none; font-size: 13px; line-height: 1.5;
    color: #17352c; background: #fbfefc; font-family: inherit;
    &:focus { border-color: #5ccfa8; box-shadow: 0 0 0 3px rgba(0,181,129,.1); }
    &::placeholder { color: #9bb5ac; }
  }
  .ai-send {
    width: 38px; height: 38px; flex: none; border: none; border-radius: 11px; cursor: pointer;
    color: #fff; background: linear-gradient(135deg, #00b581, #00a9c9);
    display: flex; align-items: center; justify-content: center; font-size: 17px;
    &:disabled { opacity: .45; cursor: default; }
  }
}
.ai-pop-enter-active, .ai-pop-leave-active { transition: opacity .18s ease, transform .18s ease; transform-origin: bottom right; }
.ai-pop-enter-from, .ai-pop-leave-to { opacity: 0; transform: translateY(10px) scale(.97); }
@media (max-width: 640px) {
  .ai-assist { right: 14px; bottom: 16px; }
  .ai-fab { width: 54px; height: 54px; }
  .ai-panel { right: 10px; left: 10px; bottom: 82px; width: auto; height: min(72vh, 560px); }
  .ai-fab-tag { display: none; }
  .ai-close { width: 44px; height: 44px; }
  .ai-send { min-width: 44px; min-height: 44px; }
  .ai-chip { min-height: 44px; }
}
</style>
