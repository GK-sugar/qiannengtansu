import { locale } from './i18n'

/** 后端动态中文文案的英文展示（仅覆盖已知模板；未知文本原样返回）。 */
const EXACT: Record<string, string> = {
  '全国碳市场扩围：钢铁/水泥/铝冶炼 2025 年纳入；配额清缴截止 12 月 31 日，CCER 抵消上限 5%':
    'National ETS expansion: steel/cement/aluminum included from 2025; allowance settlement deadline is Dec 31; CCER offset cap is 5%',
  '全国碳市场配额清缴截止': 'National ETS allowance settlement deadline'
}

export function localizeBackendText(text?: string | null): string {
  if (!text) return ''
  if (locale.value !== 'en') return text
  const trimmed = text.trim()
  if (EXACT[trimmed]) return EXACT[trimmed]
  return trimmed
    .replace(/^本年度存在履约缺口 ([\d.]+) tCO₂e，按参考价 ([\d.]+) 元\/t 需购入配额约 ([\d.]+) 万元$/,
      'Compliance gap of $1 tCO₂e this year; at ¥$2/t, purchase about ¥$3 (10k CNY) of allowances')
    .replace(/^CCER 抵消已用 ([\d.]+) \/ 上限 ([\d.]+) tCO₂e（实际排放的 5%）(.*)$/,
      'CCER offset used $1 / cap $2 tCO₂e (5% of actual emissions)$3')
    .replace('，剩余抵消空间可继续登记 CCER', '; remaining offset room can be registered')
    .replace('，抵消空间已用满，缺口需以配额清缴', '; offset cap reached, settle the gap with allowances')
    .replace(/^建议参考「能效对标」模块的单位产品能耗限额启动节能技改，从源头压降排放后再评估缺口$/,
      'Use the Energy Benchmark module to start efficiency retrofits and reduce emissions before re-assessing the gap')
    .replace(/^排放超出配额 ([\d.]+) tCO₂e，但已登记 CCER ([\d.]+) tCO₂e 可覆盖缺口，暂无需购入配额$/,
      'Emissions exceed allowances by $1 tCO₂e, but $2 tCO₂e CCER covers the gap; no allowance purchase needed')
    .replace(/^账户盈余 ([\d.]+) tCO₂e，可结转下一年度使用，暂无清缴压力$/,
      'Account surplus $1 tCO₂e can be carried forward; no settlement pressure')
    .replace(/^距配额清缴截止（(.+)）还有 (\d+) 天，请提前安排购入与清缴$/,
      '$2 days until the allowance settlement deadline ($1); arrange purchase and settlement early')
}
