import { describe, expect, it } from 'vitest'
import { translateZh } from '../domI18n'

const rawVue = {
  ...import.meta.glob('../../views/**/*.vue', { query: '?raw', import: 'default', eager: true }),
  ...import.meta.glob('../../components/**/*.vue', { query: '?raw', import: 'default', eager: true })
} as Record<string, string>

/**
 * ISSUE-04 回归：模板中的静态中文必须走 t('中文','English') 或已收录进 DOM 词典，
 * 防止后续新增页面/按钮又把中文直接写进模板。
 */
describe('template i18n coverage', () => {
  it('all static Chinese template text and attributes are translatable', () => {
    const misses: string[] = []

    for (const [file, src] of Object.entries(rawVue)) {
      const tmpl = src.match(/<template>([\s\S]*?)<\/template>/)?.[1] ?? ''
      const report = (value: string, kind: string, index: number) => {
        const text = value.replace(/\s+/g, ' ').trim()
        if (!/[\u4e00-\u9fa5]/.test(text)) return
        if (text.includes('{{') || text.includes('t(') || text.includes('$')) return
        if (translateZh(text) !== null) return
        const line = tmpl.slice(0, index).split('\n').length
        misses.push(`${file}:${line} [${kind}] ${text.slice(0, 80)}`)
      }

      let match: RegExpExecArray | null
      const textRe = />([^<>{}]+)</g
      while ((match = textRe.exec(tmpl))) report(match[1], 'text', match.index)
      const attrRe = /(placeholder|title|aria-label|alt)="([^"]+)"/g
      while ((match = attrRe.exec(tmpl))) report(match[2], match[1], match.index)
    }

    expect(misses).toEqual([])
  })
})
