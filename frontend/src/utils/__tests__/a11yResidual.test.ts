import { describe, expect, it } from 'vitest'
import layoutSource from '../../layout/MainLayout.vue?raw'
import checkinSource from '../../views/checkin/index.vue?raw'
import aiSource from '../../components/AiAssistant.vue?raw'
import bigScreenSource from '../../views/gov/big-screen/index.vue?raw'
import mainSource from '../../main.ts?raw'
import iconsSource from '../../config/icons.ts?raw'
import { readFileSync } from 'node:fs'
import { resolve } from 'node:path'

const stylesSource = readFileSync(resolve(process.cwd(), 'src/styles/index.scss'), 'utf-8')

/**
 * ISSUE-43 回归：菜单/链接/打卡键盘可操作、图表替代、对比度与 AI Escape。
 */
describe('accessibility residual guards', () => {
  it('sidebar menu items are keyboard reachable', () => {
    expect(layoutSource).toContain('role="link" tabindex="0"')
    expect(layoutSource).toContain('@keydown.enter.prevent="onClickMenu')
  })

  it('check-in photo input can be triggered by keyboard', () => {
    expect(checkinSource).toContain('ref="fileInput"')
    expect(checkinSource).toContain('fileInput.value?.click()')
    expect(checkinSource).toContain('tabindex="0"')
  })

  it('charts expose accessible names and AI supports Escape', () => {
    expect(bigScreenSource).toContain('role="img"')
    expect(bigScreenSource).toContain("t('贵州省碳排放地图'")
    expect(aiSource).toContain("event.key === 'Escape'")
    expect(aiSource).toContain('trapFocus')
  })

  it('muted text color meets contrast target', () => {
    expect(stylesSource).toContain('--qn-text-3: #5b6b80')
    expect(stylesSource).not.toContain('--qn-text-3: #93a1b5')
  })

  it('sidebar collapse control is a labeled, keyboard-focusable button', () => {
    expect(layoutSource).toMatch(/<button[^>]*class="collapse-btn"[\s\S]*?aria-label=/)
    expect(layoutSource).toContain("t('折叠侧边栏'")
    expect(layoutSource).toContain(':focus-visible')
  })

  it('collapse and KPI trend icons are globally registered', () => {
    for (const icon of ['CaretBottom', 'CaretTop', 'Expand', 'Fold']) {
      expect(iconsSource).toContain(icon)
    }
    expect(mainSource).toContain('Object.entries(APP_ICONS)')
  })
})
