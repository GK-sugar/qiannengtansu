import { afterEach, describe, expect, it } from 'vitest'
import { autoLabel, dictLabel, statusTagType } from '../statusDict'
import { setLocale } from '../i18n'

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
})
