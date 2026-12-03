<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('跨国互认监控', 'International Mutual Recognition Monitor') }}</div>
      <div class="sub">{{ t('海外扫码查验记录从后端回流；趋势与国家分布直接根据真实扫描明细聚合，不生成本地随机曲线', 'Overseas scan records are pulled from backend. Trends and country distribution are aggregated from real scan details, no local random curves.') }}</div>
    </div>

    <el-alert v-if="summaryError" class="error-alert" :title="t('互认汇总加载失败', 'Failed to load mutual recognition summary')" type="error" show-icon :closable="false" />
    <el-alert v-if="scansError" class="error-alert" :title="t('海外扫描明细加载失败', 'Failed to load overseas scan details')" type="error" show-icon :closable="false" />

    <div v-if="summaryLoaded" class="stat-grid">
      <StatCard :label="t('海外查验总数', 'Total Overseas Verifications')" :value="summary.total" icon="Connection" tint="#00b581" :suffix="t(' 次', ' times')" :extra="t('后端汇总', 'Backend Summary')" :animated="false" />
      <StatCard :label="t('覆盖国家 / 地区', 'Covered Countries / Regions')" :value="summary.countries" icon="Position" tint="#00d1ff" :suffix="t(' 个', ' count')" :extra="t('扫描明细去重', 'Scan details deduplicated')" :animated="false" />
      <StatCard :label="t('异常告警', 'Discrepancy Alerts')" :value="summary.discrepancy" icon="Warning" tint="#ff5f56" :suffix="t(' 次', ' times')" extra="DISCREPANCY" :animated="false" />
      <StatCard :label="t('互认通过率', 'Mutual Recognition Pass Rate')" :value="healthValue" icon="Medal" tint="#ffb020" suffix=" %" :extra="t('后端健康度', 'Backend Health')" :decimals="2" :animated="false" />
    </div>
    <el-empty v-else-if="!summaryLoading && summaryError" :description="t('暂无真实互认汇总', 'No real mutual recognition summary')" />

    <div class="grid-2">
      <div class="page-card chart-card">
        <div class="page-card-title"><h3>{{ t('逐日查验趋势（扫描明细聚合）', 'Daily Verification Trend (Scan Detail Aggregation)') }}</h3></div>
        <div ref="trendRef" class="chart-box"></div>
        <el-empty v-if="!trendData.days.length" class="chart-empty" :description="t('暂无真实查验趋势', 'No real verification trend')" :image-size="70" />
      </div>
      <div class="page-card chart-card">
        <div class="page-card-title"><h3>{{ t('查验来源国家 TOP5', 'Top 5 Source Countries') }}</h3></div>
        <div ref="countryRef" class="chart-box"></div>
        <el-empty v-if="!countryData.names.length" class="chart-empty" :description="t('暂无真实国家分布', 'No real country distribution')" :image-size="70" />
      </div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('海外扫描明细', 'Overseas Scan Details') }}</h3>
        <el-button size="small" plain :loading="scansLoading" @click="refresh">{{ t('刷新', 'Refresh') }}</el-button>
      </div>
      <el-table :data="scans" size="small" v-loading="scansLoading" :empty-text="t('暂无海外扫描记录', 'No overseas scan records')">
        <el-table-column prop="passportNo" :label="t('护照编号', 'Passport No.')" width="180">
          <template #default="{ row }"><b class="mono">{{ row.passportNo || '—' }}</b></template>
        </el-table-column>
        <el-table-column :label="t('查验地点', 'Verification Location')" min-width="180">
          <template #default="{ row }">{{ row.country || '—' }} · {{ row.city || '—' }}</template>
        </el-table-column>
        <el-table-column prop="ip" :label="t('来源 IP', 'Source IP')" width="140">
          <template #default="{ row }"><span class="mono dim">{{ row.ip || '—' }}</span></template>
        </el-table-column>
        <el-table-column :label="t('验真结果', 'Verification Result')" width="140">
          <template #default="{ row }">
            <el-tag :type="row.verifyResult === 'VERIFIED' ? 'success' : row.verifyResult === 'DISCREPANCY' ? 'danger' : 'info'" size="small" round effect="dark">
              {{ row.verifyResult || t('未知', 'Unknown') }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="scanTime" :label="t('扫码时间', 'Scan Time')" width="170" />
        <el-table-column :label="t('处置状态', 'Disposal Status')" width="120" fixed="right">
          <template #default="{ row }">
            <el-tag v-if="row.verifyResult === 'DISCREPANCY'" type="danger" size="small" round>{{ t('待人工核查', 'Awaiting Manual Review') }}</el-tag>
            <span v-else-if="row.verifyResult === 'VERIFIED'" class="dim">{{ t('已互认', 'Recognized') }}</span>
            <span v-else class="dim">{{ t('待确认', 'Pending') }}</span>
          </template>
        </el-table-column>
      </el-table>
      <div class="table-note">{{ t('后端暂未提供异常扫描核查处置接口，页面不展示「一键启动核查」的模拟成功提示。', 'Backend does not provide discrepancy scan review API. No simulated "one-click review" success prompt on page.') }}</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import request, { unwrapData } from '@/utils/request'
import StatCard from '@/components/StatCard.vue'
import { t } from '@/utils/i18n'

interface Scan {
  passportNo?: string
  country?: string
  city?: string
  ip?: string
  verifyResult?: string
  scanTime?: string
}

interface Summary {
  total: number
  countries: number
  discrepancy: number
  health: string
}

const summary = ref<Summary>({ total: 0, countries: 0, discrepancy: 0, health: '' })
const summaryLoaded = ref(false)
const summaryLoading = ref(false)
const summaryError = ref(false)
const scans = ref<Scan[]>([])
const scansLoading = ref(false)
const scansError = ref(false)

const trendRef = ref<HTMLDivElement>()
const countryRef = ref<HTMLDivElement>()
let trendChart: echarts.ECharts | null = null
let countryChart: echarts.ECharts | null = null

const healthValue = computed(() => {
  const parsed = Number.parseFloat(summary.value.health)
  return Number.isFinite(parsed) ? parsed : 0
})

const trendData = computed(() => {
  const grouped = new Map<string, { total: number; discrepancy: number }>()
  for (const row of scans.value) {
    const day = String(row.scanTime || '').slice(0, 10)
    if (!/^\d{4}-\d{2}-\d{2}$/.test(day)) continue
    const item = grouped.get(day) || { total: 0, discrepancy: 0 }
    item.total += 1
    if (row.verifyResult === 'DISCREPANCY') item.discrepancy += 1
    grouped.set(day, item)
  }
  const rows = [...grouped.entries()].sort(([a], [b]) => a.localeCompare(b))
  return {
    days: rows.map(([day]) => day),
    total: rows.map(([, item]) => item.total),
    discrepancy: rows.map(([, item]) => item.discrepancy)
  }
})

const countryData = computed(() => {
  const grouped = new Map<string, number>()
  for (const row of scans.value) {
    const country = row.country || t('未知', 'Unknown')
    grouped.set(country, (grouped.get(country) || 0) + 1)
  }
  const rows = [...grouped.entries()].sort((a, b) => b[1] - a[1]).slice(0, 5)
  return { names: rows.map(([name]) => name), values: rows.map(([, value]) => value) }
})

function renderTrend() {
  if (!trendChart) return
  trendChart.setOption({
    tooltip: { trigger: 'axis' },
    legend: { top: 0, right: 0, textStyle: { color: '#93a1b5' } },
    grid: { left: 10, right: 10, top: 32, bottom: 6, containLabel: true },
    xAxis: { type: 'category', data: trendData.value.days, axisLabel: { color: '#93a1b5' } },
    yAxis: { type: 'value', minInterval: 1, splitLine: { lineStyle: { color: '#eef2f7' } }, axisLabel: { color: '#93a1b5' } },
    series: trendData.value.days.length ? [
      { name: t('查验总数', 'Total Verifications'), type: 'line', smooth: true, data: trendData.value.total, itemStyle: { color: '#00b581' }, areaStyle: { color: 'rgba(0,181,129,0.12)' } },
      { name: t('异常令牌', 'Discrepancy'), type: 'bar', barWidth: 10, data: trendData.value.discrepancy, itemStyle: { color: '#ff5f56', borderRadius: [4, 4, 0, 0] } }
    ] : []
  }, true)
}

function renderCountries() {
  if (!countryChart) return
  countryChart.setOption({
    tooltip: { trigger: 'axis' },
    grid: { left: 10, right: 16, top: 16, bottom: 6, containLabel: true },
    xAxis: { type: 'value', minInterval: 1, splitLine: { lineStyle: { color: '#eef2f7' } }, axisLabel: { color: '#93a1b5' } },
    yAxis: { type: 'category', data: [...countryData.value.names].reverse(), axisLabel: { color: '#93a1b5' } },
    series: countryData.value.names.length ? [{
      type: 'bar',
      barWidth: 14,
      data: [...countryData.value.values].reverse(),
      itemStyle: { color: '#00d1ff', borderRadius: [0, 5, 5, 0] },
      label: { show: true, position: 'right', color: '#00d1ff' }
    }] : []
  }, true)
}

async function loadSummary() {
  summaryLoading.value = true
  summaryError.value = false
  try {
    const data = unwrapData<Summary>(await request.get('/v1/national/monitor/summary'))
    if (!data) throw new Error(t('互认汇总响应为空', 'Mutual recognition summary response is empty'))
    summary.value = {
      total: Number(data.total) || 0,
      countries: Number(data.countries) || 0,
      discrepancy: Number(data.discrepancy) || 0,
      health: String(data.health || '')
    }
    summaryLoaded.value = true
  } catch {
    summary.value = { total: 0, countries: 0, discrepancy: 0, health: '' }
    summaryLoaded.value = false
    summaryError.value = true
  } finally {
    summaryLoading.value = false
  }
}

async function loadScans() {
  scansLoading.value = true
  scansError.value = false
  try {
    const data = unwrapData<Scan[]>(await request.get('/v1/national/monitor/scans'))
    if (!Array.isArray(data)) throw new Error(t('扫描明细响应格式不正确', 'Scan details response format is incorrect'))
    scans.value = data
    renderTrend()
    renderCountries()
  } catch {
    scans.value = []
    scansError.value = true
    renderTrend()
    renderCountries()
  } finally {
    scansLoading.value = false
  }
}

async function refresh() {
  await Promise.all([loadSummary(), loadScans()])
}

const resize = () => { trendChart?.resize(); countryChart?.resize() }

onMounted(async () => {
  await nextTick()
  trendChart = echarts.init(trendRef.value!)
  countryChart = echarts.init(countryRef.value!)
  renderTrend()
  renderCountries()
  window.addEventListener('resize', resize)
  await refresh()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  trendChart?.dispose()
  countryChart?.dispose()
})
</script>

<style scoped lang="scss">
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; margin-bottom: 16px; }
.grid-2 { display: grid; grid-template-columns: 3fr 2fr; gap: 16px; margin-bottom: 16px; }
.chart-card { position: relative; }
.chart-box { height: 260px; }
.chart-empty { position: absolute; inset: 52px 0 0; display: grid; place-items: center; pointer-events: none; }
.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12.5px; }
.dim { color: var(--qn-text-3); font-size: 12px; }
.table-note { margin-top: 10px; font-size: 11.5px; color: var(--qn-text-3); }
.error-alert { margin-bottom: 14px; }
@media (max-width: 1100px) { .stat-grid { grid-template-columns: 1fr 1fr; } .grid-2 { grid-template-columns: 1fr; } }
</style>
