import { describe, expect, it } from 'vitest'

const rawPages = {
  ...import.meta.glob('../../views/**/*.vue', { query: '?raw', import: 'default', eager: true }),
  ...import.meta.glob('../../components/**/*.vue', { query: '?raw', import: 'default', eager: true })
} as Record<string, string>

/**
 * ISSUE-7 回归：显式 any 不得继续增长；已类型化的高密度页面保持 0。
 * 当前基线 187（views/components），后续批次只允许继续下降。
 */
describe('explicit any budget', () => {
  it('does not grow beyond the current baseline', () => {
    let count = 0
    for (const source of Object.values(rawPages)) {
      count += (source.match(/: any/g) || []).length
    }
    expect(count).toBeLessThanOrEqual(187)
  })

  it('typed high-density pages stay free of explicit any', () => {
    for (const file of [
      '../../views/gov/verification/index.vue',
      '../../views/enterprise/evidence/index.vue',
      '../../views/admin/dict/index.vue'
    ]) {
      const source = rawPages[file]
      expect(source, `missing ${file}`).toBeTruthy()
      expect(source).not.toContain(': any')
    }
  })
})
