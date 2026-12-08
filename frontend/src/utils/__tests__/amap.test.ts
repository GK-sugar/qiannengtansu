import { describe, expect, it } from 'vitest'
import { amapJsapiEnabled } from '../amap'

describe('amapJsapiEnabled', () => {
  it('stays disabled by default even when a key exists', () => {
    expect(amapJsapiEnabled('demo-key')).toBe(false)
    expect(amapJsapiEnabled('demo-key', undefined)).toBe(false)
    expect(amapJsapiEnabled('demo-key', 'false')).toBe(false)
    expect(amapJsapiEnabled('demo-key', '1')).toBe(false)
  })

  it('requires a non-blank key', () => {
    expect(amapJsapiEnabled('', 'true')).toBe(false)
    expect(amapJsapiEnabled('   ', 'true')).toBe(false)
    expect(amapJsapiEnabled(undefined, 'true')).toBe(false)
  })

  it('enables only with key and explicit true flag', () => {
    expect(amapJsapiEnabled('demo-key', 'true')).toBe(true)
  })
})
