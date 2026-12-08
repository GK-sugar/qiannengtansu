import { describe, expect, it } from 'vitest'
import { APP_ICONS } from '../icons'

const rawFiles = {
  ...import.meta.glob('../menus.ts', { query: '?raw', import: 'default', eager: true }),
  ...import.meta.glob('../../views/**/*.vue', { query: '?raw', import: 'default', eager: true }),
  ...import.meta.glob('../../layout/**/*.vue', { query: '?raw', import: 'default', eager: true }),
  ...import.meta.glob('../../components/**/*.vue', { query: '?raw', import: 'default', eager: true })
} as Record<string, string>

/** el-result 等组件的 icon 是内置状态名，不是 Element Plus 图标组件 */
const RESULT_STATUS_ICONS = new Set(['error', 'success', 'warning', 'info'])

/** ISSUE-84/87 回归：字符串图标未注册会被 Vue 渲染成原生标签（Camera → <camera> 浮层）。 */
describe('icon registry', () => {
  it('registers every icon referenced by string in menus and views', () => {
    const missing: string[] = []
    for (const [file, src] of Object.entries(rawFiles)) {
      const re = /icon:\s*'([A-Za-z]+)'/g
      let match: RegExpExecArray | null
      while ((match = re.exec(src))) {
        if (!APP_ICONS[match[1]]) missing.push(`${file}: ${match[1]}`)
      }
      // StatCard 等组件用静态属性 icon="X" 传图标名，同样必须已注册
      const attrRe = /\bicon="([A-Za-z]+)"/g
      while ((match = attrRe.exec(src))) {
        if (!RESULT_STATUS_ICONS.has(match[1]) && !APP_ICONS[match[1]]) missing.push(`${file}(icon attr): ${match[1]}`)
      }
      const iconMap = src.match(/const iconMap[^=]*=\s*\{([\s\S]*?)\}/)
      if (iconMap) {
        const valueRe = /:\s*'([A-Za-z]+)'/g
        while ((match = valueRe.exec(iconMap[1]))) {
          if (!APP_ICONS[match[1]]) missing.push(`${file}(iconMap): ${match[1]}`)
        }
      }
    }
    expect(missing).toEqual([])
  })

  it('keeps the camera icon registered as a component', () => {
    expect(APP_ICONS.Camera).toBeTruthy()
  })
})
