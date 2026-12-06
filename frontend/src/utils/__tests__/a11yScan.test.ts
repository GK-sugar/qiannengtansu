import { describe, expect, it } from 'vitest'

const rawVue = {
  ...import.meta.glob('../../views/**/*.vue', { query: '?raw', import: 'default', eager: true }),
  ...import.meta.glob('../../components/**/*.vue', { query: '?raw', import: 'default', eager: true })
} as Record<string, string>

/**
 * ISSUE-5 回归：图片必须有 alt/动态 alt，纯图标按钮必须有可访问名称。
 */
describe('template accessibility coverage', () => {
  it('images have alt and icon-only buttons have aria-label', () => {
    const misses: string[] = []

    for (const [file, src] of Object.entries(rawVue)) {
      const tmpl = src.match(/<template>([\s\S]*?)<\/template>/)?.[1] ?? ''
      const lineOf = (index: number) => tmpl.slice(0, index).split('\n').length

      const imgRe = /<img\b([^>]*)>/g
      let match: RegExpExecArray | null
      while ((match = imgRe.exec(tmpl))) {
        if (!/\balt\s*=/.test(match[1])) {
          misses.push(`${file}:${lineOf(match.index)} img missing alt`)
        }
      }

      const btnRe = /<el-button\b([^>]*)>([\s\S]*?)<\/el-button>/g
      while ((match = btnRe.exec(tmpl))) {
        const attrs = match[1]
        const inner = match[2]
        if (!inner.includes('<el-icon')) continue
        const text = inner.replace(/<[^>]+>/g, '').replace(/&nbsp;/g, ' ').trim()
        if (text || /\baria-label\s*=/.test(attrs)) continue
        misses.push(`${file}:${lineOf(match.index)} icon-only button missing aria-label`)
      }
    }

    expect(misses).toEqual([])
  })
})
