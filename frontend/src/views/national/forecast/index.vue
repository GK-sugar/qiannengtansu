<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('宏观预测驾驶舱', 'Macro Forecast Dashboard') }}</div>
      <div class="sub">{{ t('全国碳排放历史、情景预测、行业结构与省域总量均从后端接口读取，数据源为 CEADs（1997–2022）', 'National emissions history, scenario forecast, industry structure and provincial totals are read from backend APIs. Data source: CEADs (1997–2022)') }}</div>
    </div>

    <el-alert v-if="macroError" class="error-alert" :title="t('全国宏观预测加载失败', 'Failed to load national macro forecast')" type="error" show-icon :closable="false" />
    <el-alert v-if="regionalError" class="error-alert" :title="t('省域排放强度加载失败', 'Failed to load provincial emissions intensity')" type="error" show-icon :closable="false" />

    <div v-if="macroLoaded" class="stat-grid">
      <StatCard
        v-if="peakValue !== null"
        :label="t('全国排放峰值', 'National Emissions Peak')"
        :value="peakValue ?? 0"
        icon="DataLine"
        tint="#ff5f56"
        :suffix="t(' 亿吨', ' Gt')"
        :extra="t('峰值年份', 'Peak Year') + ' ' + (macro.peakYear || peakYear || '—')"
        :decimals="2"
        :animated="false"
      />
      <StatCard
        v-if="targetValue !== null"
        :label="t('2030 目标值', '2030 Target')"
        :value="targetValue ?? 0"
        icon="Aim"
        tint="#00b581"
        :suffix="t(' 亿吨', ' Gt')"
        :extra="macro.target2030"
        :decimals="2"
        :animated="false"
      />
      <StatCard
        v-if="annualDecline !== null"
        :label="t('基准情景年均变化', 'Annual Change (Baseline)')"
        :value="annualDecline ?? 0"
        icon="TrendCharts"
        tint="#00d1ff"
        suffix=" %"
        :extra="macro.forecastYears.length ? macro.forecastYears[0] + '–' + macro.forecastYears[macro.forecastYears.length - 1] : '—'"
        :decimals="1"
        :animated="false"
      />
      <StatCard
        v-if="cumulativeReduction !== null"
        :label="t('峰值后累计变化', 'Cumulative Change After Peak')"
        :value="cumulativeReduction ?? 0"
        icon="Medal"
        tint="#ffb020"
        :suffix="t(' 亿吨', ' Gt')"
        :extra="t('峰值至最近历史年度', 'Peak to Latest History Year')"
        :decimals="2"
        :animated="false"
      />
    </div>

    <div class="grid-2">
      <div class="page-card chart-card">
        <div class="page-card-title">
          <h3>{{ t('全国排放总览与情景预测', 'National Emissions Overview & Scenario Forecast') }}</h3>
          <el-tag v-if="macro.model" size="small" effect="plain" round type="info">{{ macro.model }}</el-tag>
        </div>
        <div ref="lineRef" class="chart-box-tall"></div>
        <el-empty v-if="!macro.history.length" class="chart-empty" :description="t('暂无真实宏观排放数据', 'No real macro emissions data')" :image-size="70" />
      </div>
      <div class="page-card chart-card">
        <div class="page-card-title"><h3>{{ t('行业排放结构', 'Industry Emissions Structure') }}</h3></div>
        <div ref="pieRef" class="chart-box-tall"></div>
        <el-empty v-if="!sectors.names.length" class="chart-empty" :description="t('暂无真实行业结构数据', 'No real industry structure data')" :image-size="70" />
      </div>
    </div>

    <div class="grid-2">
      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('省域排放总量排行（前 10）', 'Provincial Emissions Ranking (Top 10)') }}</h3><span v-if="regionalUpdatedAt" class="dim">{{ regionalUpdatedAt }}</span></div>
        <el-table :data="regions" size="small" :empty-text="t('暂无省域排放数据', 'No provincial emissions data')">
          <el-table-column prop="name" :label="t('省份', 'Province')" width="130" />
          <el-table-column prop="total" :label="t('总量（亿吨）', 'Total (Gt)')" width="130" />
          <el-table-column :label="t('同比', 'YoY')" width="110">
            <template #default="{ row }"><span :class="['trend-' + row.dir]">{{ row.trend }}</span></template>
          </el-table-column>
        </el-table>
      </div>
      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('达峰研判结论', 'Peak Assessment Conclusion') }}</h3></div>
        <div v-if="conclusions.length" class="concl-list">
          <div v-for="(item, index) in conclusions" :key="index" class="concl-item">
            <el-icon class="c-dot" :size="18"><Checked /></el-icon>
            <span>{{ item }}</span>
          </div>
        </div>
        <el-empty v-else :description="t('暂无后端研判结论', 'No backend assessment conclusions')" :image-size="70" />
        <div v-if="macroLoaded" class="peak-card">
          <div class="pk-label">{{ t('峰值年份', 'Peak Year') }}</div>
          <div class="pk-big">{{ macro.peakYear || peakYear || '—' }}<small> {{ t('年', ' yr') }}</small></div>
          <div class="pk-row"><span>{{ t('峰值排放', 'Peak Emissions') }}</span><b>{{ macro.peakValue || '—' }}</b></div>
          <div class="pk-row"><span>2030 {{ t('目标', 'Target') }}</span><b>{{ macro.target2030 || '—' }}</b></div>
        </div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import * as echarts from 'echarts'
import { Checked } from '@element-plus/icons-vue'
import request, { unwrapData } from '@/utils/request'
import StatCard from '@/components/StatCard.vue'
import { locale, t } from '@/utils/i18n'

interface MacroData {
  years: string[]
  history: number[]
  forecastYears: string[]
  baseline: number[]
  policy: number[]
  upper: number[]
  lower: number[]
  unit?: string
  model?: string
  peakYear?: string
  peakValue?: string
  target2030?: string
}

interface MacroResponse extends MacroData {
  sectors?: { names?: unknown; values?: unknown }
  conclusion?: unknown[]
}

interface Region {
  name: string
  total: string
  trend: string
  dir: string
}

const lineRef = ref<HTMLDivElement>()
const pieRef = ref<HTMLDivElement>()
let lineChart: echarts.ECharts | null = null
let pieChart: echarts.ECharts | null = null

const macro = reactive<MacroData>({
  years: [],
  history: [],
  forecastYears: [],
  baseline: [],
  policy: [],
  upper: [],
  lower: []
})
const sectors = reactive<{ names: string[]; values: number[] }>({ names: [], values: [] })
const regions = ref<Region[]>([])
const conclusions = ref<string[]>([])
const macroLoaded = ref(false)
const regionalUpdatedAt = ref('')
const macroError = ref(false)
const regionalError = ref(false)

const peakValue = computed(() => macro.history.length ? Math.max(...macro.history) : null)
const peakYear = computed(() => {
  if (!macro.history.length) return ''
  const index = macro.history.indexOf(peakValue.value!)
  return macro.years[index] || ''
})
const targetValue = computed(() => {
  const matched = String(macro.target2030 || '').match(/(\d+(?:\.\d+)?)\s*亿吨/)
  return matched ? Number(matched[1]) : null
})
const annualDecline = computed(() => {
  if (macro.baseline.length < 2 || macro.baseline[0] <= 0) return null
  const ratio = macro.baseline[macro.baseline.length - 1] / macro.baseline[0]
  const change = (Math.pow(ratio, 1 / (macro.baseline.length - 1)) - 1) * 100
  return Number(change.toFixed(1))
})
const cumulativeReduction = computed(() => {
  if (peakValue.value === null || !macro.history.length) return null
  return Number((peakValue.value - macro.history[macro.history.length - 1]).toFixed(2))
})

function numberArray(value: unknown) {
  return Array.isArray(value) ? value.map(Number).filter(Number.isFinite) : []
}

function stringArray(value: unknown) {
  return Array.isArray(value) ? value.map(String) : []
}

function renderLine() {
  if (!lineChart) return
  const allYears = [...macro.years, ...macro.forecastYears]
  const allBaseline = [...macro.history.map(() => null), ...macro.baseline]
  const allPolicy = [...Array(macro.history.length).fill(null), ...macro.policy]
  lineChart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { top: 0, textStyle: { color: '#93a1b5' } },
    grid: { left: 10, right: 40, top: 34, bottom: 8, containLabel: true },
    xAxis: { type: 'category', data: allYears, axisLabel: { color: '#93a1b5' } },
    yAxis: { type: 'value', name: t(macro.unit || '亿吨 CO2e', '100M t CO2e'), nameTextStyle: { color: '#93a1b5' }, splitLine: { lineStyle: { color: '#eef2f7' } }, axisLabel: { color: '#93a1b5' } },
    series: macro.history.length ? [
      { name: t('历史实际', 'Actual History'), type: 'line', smooth: true, data: macro.history, itemStyle: { color: '#00b581' }, areaStyle: { color: 'rgba(0,181,129,0.10)' } },
      { name: t('基准情景', 'Baseline Scenario'), type: 'line', smooth: true, data: allBaseline, itemStyle: { color: '#00d1ff' }, lineStyle: { type: 'dashed' } },
      { name: t('政策情景', 'Policy Scenario'), type: 'line', smooth: true, data: allPolicy, itemStyle: { color: '#ffb020' }, lineStyle: { type: 'dashed' } }
    ] : []
  }, true)
}

function renderPie() {
  if (!pieChart) return
  pieChart.setOption({
    tooltip: { trigger: 'item', formatter: '{b}: {c}%' },
    legend: { bottom: 0, textStyle: { color: '#93a1b5' } },
    series: sectors.names.length ? [{
      type: 'pie',
      radius: ['42%', '68%'],
      center: ['50%', '44%'],
      data: sectors.names.map((name, index) => ({ name, value: sectors.values[index] ?? 0 })),
      label: { color: '#5b6b82' },
      itemStyle: { borderRadius: 6, borderColor: '#fff', borderWidth: 2 }
    }] : []
  }, true)
}

async function loadMacro() {
  macroError.value = false
  try {
    const data = unwrapData<MacroResponse>(await request.get('/v1/national/forecast/macro'))
    if (!data) throw new Error(t('宏观预测响应为空', 'Macro forecast response is empty'))
    Object.assign(macro, {
      years: stringArray(data.years),
      history: numberArray(data.history),
      forecastYears: stringArray(data.forecastYears),
      baseline: numberArray(data.baseline),
      policy: numberArray(data.policy),
      upper: numberArray(data.upper),
      lower: numberArray(data.lower),
      unit: data.unit || '',
      model: data.model || '',
      peakYear: data.peakYear || '',
      peakValue: data.peakValue || '',
      target2030: data.target2030 || ''
    })
    sectors.names = stringArray(data.sectors?.names)
    sectors.values = numberArray(data.sectors?.values)
    conclusions.value = Array.isArray(data.conclusion) ? data.conclusion.map(String) : []
    macroLoaded.value = true
    renderLine()
    renderPie()
  } catch {
    Object.assign(macro, { years: [], history: [], forecastYears: [], baseline: [], policy: [], upper: [], lower: [] })
    sectors.names = []
    sectors.values = []
    conclusions.value = []
    macroLoaded.value = false
    macroError.value = true
    renderLine()
    renderPie()
  }
}

async function loadRegional() {
  regionalError.value = false
  try {
    const data = unwrapData<{ rows?: Region[]; updatedAt?: string }>(await request.get('/v1/national/forecast/regional'))
    if (!data || !Array.isArray(data.rows)) throw new Error(t('省域预测响应格式不正确', 'Provincial forecast response format is incorrect'))
    regions.value = data.rows
    regionalUpdatedAt.value = data.updatedAt ? String(data.updatedAt) : ''
  } catch {
    regions.value = []
    regionalUpdatedAt.value = ''
    regionalError.value = true
  }
}

const resize = () => { lineChart?.resize(); pieChart?.resize() }

watch(locale, () => { renderLine(); renderPie() })

onMounted(async () => {
  await nextTick()
  lineChart = echarts.init(lineRef.value!)
  pieChart = echarts.init(pieRef.value!)
  renderLine()
  renderPie()
  window.addEventListener('resize', resize)
  await Promise.all([loadMacro(), loadRegional()])
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  lineChart?.dispose()
  pieChart?.dispose()
})
</script>

<style scoped lang="scss">
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; margin-bottom: 16px; }
.grid-2 { display: grid; grid-template-columns: 3fr 2fr; gap: 16px; margin-bottom: 16px; }
.chart-card { position: relative; }
.chart-box-tall { height: 340px; }
.chart-empty { position: absolute; inset: 54px 0 0; display: grid; place-items: center; pointer-events: none; }
.green { color: var(--qn-primary); }
.trend-down { color: #00b581; font-weight: 600; }
.trend-up { color: #ff5f56; font-weight: 600; }
.concl-list { display: flex; flex-direction: column; gap: 14px; }
.concl-item { display: flex; align-items: flex-start; gap: 10px; font-size: 13.5px; color: var(--qn-text); line-height: 1.6;
  .c-dot { color: #00b581; margin-top: 2px; } }
.peak-card { margin-top: 18px; padding: 18px; border-radius: 14px; background: linear-gradient(135deg, rgba(0, 181, 129, 0.08), rgba(0, 209, 255, 0.06)); border: 1px solid rgba(0, 181, 129, 0.2);
  .pk-label { font-size: 12px; color: var(--qn-text-3); letter-spacing: 2px; }
  .pk-big { font-size: 40px; font-weight: 800; color: var(--qn-primary); margin: 4px 0 10px;
    small { font-size: 14px; color: var(--qn-text-2); } }
  .pk-row { display: flex; justify-content: space-between; font-size: 13px; padding: 6px 0; border-top: 1px dashed rgba(0, 181, 129, 0.2);
    span { color: var(--qn-text-2); } b { color: var(--qn-text); text-align: right; } } }
.dim { font-size: 11.5px; color: var(--qn-text-3); }
.error-alert { margin-bottom: 14px; }
@media (max-width: 1100px) { .stat-grid { grid-template-columns: 1fr 1fr; } .grid-2 { grid-template-columns: 1fr; } }
</style>
