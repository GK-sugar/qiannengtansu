import { afterEach, describe, expect, it } from 'vitest'
import { localizeBackendText } from '../backendI18n'
import { setLocale } from '../i18n'

describe('backend text localization', () => {
  afterEach(() => setLocale('zh'))

  it('keeps Chinese text in Chinese mode', () => {
    expect(localizeBackendText('全国碳市场配额清缴截止')).toBe('全国碳市场配额清缴截止')
  })

  it('translates known carbon-account templates in English mode', () => {
    setLocale('en')
    expect(localizeBackendText('全国碳市场配额清缴截止'))
      .toBe('National ETS allowance settlement deadline')
    expect(localizeBackendText('本年度存在履约缺口 120 tCO₂e，按参考价 90 元/t 需购入配额约 1.08 万元'))
      .toContain('Compliance gap of 120 tCO₂e')
    expect(localizeBackendText('账户盈余 50 tCO₂e，可结转下一年度使用，暂无清缴压力'))
      .toContain('Account surplus 50 tCO₂e')
  })

  it('returns unknown backend text unchanged', () => {
    setLocale('en')
    expect(localizeBackendText('some unknown text')).toBe('some unknown text')
  })
})
