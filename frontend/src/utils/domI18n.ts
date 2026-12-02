import { locale } from './i18n'
import { PAGE_ZH_EN } from '@/i18n/page-zh-en'

const ATTRS = ['placeholder', 'title', 'aria-label', 'alt']
const SKIP_TAGS = new Set(['SCRIPT', 'STYLE', 'NOSCRIPT', 'TEXTAREA', 'CODE', 'PRE'])
const textOriginals = new WeakMap<Text, string>()
const attrOriginals = new WeakMap<Element, Record<string, string>>()
const prefixKeys = Object.keys(PAGE_ZH_EN)
  .filter((k) => k.endsWith('：'))
  .sort((a, b) => b.length - a.length)

/** 动态文案前缀（计数、年份、姓名问候等） */
const PREFIX_RULES: Array<[string, string]> = [
  ['你好，', 'Hello, '],
  ['｜ 最近核算期 ', ' | Latest period '],
  ['全部（', 'All ('],
  ['免费配额 ', 'Free allocation '],
  ['豁免线 ', 'Exemption threshold '],
  ['有效护照 ', 'Valid passports '],
  ['流程在途 ', 'In progress '],
  ['已退回 ', 'Returned '],
  ['签发：', 'Issuer: '],
  ['标准：', 'Standard: '],
  ['因子：', 'Factor: '],
  ['AAA 级 · 预授信 ', 'AAA · Credit line '],
  ['待签发核查报告（', 'Verification reports pending issuance ('],
  ['已签发证书（', 'Issued certificates ('],
  ['待初审清单（', 'Pending preliminary review (']
]
const SUFFIX_RULES: Array<[string, string]> = [
  [' · 今天也是减碳的一天', ' · another low-carbon day'],
  [' 本', ' passports'],
  [' 分', ' pts']
]
const REGEX_RULES: Array<[RegExp, (m: RegExpMatchArray) => string]> = [
  [/^(\d{4}) 年$/, (m) => m[1]],
  [/^(\d{4})年$/, (m) => m[1]],
  [/^已逾期 (\d+) 天$/, (m) => `Overdue by ${m[1]} days`],
  [/^还剩 (\d+) 天$/, (m) => `${m[1]} days left`],
  [/^([\d,]+) 万$/, (m) => `¥${Number(m[1].replace(/,/g, '')) * 10000}`.replace(/\B(?=(\d{3})+(?!\d))/g, ',')]
]

/** 精确匹配优先；提示类文案（以中文冒号结尾）支持前缀匹配，保留动态后缀 */
export function translateZh(text: string): string | null {
  const key = text.trim()
  if (!key) return null
  const exact = PAGE_ZH_EN[key]
  if (exact !== undefined) return exact
  for (const [prefix, en] of PREFIX_RULES) {
    if (key.startsWith(prefix)) return en + key.slice(prefix.length)
  }
  for (const [suffix, en] of SUFFIX_RULES) {
    if (key.endsWith(suffix)) return key.slice(0, -suffix.length) + en
  }
  for (const [pattern, render] of REGEX_RULES) {
    const m = key.match(pattern)
    if (m) return render(m)
  }
  for (const k of prefixKeys) {
    if (key.startsWith(k)) return PAGE_ZH_EN[k] + key.slice(k.length)
  }
  return null
}

function translateTextNode(node: Text) {
  const raw = node.nodeValue ?? ''
  if (locale.value !== 'en') {
    const orig = textOriginals.get(node)
    if (orig !== undefined && raw !== orig) node.nodeValue = orig
    return
  }
  if (raw === '') return
  const en = translateZh(raw)
  // 英文模式下未命中：保持现状（已翻译过的节点会再次进入这里，不能还原，否则与 MutationObserver 形成死循环）
  if (en === null) return
  if (!textOriginals.has(node)) textOriginals.set(node, raw)
  const lead = raw.match(/^\s*/)?.[0] ?? ''
  const trail = raw.match(/\s*$/)?.[0] ?? ''
  const next = lead + en + trail
  if (node.nodeValue !== next) node.nodeValue = next
}

function translateAttributes(el: Element) {
  let store = attrOriginals.get(el)
  if (locale.value !== 'en') {
    if (store) {
      for (const [attr, value] of Object.entries(store)) el.setAttribute(attr, value)
      attrOriginals.delete(el)
    }
    return
  }
  if (!store) {
    store = {}
    attrOriginals.set(el, store)
  }
  for (const attr of ATTRS) {
    const value = el.getAttribute(attr)
    if (!value) continue
    const en = translateZh(value)
    if (en === null) continue
    if (!(attr in store)) store[attr] = value
    el.setAttribute(attr, en)
  }
}

function walk(root: Node) {
  if (root.nodeType === Node.TEXT_NODE) {
    translateTextNode(root as Text)
    return
  }
  if (root.nodeType !== Node.ELEMENT_NODE) return
  const el = root as Element
  if (SKIP_TAGS.has(el.tagName)) return
  translateAttributes(el)
  for (const child of Array.from(el.childNodes)) walk(child)
}

/** 对当前文档应用/还原翻译（zh 时还原原文） */
export function applyDomI18n(root: HTMLElement = document.body) {
  walk(root)
}

let installed = false

/** 监听后续渲染（路由切换、组件更新产生的新文本节点） */
export function installDomI18n() {
  if (installed || typeof document === 'undefined') return
  installed = true
  const observer = new MutationObserver((mutations) => {
    if (locale.value !== 'en') return
    for (const m of mutations) {
      if (m.type === 'characterData' && m.target.nodeType === Node.TEXT_NODE) {
        translateTextNode(m.target as Text)
      } else {
        m.addedNodes.forEach((n) => walk(n))
      }
    }
  })
  observer.observe(document.body, { childList: true, subtree: true, characterData: true })
}
