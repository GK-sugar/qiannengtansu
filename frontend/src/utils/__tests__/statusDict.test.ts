import { describe, expect, it } from 'vitest'
import { autoLabel, dictLabel, statusTagType } from '../statusDict'

describe('statusDict', () => {
  it('maps known enum codes and keeps unknown codes readable', () => {
    expect(dictLabel('RECTIFY_STATUS', 'PENDING')).toBe('待整改')
    expect(dictLabel('RECTIFY_STATUS', 'UNKNOWN_CODE')).toBe('UNKNOWN_CODE')
    expect(dictLabel('RECTIFY_STATUS', null)).toBe('—')
  })

  it('autoLabel resolves codes across groups', () => {
    expect(autoLabel('PENDING_PROVINCE')).toBe('待省级初审')
  })

  it('statusTagType returns a valid Element Plus tag type', () => {
    const allowed = ['success', 'warning', 'danger', 'info', 'primary']
    expect(allowed).toContain(statusTagType('RECTIFY_STATUS', 'COMPLETED'))
  })
})
