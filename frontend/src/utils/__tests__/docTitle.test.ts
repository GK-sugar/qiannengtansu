import { afterEach, describe, expect, it } from 'vitest'
import { setLocale } from '@/utils/i18n'
import { documentTitleFor } from '@/utils/docTitle'

describe('documentTitleFor', () => {
  afterEach(() => setLocale('zh'))

  it('中文菜单页使用中文标题与品牌', () => {
    expect(documentTitleFor('/enterprise/calc-report', {})).toBe('碳排核算与报告 · 黔能碳溯')
  })

  it('英文菜单页使用 titleEn，品牌同步英文', () => {
    setLocale('en')
    expect(documentTitleFor('/enterprise/calc-report', {})).toBe('Calculation & Report · Qian-Neng Carbon Trace')
  })

  it('英文公开页优先 meta.titleEn，且不重复拼接品牌', () => {
    setLocale('en')
    expect(documentTitleFor('/verify/abc', {
      title: '碳足迹护照 · 验真',
      titleEn: 'Carbon Footprint Passport · Verification'
    })).toBe('Carbon Footprint Passport · Verification · Qian-Neng Carbon Trace')
  })
})
