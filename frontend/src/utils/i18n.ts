import { ref, watch } from 'vue'
import zhCn from 'element-plus/es/locale/lang/zh-cn'
import en from 'element-plus/es/locale/lang/en'

export type Locale = 'zh' | 'en'

const KEY = 'qnct_locale'
const stored = typeof localStorage !== 'undefined' ? localStorage.getItem(KEY) : null
const initial = (stored as Locale) || 'zh'
export const locale = ref<Locale>(initial === 'en' ? 'en' : 'zh')

/** 同步 <html lang>，供读屏与搜索引擎识别当前语言 */
function applyLangTag(l: Locale) {
  if (typeof document !== 'undefined') {
    document.documentElement.lang = l === 'en' ? 'en' : 'zh-CN'
  }
}
applyLangTag(locale.value)

export function setLocale(l: Locale) {
  locale.value = l
  if (typeof localStorage !== 'undefined') localStorage.setItem(KEY, l)
  applyLangTag(l)
}
export function toggleLocale() {
  setLocale(locale.value === 'zh' ? 'en' : 'zh')
}

/** Element Plus locale（响应式传给 app.config.globalProperties.$ELEMENT） */
export const epLocale = ref(locale.value === 'en' ? en : zhCn)
watch(locale, (v) => { epLocale.value = v === 'en' ? en : zhCn })

/** 核心翻译函数：同时传 zh 和 en，根据 locale 返回 */
export function t(zh: string, enStr: string): string {
  return locale.value === 'zh' ? zh : enStr
}

/**
 * 字典翻译：statusDict.ts 里同时存了 zh 和 en，按 locale 取。
 * 如果只有 zh 没有 en（undefined），就 fallback 到 zh。
 */
export function dictT(zh: string | undefined, enStr: string | undefined): string {
  if (locale.value === 'en' && enStr) return enStr
  return zh ?? enStr ?? ''
}

/** 框架级固定文案（顶栏 / 通知 / 空态 / 角色 / 品牌） */
export const UI = {
  brandName: () => t('黔能碳溯', 'Qian-Neng Carbon Trace'),
  brandSub: () => t('GUIZHOU · CARBON TRACE', 'GUIZHOU · CARBON TRACE'),
  roleLabel: {
    enterprise: () => t('企业用户', 'Enterprise'),
    gov: () => t('省厅监管', 'Provincial Regulator'),
    agency: () => t('核查机构', 'Verifier Agency'),
    national: () => t('国家审批', 'National Approver'),
    admin: () => t('超级管理员', 'Super Admin'),
    default: () => t('平台用户', 'Platform User')
  },
  now: () => t('此刻', 'Now'),
  notify: () => t('站内通知', 'Notifications'),
  markAllRead: () => t('全部已读', 'Mark all read'),
  noNotify: () => t('暂无通知', 'No notifications'),
  profile: () => t('个人信息', 'Profile'),
  logout: () => t('退出登录', 'Sign out'),
  langLabel: () => t('中 / EN', 'EN / 中'),
  langTitle: () => t('Switch to English', '切换为中文'),
  dropdownProfile: () => t('个人信息', 'Profile'),
  dropdownLogout: () => t('退出登录', 'Sign out'),
}
