import { afterEach, describe, expect, it } from 'vitest'
import { FORMULAS, formulaHint, formulaMap } from '../formulas'
import { setLocale } from '../i18n'

describe('formulas', () => {
  afterEach(() => setLocale('zh'))

  it('defines F1-F13 with unique codes', () => {
    const codes = FORMULAS.map((f) => f.code)
    expect(codes).toEqual(expect.arrayContaining(['F1', 'F6', 'F10', 'F13']))
    expect(new Set(codes).size).toBe(codes.length)
  })

  it('formulaHint resolves known codes and falls back to input', () => {
    expect(formulaHint('F10')).toContain('哈希链')
    expect(formulaHint('f6')).toContain('F6')
    expect(formulaHint('F99')).toBe('F99')
    expect(formulaMap['F1'].expr).toContain('AD')
  })

  it('formulaHint switches to the English name', () => {
    setLocale('en')
    expect(formulaHint('F10')).toContain('Hash-chain Tamper Proof')
    expect(formulaHint('F10')).not.toContain('哈希链')
  })
})
