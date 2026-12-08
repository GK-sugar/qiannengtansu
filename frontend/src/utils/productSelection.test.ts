import { describe, expect, it } from 'vitest'
import { pickProductWithActivity } from './productSelection'

describe('pickProductWithActivity', () => {
  it('keeps the current product when it has activity data', () => {
    expect(pickProductWithActivity([{ productId: 2001 }, { productId: 2002 }], 2002)).toBe(2002)
  })

  it('falls back to a product that has data for the period', () => {
    expect(pickProductWithActivity([{ productId: '2001' }, { productId: 2001 }], 2002)).toBe(2001)
  })

  it('returns null when activities carry no product id', () => {
    expect(pickProductWithActivity([{ productId: null }, {}], 2002)).toBeNull()
  })

  it('ignores invalid product ids', () => {
    expect(pickProductWithActivity([{ productId: 0 }, { productId: 'x' }, { productId: 2003 }], null)).toBe(2003)
  })
})
