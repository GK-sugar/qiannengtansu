import { anyMenuTitle } from '@/config/menus'
import { UI, locale } from '@/utils/i18n'

export interface TitleMeta {
  title?: string
  titleEn?: string
}

/** 页面标题：侧边菜单（含 titleEn）优先，公开页等走路由 meta */
export function pageTitle(path: string, meta: TitleMeta): string {
  const menu = anyMenuTitle(path)
  if (menu) return menu
  return (locale.value === 'en' ? (meta.titleEn || meta.title) : meta.title) || ''
}

/** 浏览器标题 = 页面标题 · 品牌名（品牌名随语言切换） */
export function documentTitleFor(path: string, meta: TitleMeta): string {
  const page = pageTitle(path, meta)
  return (page ? page + ' · ' : '') + UI.brandName()
}
