import { describe, expect, it } from 'vitest'
import layoutSource from '../../layout/MainLayout.vue?raw'
import aiSource from '../../components/AiAssistant.vue?raw'
import bigScreenSource from '../../views/gov/big-screen/index.vue?raw'

/**
 * ISSUE-32 回归：移动端大屏可横向滚动、菜单点击收起、触控目标 ≥44px、AI 支持 Escape/focus trap。
 */
describe('mobile accessibility guards', () => {
  it('big screen scales to the viewport via proportional zoom', () => {
    expect(bigScreenSource).toContain('big-screen-inner')
    expect(bigScreenSource).toContain('width: 1920px')
    expect(bigScreenSource).toContain('Math.max(0.3')
    expect(bigScreenSource).toContain('overflow: hidden')
  })

  it('mobile menu closes after navigation and touch targets are 44px', () => {
    expect(layoutSource).toContain('closeAsideOnMobile')
    expect(layoutSource).toContain('window.innerWidth <= 768')
    expect(layoutSource).toContain('min-height: 44px')
  })

  it('AI panel supports Escape close and focus trap', () => {
    expect(aiSource).toContain("event.key === 'Escape'")
    expect(aiSource).toContain('trapFocus')
    expect(aiSource).toContain('aria-modal="true"')
    expect(aiSource).toContain('min-height: 44px')
  })
})
