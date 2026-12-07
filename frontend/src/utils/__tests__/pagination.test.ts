import { describe, expect, it } from 'vitest'
import { readPageChunk } from '../pagination'
import dashboardSource from '../../views/enterprise/dashboard/index.vue?raw'
import calcReportSource from '../../views/enterprise/calc-report/index.vue?raw'
import dataEntrySource from '../../views/enterprise/data-entry/index.vue?raw'

/**
 * 分页契约：前端单页不超过后端 maxLimit(100)，企业端全量聚合走逐页拉取。
 */
describe('pagination regression guards', () => {
  it('reads paged objects and legacy arrays', () => {
    expect(readPageChunk({ records: [1, 2], total: 2 })).toEqual({ rows: [1, 2], total: 2 })
    expect(readPageChunk([1, 2, 3])).toEqual({ rows: [1, 2, 3], total: 3 })
    expect(readPageChunk({})).toEqual({ rows: [], total: null })
  })

  it('enterprise views stop requesting size=200', () => {
    for (const source of [dashboardSource, calcReportSource, dataEntrySource]) {
      expect(source).not.toContain('size: 200')
      expect(source).toContain('fetchAllPages')
    }
  })
})
