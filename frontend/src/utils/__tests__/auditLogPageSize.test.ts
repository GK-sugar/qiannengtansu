import { describe, expect, it } from 'vitest'

const rawViews = import.meta.glob('../../views/admin/**/*.vue', {
  query: '?raw',
  import: 'default',
  eager: true
}) as Record<string, string>

/**
 * ISSUE-70 回归：后端 AuditCenterController 限制 size<=100，
 * 前端固定请求 200 的页面会整页 400，必须同步为 100。
 */
describe('admin audit log page size', () => {
  it('no admin view requests a hardcoded page size above the backend limit', () => {
    const offenders = Object.entries(rawViews)
      .filter(([, src]) => src.includes('/v1/admin/audit-center/logs'))
      .filter(([, src]) => /size:\s*200\b/.test(src))
      .map(([file]) => file)
    expect(offenders).toEqual([])
  })

  it('dashboard and monitor request size=100', () => {
    expect(rawViews['../../views/admin/dashboard/index.vue']).toContain('size: 100')
    expect(rawViews['../../views/admin/monitor/index.vue']).toContain('size: 100')
  })
})
