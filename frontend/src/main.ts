import { createApp } from 'vue'
import { createPinia } from 'pinia'
import { ElLoading } from 'element-plus'
import {
  ArrowDown, Back, Bell, Calendar, CaretBottom, CaretTop, ChatDotRound, Check, Checked,
  CircleCheck, CircleCheckFilled, CircleCloseFilled, Clock, Close, CopyDocument, Cpu, DataBoard,
  Document, Download, Expand, Fold, FullScreen, HomeFilled, InfoFilled, Loading, Lock, MagicStick,
  Medal, MoreFilled, Plus, Promotion, QuestionFilled, Refresh, Right, Search, Upload,
  UploadFilled, User, Warning
} from '@element-plus/icons-vue'
// 组件样式由 ElementPlusResolver 按需注入；服务式 API 的样式需显式引入
import 'element-plus/es/components/message/style/css'
import 'element-plus/es/components/message-box/style/css'
import 'element-plus/es/components/loading/style/css'
import App from './App.vue'
import router from './router'
import './styles/index.scss'
import { dictLabel, autoLabel, statusTagType, loadDictsFromBackend } from './utils/statusDict'
import { locale } from './utils/i18n'
import { useAuthStore } from './stores/auth'
import { applyDomI18n, installDomI18n } from './utils/domI18n'
import { watch } from 'vue'

const app = createApp(App)

app.use(createPinia())
app.use(router)
app.use(ElLoading)
// Element Plus 组件由 unplugin-vue-components 按需解析；语言切换由 App.vue 的 <el-config-provider> 负责

// ========== 全局字典工具（2026-12-02：统一前端英文枚举→中文 label）==========
// 模板里直接用：{{ $dict('REGISTER_STATUS', row.status) }}  或  {{ $auto(row.status) }}
// script setup 里用：import { dictLabel } from '@/utils/statusDict'
app.config.globalProperties.$dict = dictLabel
app.config.globalProperties.$auto = autoLabel
app.config.globalProperties.$tag = statusTagType
type DictInject = {
  $dict: typeof dictLabel
  $auto: typeof autoLabel
  $tag: typeof statusTagType
}
declare module 'vue' {
  interface ComponentCustomProperties extends DictInject {}
}

// 全局注册 Element Plus 图标（模板中直接 <el-icon><HomeFilled/></el-icon> 使用）
const icons = {
  ArrowDown, Back, Bell, Calendar, CaretBottom, CaretTop, ChatDotRound, Check, Checked,
  CircleCheck, CircleCheckFilled, CircleCloseFilled, Clock, Close, CopyDocument, Cpu, DataBoard,
  Document, Download, Expand, Fold, FullScreen, HomeFilled, InfoFilled, Loading, Lock, MagicStick,
  Medal, MoreFilled, Plus, Promotion, QuestionFilled, Refresh, Right, Search, Upload,
  UploadFilled, User, Warning
}
for (const [key, component] of Object.entries(icons)) {
  app.component(key, component)
}

// ========== 全局错误处理 ==========
// Vue 组件渲染 / 生命周期 / setup 中的未捕获异常
app.config.errorHandler = (err: unknown, instance, info) => {
  // 从 $options 获取组件名（兼容 Vue 3 defineComponent 与 <script setup>）
  const comp = (instance as any)?.$options?.name
    || (instance as any)?.type?.__name
    || '<anonymous>'
  console.error(`[Vue Error] ${comp} @ ${info}:`, err)
  if (import.meta.env.PROD) {
    // 预留：上报到后端监控接口
  }
}

// 组件内 onErrorCaptured 兜底（可选，已在全局 handler 覆盖）
app.config.warnHandler = (msg, _instance, trace) => {
  console.warn(`[Vue Warn] ${msg as string}\n${trace}`)
}

// 路由守卫：未处理的路由异常（如 beforeEach 中 throw）
router.onError((err) => {
  console.error('[Router Error]', err)
  // 避免用户卡死在空白页
  router.push('/').catch(() => {})
})

// Promise 全局兜底：未 catch 的异步异常
if (typeof window !== 'undefined') {
  window.addEventListener('unhandledrejection', (event) => {
    const reason = event.reason
    // 忽略被动的 AbortError（如 AI 对话超时）和用户主动取消
    if (reason?.name === 'AbortError') return
    console.error('[Unhandled Promise Rejection]', reason)
    if (import.meta.env.PROD) {
      // 预留：上报到后端监控接口
    }
  })
}

app.mount('#app')

// 页面正文运行时翻译：监听新渲染节点 + 语言切换时重扫（切回中文自动还原）
installDomI18n()
applyDomI18n()
watch(locale, () => { window.setTimeout(() => applyDomI18n(), 0) })
router.afterEach(() => { window.setTimeout(() => applyDomI18n(), 0) })
// 多 tab 会话同步：任一标签页退出/切换账号，其他页立即跟随
window.addEventListener('storage', (event) => {
  if (event.key !== 'qnct_token' && event.key !== 'qnct_user') return
  const auth = useAuthStore()
  auth.syncFromStorage()
  if (!auth.isLoggedIn) router.push('/login').catch(() => {})
})

// 已登录状态下启动时同步一次后端字典（管理端改字典后刷新页面即可生效）
if (localStorage.getItem('qnct_token')) {
  void loadDictsFromBackend()
}
