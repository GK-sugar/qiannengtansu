import { ref } from 'vue'

export type Locale = 'zh' | 'en'

const KEY = 'qnct_locale'
const initial = (localStorage.getItem(KEY) as Locale) || 'zh'
export const locale = ref<Locale>(initial === 'en' ? 'en' : 'zh')

export function setLocale(l: Locale) {
  locale.value = l
  localStorage.setItem(KEY, l)
}
export function toggleLocale() {
  setLocale(locale.value === 'zh' ? 'en' : 'zh')
}

/** 轻量文案：中文 / English 二选一 */
export function t(zh: string, en: string): string {
  return locale.value === 'zh' ? zh : en
}

/** 框架级固定文案（顶栏 / 通知 / 空态） */
export const UI = {
  now: () => t('此刻', 'Now'),
  notify: () => t('站内通知', 'Notifications'),
  markAllRead: () => t('全部已读', 'Mark all read'),
  noNotify: () => t('暂无通知', 'No notifications'),
  demoData: () => t('演示数据', 'Demo data'),
  production: () => t('生产环境', 'Production'),
  profile: () => t('个人信息', 'Profile'),
  logout: () => t('退出登录', 'Sign out')
}
