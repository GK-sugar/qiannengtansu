import { describe, expect, it } from 'vitest'
import robots from '../../../public/robots.txt?raw'
import nginxHttp from '../../../../deploy/nginx.conf?raw'
import nginxSsl from '../../../../deploy/nginx.ssl.conf?raw'
import verifyVue from '../../views/verify/index.vue?raw'
import calcVue from '../../views/enterprise/calc-report/index.vue?raw'

describe('ISSUE-08 可访问性与 SEO 回归', () => {
  it('robots.txt 是真实爬虫文件，不依赖 SPA 回退', () => {
    expect(robots).toContain('User-agent: *')
    expect(robots).toContain('Disallow: /api/')
  })

  it('Nginx 对 robots.txt/sitemap.xml 缺失时返回 404，而非 index.html', () => {
    for (const nginx of [nginxHttp, nginxSsl]) {
      expect(nginx).toContain('location = /robots.txt { try_files $uri =404; }')
      expect(nginx).toContain('location = /sitemap.xml { try_files $uri =404; }')
    }
  })

  it('公开验真页 SVG/二维码具备可访问文本', () => {
    expect(verifyVue).toContain('role="img"')
    expect(verifyVue).toContain(':aria-label=')
    expect(verifyVue).toMatch(/<img[^>]*:alt=/)
    expect(verifyVue).not.toContain('color: #6686a3')
    expect(verifyVue).not.toContain('color: #64748b')
  })
})

describe('ISSUE-06 英文模式残留回归', () => {
  it('核算页统计卡后缀随语言切换，ECharts 监听 locale 重绘', () => {
    expect(calcVue).toContain("t(' 条', ' records')")
    expect(calcVue).not.toContain('suffix=" 条"')
    expect(calcVue).toContain('watch(locale')
  })
})
