/**
 * Lighthouse 可访问性验收脚本（issue #67）
 *
 * 用法（需先启动隔离环境的前后端）：
 *   cd frontend
 *   A11Y_BASE_URL=http://127.0.0.1:5175 A11Y_OUT_DIR=../docs/a11y npm run a11y:lighthouse
 *
 * 依赖本机 Chrome/Edge：默认取 A11Y_CHROME_PATH，其次 Chrome、Edge 常见路径。
 * 脚本会用演示账号通过后端登录接口获取 token 写入 localStorage，再对关键页面跑 Lighthouse
 * accessibility；逐页输出 JSON + HTML 报告，任一页 < 0.95 时退出码为 1。
 */
import fs from 'node:fs'
import path from 'node:path'
import { execSync } from 'node:child_process'
import puppeteer from 'puppeteer-core'
import { startFlow } from 'lighthouse'

const COMMIT = process.env.A11Y_COMMIT || (() => {
  try {
    return execSync('git rev-parse --short HEAD', { encoding: 'utf8' }).trim()
  } catch {
    return 'unknown'
  }
})()

const BASE = process.env.A11Y_BASE_URL || 'http://127.0.0.1:5175'
const OUT_DIR = path.resolve(process.env.A11Y_OUT_DIR || '../docs/a11y')
const THRESHOLD = Number(process.env.A11Y_THRESHOLD || 0.95)
const CHROME_PATH = process.env.A11Y_CHROME_PATH || firstExisting([
  'C:/Program Files/Google/Chrome/Application/chrome.exe',
  'C:/Program Files (x86)/Microsoft/Edge/Application/msedge.exe',
  'C:/Program Files/Microsoft/Edge/Application/msedge.exe'
])

function firstExisting(candidates) {
  for (const file of candidates) {
    if (file && fs.existsSync(file)) return file
  }
  throw new Error('未找到 Chrome/Edge，请通过 A11Y_CHROME_PATH 指定可执行文件')
}

const ACCOUNTS = {
  enterprise: { username: process.env.A11Y_ENT_USER || 'enterprise', password: process.env.A11Y_ENT_PASS || 'ent888' },
  gov: { username: process.env.A11Y_GOV_USER || 'gov', password: process.env.A11Y_GOV_PASS || 'gov888' }
}

const PAGES = [
  { name: 'login', path: '/login', role: null },
  { name: 'enterprise-dashboard', path: '/enterprise/dashboard', role: 'enterprise' },
  { name: 'enterprise-calc-report', path: '/enterprise/calc-report', role: 'enterprise' },
  { name: 'enterprise-passport', path: '/enterprise/passport', role: 'enterprise' },
  { name: 'gov-dashboard', path: '/gov/dashboard', role: 'gov' },
  { name: 'gov-big-screen', path: '/gov/big-screen', role: 'gov' }
]
if (process.env.A11Y_VERIFY_URL) {
  PAGES.push({ name: 'public-verify', path: process.env.A11Y_VERIFY_URL, role: null })
}

function ensureOutDir() {
  fs.mkdirSync(OUT_DIR, { recursive: true })
}

async function login(page, role) {
  const account = ACCOUNTS[role]
  await page.goto(`${BASE}/login`, { waitUntil: 'domcontentloaded' })
  const result = await page.evaluate(async ({ username, password }) => {
    const resp = await fetch('/api/v1/auth/login', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ username, password })
    })
    return resp.json()
  }, account)
  if (result?.code !== 0 || !result?.data?.token) {
    throw new Error(`登录失败：${role} ${result?.msg || ''}`)
  }
  await page.evaluate((token) => localStorage.setItem('qnct_token', token), result.data.token)
}

async function runPage(browser, pageDef) {
  const page = await browser.newPage()
  if (pageDef.role) {
    await login(page, pageDef.role)
  } else {
    await page.goto(`${BASE}/login`, { waitUntil: 'domcontentloaded' })
    await page.evaluate(() => localStorage.removeItem('qnct_token'))
    // 先离开目标 URL，避免 Lighthouse 导航与当前文档相同导致 ERR_ABORTED
    await page.goto('about:blank')
  }
  const url = `${BASE}${pageDef.path}`
  const flow = await startFlow(page, {
    name: pageDef.name,
    flags: {
      onlyCategories: ['accessibility'],
      formFactor: 'desktop',
      screenEmulation: { disabled: true },
      disableStorageReset: true,
      maxWaitForLoad: 45000
    }
  })
  await flow.navigate(url, { name: pageDef.name })
  const result = await flow.createFlowResult()
  const lhr = result.steps[0]?.lhr
  const score = lhr?.categories?.accessibility?.score ?? null
  const failed = (lhr?.categories?.accessibility?.auditRefs || [])
    .map((ref) => lhr.audits[ref.id])
    .filter((audit) => audit && audit.score !== null && audit.score < 1)
    .map((audit) => ({ id: audit.id, title: audit.title, score: audit.score }))
  const html = await flow.generateReport()
  fs.writeFileSync(path.join(OUT_DIR, `${pageDef.name}.report.html`), html, 'utf8')
  fs.writeFileSync(path.join(OUT_DIR, `${pageDef.name}.lhr.json`), JSON.stringify(lhr, null, 2), 'utf8')
  await page.close()
  return { name: pageDef.name, url, formFactor: 'desktop', score, failed }
}

async function main() {
  ensureOutDir()
  const browser = await puppeteer.launch({
    executablePath: CHROME_PATH,
    headless: 'new',
    args: ['--no-sandbox', '--disable-dev-shm-usage']
  })
  const summary = []
  try {
    for (const pageDef of PAGES) {
      process.stdout.write(`[a11y] ${pageDef.name} ... `)
      const row = await runPage(browser, pageDef)
      summary.push(row)
      console.log(row.score == null ? 'NO SCORE' : `${(row.score * 100).toFixed(0)} (${row.failed.length} failing audits)`)
    }
  } finally {
    await browser.close()
  }

  const lines = [
    '# Lighthouse Accessibility 报告',
    '',
    `- 生成时间：${new Date().toISOString()}`,
    `- 代码版本：${COMMIT}`,
    `- 目标：${BASE}`,
    `- 阈值：${THRESHOLD}`,
    '',
    '| 页面 | 分数 | 未满分审计 |',
    '| --- | --- | --- |',
    ...summary.map((row) => `| ${row.name} | ${row.score == null ? '—' : (row.score * 100).toFixed(0)} | ${row.failed.map((f) => f.id).join(', ') || '—'} |`)
  ]
  fs.writeFileSync(path.join(OUT_DIR, 'summary.md'), lines.join('\n'), 'utf8')

  const below = summary.filter((row) => row.score == null || row.score < THRESHOLD)
  if (below.length) {
    console.error(`\n[a11y] 未达标页面：${below.map((row) => row.name).join(', ')}`)
    for (const row of below) {
      if (row.failed.length) console.error(` - ${row.name}: ${row.failed.map((f) => f.id).join(', ')}`)
    }
    process.exitCode = 1
  } else {
    console.log(`\n[a11y] 全部页面 ≥ ${THRESHOLD}`)
  }
}

main().catch((error) => {
  console.error('[a11y] 执行失败：', error)
  process.exit(1)
})
