import { describe, expect, it } from 'vitest'
import { translateZh } from '../domI18n'

describe('page i18n dictionary', () => {
  it('translates exact UI labels', () => {
    expect(translateZh('保存')).toBe('Save')
    expect(translateZh('待终审清单')).toBe('Final review queue')
    expect(translateZh('范围二')).toBe('Scope 2')
    expect(translateZh('待省级初审')).toBe('Pending provincial review')
    expect(translateZh('已签收')).toBe('Delivered')
    expect(translateZh('高风险')).toBe('High risk')
  })

  it('keeps dynamic suffix after a colon prefix', () => {
    const result = translateZh('保存失败：网络错误')
    expect(result).toContain('Save failed: ')
    expect(result).toContain('网络错误')
  })

  it('returns null for unknown text', () => {
    expect(translateZh('完全不存在的中文文案')).toBeNull()
  })

  it('handles dynamic counters, years and units', () => {
    expect(translateZh('2026 年')).toBe('2026')
    expect(translateZh('待初审清单（40 家）')).toContain('Pending preliminary review (')
    expect(translateZh('全部（3）')).toContain('All (')
    expect(translateZh('3,000 万')).toContain('¥')
  })
})
