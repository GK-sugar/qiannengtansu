import { afterEach, describe, expect, it, vi } from 'vitest'
import request from '../request'
import { autoLabel, dictLabel, loadDictsFromBackend, statusTagType } from '../statusDict'
import { setLocale } from '../i18n'

vi.mock('../request', () => ({ default: { get: vi.fn() } }))

describe('statusDict', () => {
  afterEach(() => setLocale('zh'))

  it('maps known enum codes and keeps unknown codes readable', () => {
    expect(dictLabel('RECTIFY_STATUS', 'PENDING')).toBe('待整改')
    expect(dictLabel('RECTIFY_STATUS', 'UNKNOWN_CODE')).toBe('UNKNOWN_CODE')
    expect(dictLabel('RECTIFY_STATUS', null)).toBe('—')
  })

  it('autoLabel resolves codes across groups', () => {
    expect(autoLabel('PENDING_PROVINCE')).toBe('待省级初审')
  })

  it('returns English labels in English mode', () => {
    setLocale('en')
    expect(dictLabel('RECTIFY_STATUS', 'PENDING')).toBe('Pending rectification')
    expect(dictLabel('RISK_LEVEL', 'HIGH')).toBe('High risk')
    expect(dictLabel('TRANSPORT_MODE', 'RAIL')).toBe('Rail')
    expect(autoLabel('PENDING_PROVINCE')).toBe('Pending provincial review')
    expect(dictLabel('APPLY_STATUS', 'GOV_REJECTED')).toBe('Provincial rejected')
    expect(dictLabel('APPLY_STATUS', 'AGENCY_REJECTED')).toBe('Agency rejected')
    expect(dictLabel('MODULE', 'PASSPORT')).toBe('Passport')
    expect(dictLabel('SCAN_RESULT', 'DISCREPANCY')).toBe('Discrepancy')
  })

  it('statusTagType returns a valid Element Plus tag type', () => {
    const allowed = ['success', 'warning', 'danger', 'info', 'primary']
    expect(allowed).toContain(statusTagType('RECTIFY_STATUS', 'COMPLETED'))
  })

  it('loads dynamic dicts through the authenticated request instance exactly once', async () => {
    const get = request.get as unknown as ReturnType<typeof vi.fn>
    get.mockReset()
    get.mockResolvedValue({
      code: 0,
      data: [{ dictCode: 'DEMO_GROUP', itemValue: 'DYNAMIC', itemLabel: '动态标签' }]
    })

    const [a, b] = await Promise.all([loadDictsFromBackend(), loadDictsFromBackend()])

    // ISSUE-68 回归：必须走 @/utils/request（自动携带 JWT），且并发调用只发一次
    expect(get).toHaveBeenCalledTimes(1)
    expect(get).toHaveBeenCalledWith('/v1/admin/dict/allItems')
    expect(a).toBe(1)
    expect(b).toBe(1)
    expect(dictLabel('DEMO_GROUP', 'DYNAMIC')).toBe('动态标签')
  })

  it('keeps hardcoded dict on failure without throwing', async () => {
    const get = request.get as unknown as ReturnType<typeof vi.fn>
    get.mockReset()
    get.mockRejectedValue(new Error('401 Unauthorized'))

    await expect(loadDictsFromBackend()).resolves.toBe(0)
    expect(dictLabel('RECTIFY_STATUS', 'PENDING')).toBe('待整改')
  })
})
