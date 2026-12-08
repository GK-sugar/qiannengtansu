<template>
  <div class="big-screen">
    <div ref="screenRef" class="big-screen-inner">
    <canvas ref="bgRef" class="bg-canvas"></canvas>
    <div class="panel-tl"></div><div class="panel-tr"></div><div class="panel-bl"></div><div class="panel-br"></div>

    <header class="bs-head">
      <div class="head-side left">
        <span class="hl-line"></span>
        <span class="hl-text">{{ t('碳数据 · 双轨合规治理', 'Carbon · Dual-track Compliance') }}</span>
      </div>
      <div class="head-title">
        <div class="ht-main">{{ t('贵州省重点产业碳排放态势感知大屏', 'Guizhou Key Industry Carbon Emission Big Screen') }}</div>
        <div class="ht-sub">CARBON EMISSION SITUATION AWARENESS · GUIZHOU PROVINCE</div>
      </div>
      <div class="head-side right">
        <div class="bs-clock">
          <div class="bc-date"><span class="bc-live"></span>{{ dateText }}</div>
          <div class="bc-time">{{ timeText }}</div>
        </div>
        <span class="hl-line r"></span>
        <el-button size="small" text class="exit-btn" @click="exitScreen">
          <el-icon><Close /></el-icon>{{ t('退出大屏', 'Exit Big Screen') }}
        </el-button>
      </div>
    </header>

    <div v-if="errorText" class="data-error">{{ errorText }}</div>

    <div class="bs-body">
      <div class="col left">
        <div class="panel">
          <div class="panel-title"><span class="pt-bar"></span>{{ t('全省排放总量', 'Total Provincial Emissions') }}</div>
          <div class="total-block">
            <div class="tb-main"><span class="num-roll big-num">{{ formatNumber(summary?.totalEmission) }}</span><span class="tb-unit">tCO₂e</span></div>
            <div class="tb-sub">{{ t('同比', 'YoY') }} {{ formatSigned(summary?.yearOnYear) }} ｜ {{ t('数据覆盖率', 'Coverage') }} {{ summary?.covered ?? '—' }}</div>
          </div>
          <div class="mini-grid">
            <div class="mini"><div class="m-num">{{ formatNumber(summary?.enterprises) }}</div><div class="m-label">{{ t('纳入监测企业', 'Enterprises Monitored') }}</div></div>
            <div class="mini"><div class="m-num cyan">{{ formatNumber(summary?.pendingReviews) }}</div><div class="m-label">{{ t('待初审核算', 'Pending Reviews') }}</div></div>
            <div class="mini"><div class="m-num warn">{{ formatNumber(summary?.highAlerts) }}</div><div class="m-label">{{ t('高等级预警', 'High Alerts') }}</div></div>
          </div>
        </div>

        <div class="panel tall">
          <div class="panel-title"><span class="pt-bar"></span>{{ t('重点行业排放排行', 'Top Industries') }}（tCO₂e）</div>
          <div v-if="industryRank.length" class="rank-list">
            <div v-for="(row, index) in industryRank" :key="row.name" class="rank-item">
              <span class="rank-no" :class="'no' + index">{{ index + 1 }}</span>
              <span class="rank-name">{{ row.name }}</span>
              <div class="rank-bar"><div class="rank-fill" :style="{ width: row.pct + '%' }"></div></div>
              <span class="rank-val">{{ formatNumber(row.value) }}</span>
            </div>
          </div>
          <div v-else class="bs-empty">{{ t('暂无行业排放数据', 'No industry data') }}</div>
        </div>

        <div class="panel">
          <div class="panel-title"><span class="pt-bar"></span>{{ t('主要排放源构成', 'Emission Sources') }}</div>
          <div v-if="industryRank.length" ref="pieRef" class="bs-chart" role="img" :aria-label="t('行业排放占比', 'Industry Emission Share')"></div>
          <div v-else class="bs-empty">{{ t('暂无排放源构成数据', 'No source data') }}</div>
        </div>
      </div>

      <div class="col center" @mouseleave="hideSpot">
        <div class="map-stage">
          <div ref="mapRef" class="map-panel" role="img" :aria-label="t('贵州省碳排放地图', 'Guizhou Carbon Emission Map')"></div>
          <div class="map-fog" :class="{ on: !!spotCity }"></div>
          <div ref="spotRef" class="map-spot" :class="{ on: !!spotCity }" role="img" :aria-label="t('市州定位', 'City Location')"></div>
          <transition name="spot-in">
            <div v-if="spotCity" class="spot-card">
              <div class="sc-head">
                <span class="sc-name">{{ shortOf(spotCity.name) }}</span>
                <span class="sc-full">{{ spotCity.name }}</span>
              </div>
              <div class="sc-grid">
                <div class="sc-cell"><span>{{ t('碳排放量', 'Emissions') }}</span><b>{{ formatNumber(spotCity.emission ?? spotCity.value) }}</b><i>tCO₂e</i></div>
                <div class="sc-cell"><span>{{ t('占全省', 'of Province') }}</span><b>{{ spotShare === '—' ? '—' : spotShare + '%' }}</b></div>
                <div class="sc-cell"><span>{{ t('在册企业', 'Registered') }}</span><b>{{ formatNumber(spotCity.enterprises) }}</b><i v-if="spotCity.enterprises !== undefined">{{ t('家', '') }}</i></div>
                <div class="sc-cell"><span>{{ t('待处置预警', 'Pending Alerts') }}</span><b class="warn">{{ formatNumber(spotCity.warnings) }}</b><i v-if="spotCity.warnings !== undefined">{{ t('项', '') }}</i></div>
              </div>
              <el-button size="small" class="sc-btn" @click="enterCity">{{ t('进入', 'Enter') }}{{ shortOf(spotCity.name) }}{{ t('专页', ' Detail') }}</el-button>
            </div>
          </transition>
        </div>
      </div>

      <div class="col right">
        <div class="panel warn-panel">
          <div class="panel-title"><span class="pt-bar"></span>{{ t('智能初审预警', 'Review Alerts') }}</div>
          <div v-if="warnings.length" ref="warnListRef" class="warn-list">
            <div v-for="copy in warnCopies" :key="'wc' + copy" class="scroll-copy" :aria-hidden="copy > 1 ? 'true' : undefined">
              <div v-for="warning in warnings" :key="warning.no" class="warn-item">
                <span class="w-dot"></span>
                <div class="w-body">
                  <div class="w-title">{{ warning.title }}<el-tag size="small" type="warning" round>{{ $dict('VERIFY_CONCLUSION', warning.status) }}</el-tag></div>
                  <div class="w-sub">{{ warning.reason }}</div>
                </div>
              </div>
            </div>
          </div>
          <div v-else class="bs-empty">{{ t('暂无初审预警', 'No alerts') }}</div>
        </div>

        <div class="panel rank-panel">
          <div class="panel-title"><span class="pt-bar"></span>{{ t('各市州排放排名', 'City Rank') }}<span class="pt-note">{{ t('悬浮地图查看数值', 'Hover map for values') }}</span></div>
          <div v-if="cityRank.length" class="city-rank">
            <div v-for="(row, index) in cityRank" :key="row.name" class="cr-item">
              <span class="cr-no" :class="'t' + (index + 1)">{{ index + 1 }}</span>
              <span class="cr-name">{{ row.name }}</span>
              <div class="cr-bar"><div class="cr-fill" :style="{ width: row.pct + '%' }"></div></div>
              <span class="cr-val">{{ formatNumber(row.value) }}</span>
            </div>
          </div>
          <div v-else class="bs-empty">{{ t('暂无市州排放数据', 'No city data') }}</div>
        </div>

        <div class="panel event-panel">
          <div class="panel-title"><span class="pt-bar"></span>{{ t('平台动态', 'Platform Events') }}<span class="pt-note">{{ t('后端事件接口', 'from event API') }}</span></div>
          <div v-if="events.length" ref="eventListRef" class="event-list">
            <div v-for="copy in eventCopies" :key="'ec' + copy" class="scroll-copy" :aria-hidden="copy > 1 ? 'true' : undefined">
              <div v-for="event in events" :key="(event.time || '') + (event.text || '')" class="event-row">
                <span class="er-time">{{ event.time || '—' }}</span>
                <span class="er-text">{{ event.text || '—' }}</span>
              </div>
            </div>
          </div>
          <div v-else class="bs-empty">{{ t('暂无平台动态', 'No events') }}</div>
        </div>
      </div>
    </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import type { Ref } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import { locale, t } from '@/utils/i18n'

interface ScreenSummary {
  enterprises?: number | string
  totalEmission?: number | string
  yearOnYear?: number | string
  pendingReviews?: number | string
  highAlerts?: number | string
  covered?: string
}
interface CityRow {
  name: string
  value?: number | string
  emission?: number | string
  enterprises?: number | string
  warnings?: number | string
}
interface IndustryRow {
  name: string
  value: number | string
  ratio?: number | string
}
interface ScreenEvent {
  time?: string
  text?: string
}
interface ReviewRow {
  no: string
  org: string
  period: string
  flag: string
  status: string
}

// 纯地理信息，仅用于地图名称标准化和简称展示。
const GEO_CITIES = [
  { name: '贵阳市', short: '贵阳', aliases: ['贵阳'] },
  { name: '六盘水市', short: '六盘水', aliases: ['六盘水'] },
  { name: '遵义市', short: '遵义', aliases: ['遵义'] },
  { name: '安顺市', short: '安顺', aliases: ['安顺'] },
  { name: '毕节市', short: '毕节', aliases: ['毕节'] },
  { name: '铜仁市', short: '铜仁', aliases: ['铜仁'] },
  { name: '黔西南布依族苗族自治州', short: '黔西南', aliases: ['黔西南', '黔西南州'] },
  { name: '黔东南苗族侗族自治州', short: '黔东南', aliases: ['黔东南', '黔东南州'] },
  { name: '黔南布依族苗族自治州', short: '黔南', aliases: ['黔南', '黔南州'] }
]
const router = useRouter()
const dateText = ref('')
const timeText = ref('')
const loadError = ref('')
const mapError = ref('')
const summary = ref<ScreenSummary | null>(null)
const cityRows = ref<CityRow[]>([])
const industryRows = ref<IndustryRow[]>([])
const events = ref<ScreenEvent[]>([])
const reviewTasks = ref<ReviewRow[]>([])
const spotCity = ref<CityRow | null>(null)
const screenRef = ref<HTMLElement>()
const mapRef = ref<HTMLElement>()
const pieRef = ref<HTMLElement>()
const spotRef = ref<HTMLElement>()
const bgRef = ref<HTMLCanvasElement>()
const warnListRef = ref<HTMLElement>()
const eventListRef = ref<HTMLElement>()
const warnCopies = ref(1)
const eventCopies = ref(1)
let mapChart: echarts.ECharts | null = null
let pieChart: echarts.ECharts | null = null
let spotChart: echarts.ECharts | null = null
let mapRegistered = false
let clockTimer = 0
let bgRaf = 0

interface AutoScroller { el: HTMLElement; period: number; pos: number }
const autoScrollers = new Map<string, AutoScroller>()
let autoScrollRaf = 0
let autoScrollLast = 0

function runAutoScroll(timestamp: number) {
  const delta = autoScrollLast ? Math.min((timestamp - autoScrollLast) / 1000, 0.1) : 0
  autoScrollLast = timestamp
  for (const scroller of autoScrollers.values()) {
    const { el, period } = scroller
    if (period <= 0 || el.matches(':hover')) continue
    scroller.pos += 22 * delta
    if (scroller.pos >= period) scroller.pos -= period
    el.scrollTop = scroller.pos
  }
  autoScrollRaf = requestAnimationFrame(runAutoScroll)
}

async function syncAutoScrollers() {
  await nextTick()
  autoScrollers.clear()
  warnCopies.value = 1
  eventCopies.value = 1
  await nextTick()

  const setup = async (key: string, el: HTMLElement | undefined, copies: Ref<number>) => {
    if (!el) return
    el.scrollTop = 0
    if (el.scrollHeight <= el.clientHeight + 4) return
    copies.value = 2
    await nextTick()
    const first = el.children[0] as HTMLElement | undefined
    const second = el.children[1] as HTMLElement | undefined
    const period = first && second ? second.offsetTop - first.offsetTop : el.scrollHeight / 2
    if (period > 0) autoScrollers.set(key, { el, period, pos: 0 })
  }

  await setup('warn', warnListRef.value, warnCopies)
  await setup('event', eventListRef.value, eventCopies)
  if (!autoScrollRaf && autoScrollers.size) autoScrollRaf = requestAnimationFrame(runAutoScroll)
}

function toNumber(value: unknown): number | null {
  if (value === null || value === undefined || value === '') return null
  const number = Number(value)
  return Number.isFinite(number) ? number : null
}
function formatNumber(value: unknown) {
  const number = toNumber(value)
  return number === null ? '—' : number.toLocaleString('zh-CN', { maximumFractionDigits: 2 })
}
function formatSigned(value: unknown) {
  const number = toNumber(value)
  return number === null ? '—' : `${number > 0 ? '+' : ''}${number}%`
}
function canonicalCity(name: string) {
  return GEO_CITIES.find((city) => city.name === name || city.aliases.includes(name))?.name ?? name
}
function shortOf(name: string) {
  return GEO_CITIES.find((city) => city.name === name || city.aliases.includes(name))?.short ?? name
}
function cityByName(name: string) {
  const canonical = canonicalCity(name)
  return cityRows.value.find((row) => canonicalCity(row.name) === canonical)
}

interface GeoBounds { minLng: number; maxLng: number; minLat: number; maxLat: number }
const cityGeoBounds = new Map<string, GeoBounds>()
let provinceBounds: GeoBounds | null = null

function collectGeoBounds(coords: unknown, acc: GeoBounds) {
  if (!Array.isArray(coords) || !coords.length) return
  if (typeof coords[0] === 'number' && typeof coords[1] === 'number') {
    const lng = coords[0] as number
    const lat = coords[1] as number
    acc.minLng = Math.min(acc.minLng, lng)
    acc.maxLng = Math.max(acc.maxLng, lng)
    acc.minLat = Math.min(acc.minLat, lat)
    acc.maxLat = Math.max(acc.maxLat, lat)
    return
  }
  for (const child of coords) collectGeoBounds(child, acc)
}

function cacheGeoBounds(geo: { features?: Array<{ properties?: { name?: string }; geometry?: { coordinates?: unknown } }> }) {
  cityGeoBounds.clear()
  const province: GeoBounds = { minLng: Infinity, maxLng: -Infinity, minLat: Infinity, maxLat: -Infinity }
  for (const feature of geo.features ?? []) {
    const name = feature.properties?.name
    const coords = feature.geometry?.coordinates
    if (!name || !coords) continue
    const bounds: GeoBounds = { minLng: Infinity, maxLng: -Infinity, minLat: Infinity, maxLat: -Infinity }
    collectGeoBounds(coords, bounds)
    if (Number.isFinite(bounds.minLng)) cityGeoBounds.set(name, bounds)
    collectGeoBounds(coords, province)
  }
  provinceBounds = Number.isFinite(province.minLng) ? province : null
}
function esc(value: unknown) {
  return String(value ?? '').replace(/[&<>"']/g, (char) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[char] || char))
}

const cityData = computed<Record<string, number | null>>(() => Object.fromEntries(GEO_CITIES.map((city) => {
  const row = cityByName(city.name)
  return [city.name, toNumber(row?.emission ?? row?.value)]
})))
const maxCityValue = computed(() => Math.max(1, ...Object.values(cityData.value).filter((value): value is number => value !== null)))
/** 市州占全省（有数据市州合计）比例，用于五级分位着色（F12）；无数据为 null */
const cityShare = computed<Record<string, number | null>>(() => {
  const values = Object.values(cityData.value)
  const total = values.reduce<number>((sum, value) => sum + (value ?? 0), 0)
  return Object.fromEntries(Object.entries(cityData.value).map(([name, value]) =>
    [name, value === null || total <= 0 ? null : (value / total) * 100]))
})
const cityRank = computed(() => cityRows.value.map((row) => {
  const value = toNumber(row.emission ?? row.value)
  return { name: shortOf(row.name), fullName: canonicalCity(row.name), value }
}).filter((row): row is { name: string; fullName: string; value: number } => row.value !== null)
  .sort((a, b) => b.value - a.value)
  .map((row) => ({ ...row, pct: Math.round((row.value / maxCityValue.value) * 100) })))
const industryRank = computed(() => {
  const rows = industryRows.value.map((row) => ({ name: row.name, value: toNumber(row.value) }))
    .filter((row): row is { name: string; value: number } => row.value !== null)
    .sort((a, b) => b.value - a.value)
  const max = Math.max(1, ...rows.map((row) => row.value))
  return rows.map((row) => ({ ...row, pct: Math.round((row.value / max) * 100) }))
})
const warnings = computed(() => reviewTasks.value.filter((row) => row.flag).map((row) => ({
  no: row.no,
  title: [row.org, row.period].filter(Boolean).join(' · '),
  reason: row.flag,
  status: row.status
})))
const spotShare = computed(() => {
  const emission = toNumber(spotCity.value?.emission ?? spotCity.value?.value)
  const total = toNumber(summary.value?.totalEmission)
  return emission === null || total === null || total <= 0 ? '—' : ((emission / total) * 100).toFixed(1)
})
const errorText = computed(() => [loadError.value, mapError.value].filter(Boolean).join('；'))

async function loadData() {
  loadError.value = ''
  const [summaryResult, cityResult, rankingResult, eventsResult, reviewResult] = await Promise.allSettled([
    request.get('/v1/gov/screen/summary'),
    request.get('/v1/gov/screen/by-city'),
    request.get('/v1/gov/screen/ranking'),
    request.get('/v1/gov/screen/events'),
    request.get('/v1/gov/review/tasks')
  ])
  const errors: string[] = []
  if (summaryResult.status === 'fulfilled') summary.value = summaryResult.value?.data ?? null
  else { summary.value = null; errors.push(summaryResult.reason instanceof Error ? summaryResult.reason.message : t('全省汇总加载失败', 'Failed to load summary')) }
  if (cityResult.status === 'fulfilled') cityRows.value = Array.isArray(cityResult.value?.data) ? cityResult.value.data : []
  else { cityRows.value = []; errors.push(cityResult.reason instanceof Error ? cityResult.reason.message : t('市州排放加载失败', 'Failed to load city emissions')) }
  if (rankingResult.status === 'fulfilled') industryRows.value = Array.isArray(rankingResult.value?.data) ? rankingResult.value.data : []
  else { industryRows.value = []; errors.push(rankingResult.reason instanceof Error ? rankingResult.reason.message : t('行业排行加载失败', 'Failed to load industry rank')) }
  if (eventsResult.status === 'fulfilled') events.value = Array.isArray(eventsResult.value?.data) ? eventsResult.value.data : []
  else { events.value = []; errors.push(eventsResult.reason instanceof Error ? eventsResult.reason.message : t('平台动态加载失败', 'Failed to load events')) }
  if (reviewResult.status === 'fulfilled') reviewTasks.value = Array.isArray(reviewResult.value?.data) ? reviewResult.value.data.map((row: ReviewRow) => ({ ...row, flag: row.flag ?? '' })) : []
  else { reviewTasks.value = []; errors.push(reviewResult.reason instanceof Error ? reviewResult.reason.message : t('初审预警加载失败', 'Failed to load alerts')) }
  loadError.value = errors.join('；')
}

function setMapOption() {
  if (!mapChart) return
  mapChart.setOption({
    tooltip: {
      trigger: 'item',
      backgroundColor: 'rgba(5, 20, 34, 0.94)',
      borderColor: 'rgba(0, 209, 255, 0.35)',
      textStyle: { color: '#d7e6f7' },
      formatter: (params: any) => {
        const row = cityByName(params.name)
        const value = toNumber(row?.emission ?? row?.value)
        if (!row || value === null) return `<div style="min-width:150px">${esc(shortOf(params.name))}<br/>${t('暂无排放数据', 'No data')}</div>`
        return `<div style="min-width:170px">
          <div style="font-size:13px;font-weight:700;margin-bottom:6px">${esc(shortOf(params.name))}</div>
          <div style="font-size:12px;line-height:1.85">${t('排放量', 'Emissions')}：<b style="color:#4ce6b8">${value.toLocaleString()}</b> tCO₂e</div>
          <div style="font-size:12px;line-height:1.85">${t('待处置预警', 'Pending Alerts')}：<b style="color:#ffd166">${esc(row.warnings ?? '—')}</b></div>
        </div>`
      }
    },
    visualMap: {
      type: 'piecewise',
      left: 22, bottom: '19%', orient: 'vertical',
      pieces: [
        { gt: 30, label: '>30% ' + t('核心区', 'Core'), color: '#ffdf32' },
        { gt: 5, lte: 30, label: '5%–30%', color: '#a7d927' },
        { gt: 2, lte: 5, label: '2%–5%', color: '#0ec56f' },
        { gt: 1, lte: 2, label: '1%–2%', color: '#12a08a' },
        { gt: 0, lte: 1, label: '<1%', color: '#1e7fae' }
      ],
      itemWidth: 14, itemHeight: 10, itemGap: 9,
      textStyle: { color: '#9fb6d4', fontSize: 11, fontWeight: 600 },
      itemStyle: { borderColor: 'rgba(0, 209, 255, 0.45)', borderWidth: 1 },
      text: [t('高', 'High'), t('低', 'Low')], textGap: 8
    },
    geo: {
      map: 'guizhou', roam: false, zoom: 1.06, layoutCenter: ['50%', '50%'], layoutSize: '93%',
      itemStyle: { areaColor: '#0c2238', borderColor: 'rgba(140, 245, 210, 0.68)', borderWidth: 1.2 },
      emphasis: { itemStyle: { areaColor: '#12707a', borderColor: '#7ef0c2', borderWidth: 1.6 }, label: { show: false } },
      label: {
        show: true, color: '#eaf5ff', fontSize: 11.5, fontWeight: 600, letterSpacing: 0.5,
        formatter: (params: any) => shortOf(params.name), textShadowColor: 'rgba(2, 16, 32, 0.9)', textShadowBlur: 4
      },
      select: { disabled: true }
    },
    series: [{
      type: 'map', map: 'guizhou', geoIndex: 0,
      data: GEO_CITIES.map((city) => ({ name: city.name, value: cityShare.value[city.name] }))
    }, {
      type: 'scatter', coordinateSystem: 'geo', geoIndex: 0, symbolSize: 6, zlevel: 3,
      itemStyle: { color: '#ffdf32', borderColor: 'rgba(255, 223, 50, 0.45)', borderWidth: 3, shadowColor: 'rgba(255,223,50,.7)', shadowBlur: 10 },
      label: {
        show: true, position: 'right', distance: 7, formatter: '威宁（毕节）', color: '#eaf5ff', fontSize: 11.5, fontWeight: 700,
        textShadowColor: 'rgba(2, 16, 32, 0.9)', textShadowBlur: 4
      },
      tooltip: { formatter: '威宁自治县 · 隶属毕节市<br/>中间隔六盘水市钟山区大湾镇飞地，故地图上呈两块' },
      data: [{ name: '威宁自治县', value: [104.23, 26.83] }]
    }]
  }, true)
}

async function renderMap() {
  if (!mapRef.value) return
  try {
    const response = await fetch('/map/guizhou.json')
    if (!response.ok) throw new Error(t('地图资源加载失败', 'Map resource load failed'))
    const geo = await response.json()
    if (!mapRegistered) {
      echarts.registerMap('guizhou', geo)
      mapRegistered = true
    }
    if (!cityGeoBounds.size) cacheGeoBounds(geo)
    mapChart = echarts.init(mapRef.value)
    setMapOption()
    mapChart.on('mouseover', (params: any) => {
      if (params.name === '威宁自治县') { hideSpot(); return }
      const row = cityByName(params.name)
      if (row && toNumber(row.emission ?? row.value) !== null) showSpot(params.name)
    })
    mapChart.on('click', (params: any) => {
      if (params.name === '威宁自治县') {
        ElMessage.info(t('威宁自治县隶属毕节市，因中间隔六盘水市钟山区大湾镇飞地，地图上显示为独立色块', 'Weining County belongs to Bijie; a exclave causes separate block on map'))
        return
      }
      const row = cityByName(params.name)
      if (row) router.push({ name: 'GovCityDetail', params: { name: canonicalCity(row.name) } })
    })
  } catch (error) {
    mapError.value = error instanceof Error ? error.message : t('地图加载失败', 'Map load failed')
  }
}

function showSpot(name: string) {
  const row = cityByName(name)
  const value = toNumber(row?.emission ?? row?.value)
  if (!row || value === null || !spotRef.value || !mapRegistered) return
  spotCity.value = row
  // 等定位与尺寸应用后再 init/resize，确保 echarts 读到正确宽高
  nextTick(() => {
    if (!spotChart) spotChart = echarts.init(spotRef.value)
    else spotChart.resize()
    const bounds = cityGeoBounds.get(canonicalCity(name))
    let center: [number, number] | undefined
    let zoom = 1.22
    if (bounds) {
      center = [(bounds.minLng + bounds.maxLng) / 2, (bounds.minLat + bounds.maxLat) / 2]
      if (provinceBounds && spotRef.value) {
        const width = spotRef.value.clientWidth || 1
        const height = spotRef.value.clientHeight || 1
        const pxPerDeg = Math.min(
          width / Math.max(provinceBounds.maxLng - provinceBounds.minLng, 0.001),
          height / Math.max(provinceBounds.maxLat - provinceBounds.minLat, 0.001)
        )
        const citySpan = Math.max(bounds.maxLng - bounds.minLng, bounds.maxLat - bounds.minLat) * pxPerDeg
        if (citySpan > 0) zoom = Math.min(8, Math.max(1.5, (Math.min(width, height) * 0.46) / citySpan))
      }
    }
  spotChart.setOption({
    animationDuration: 260,
    animationEasing: 'cubicOut',
    series: [{
      type: 'map', map: 'guizhou', z: 3, silent: true, zoom, center, layoutCenter: ['50%', '50%'], layoutSize: '100%',
      itemStyle: { areaColor: 'transparent', borderWidth: 0 },
      data: GEO_CITIES.map((city) => ({
        name: city.name,
        value: city.name === canonicalCity(name) ? value : 0,
        itemStyle: city.name === canonicalCity(name)
          ? { areaColor: '#0f9480', borderColor: '#9fffe0', borderWidth: 2, shadowColor: 'rgba(0, 230, 170, 0.55)', shadowBlur: 22 }
          : { opacity: 0 },
        label: { show: city.name === canonicalCity(name) }
      })),
      label: {
        show: false, position: 'bottom', distance: 8,
        formatter: () => `{n|${shortOf(name)}}\n{v|${value.toLocaleString()} tCO₂e}`,
        rich: {
          n: { color: '#ffffff', fontSize: 15, fontWeight: 700, lineHeight: 21, textShadowColor: 'rgba(0, 20, 16, 0.9)', textShadowBlur: 6 },
          v: { color: '#8fffd6', fontSize: 10.5, fontWeight: 700, lineHeight: 15 }
        },
        textBorderColor: 'rgba(2, 16, 32, 0.75)', textBorderWidth: 3
      }
    }]
  }, true)
  mapChart?.setOption({ tooltip: { show: false } })
  })
}
function hideSpot() {
  if (!spotCity.value) return
  spotCity.value = null
  spotChart?.clear()
  mapChart?.setOption({ tooltip: { show: true } })
}
function enterCity() {
  if (spotCity.value) router.push({ name: 'GovCityDetail', params: { name: canonicalCity(spotCity.value.name) } })
}
function exitScreen() { router.push('/gov/dashboard') }

function renderPie() {
  if (!pieRef.value) return
  if (!industryRank.value.length) { pieChart?.dispose(); pieChart = null; return }
  if (!pieChart) pieChart = echarts.init(pieRef.value)
  const colors = ['#00b581', '#00d1ff', '#a06bff', '#ffb020', '#ff6b6b', '#4cc9ff']
  pieChart.setOption({
    tooltip: { trigger: 'item' },
    series: [{
      type: 'pie', radius: ['42%', '66%'], center: ['50%', '50%'],
      label: { color: '#9fb6d4', formatter: '{b}\n{d}%', fontSize: 10 },
      itemStyle: { borderColor: '#071523', borderWidth: 2, borderRadius: 5 },
      data: industryRank.value.map((row, index) => ({ value: row.value, name: row.name, itemStyle: { color: colors[index % colors.length] } }))
    }]
  }, true)
}

watch(cityRows, () => { if (mapChart) setMapOption() })
watch(industryRank, async () => { await nextTick(renderPie) })
watch([warnings, events], () => { void syncAutoScrollers() })

const pad = (value: number) => String(value).padStart(2, '0')
function tickClock() {
  const date = new Date()
  dateText.value = locale.value === 'en'
    ? date.toLocaleDateString('en-US', { weekday: 'short', month: 'short', day: 'numeric' })
    : `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())} 星期${'日一二三四五六'[date.getDay()]}`
  timeText.value = `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`
}
const DESIGN_WIDTH = 1920
function fitScreen() {
  const el = screenRef.value
  if (!el) return
  // 以设计宽度整体缩放，高度按窗口比例弹性分配，保证铺满视口
  const zoom = Math.min(2.5, Math.max(0.3, window.innerWidth / DESIGN_WIDTH))
  el.style.setProperty('zoom', String(zoom))
  el.style.width = `${DESIGN_WIDTH}px`
  el.style.height = `${window.innerHeight / zoom}px`
}

let scrollSyncTimer = 0
const resize = () => {
  fitScreen()
  mapChart?.resize(); pieChart?.resize(); spotChart?.resize()
  clearTimeout(scrollSyncTimer)
  scrollSyncTimer = window.setTimeout(() => { void syncAutoScrollers() }, 160)
}

watch(locale, () => { void renderMap(); renderPie(); void syncAutoScrollers() })

onMounted(async () => {
  fitScreen()
  tickClock()
  clockTimer = window.setInterval(tickClock, 1000)
  window.addEventListener('resize', resize)
  bgRaf = requestAnimationFrame(drawBg)
  await Promise.all([loadData(), renderMap()])
  await nextTick(renderPie)
  await syncAutoScrollers()
})
onBeforeUnmount(() => {
  clearInterval(clockTimer)
  cancelAnimationFrame(bgRaf)
  cancelAnimationFrame(autoScrollRaf)
  autoScrollRaf = 0
  clearTimeout(scrollSyncTimer)
  window.removeEventListener('resize', resize)
  mapChart?.dispose()
  pieChart?.dispose()
  spotChart?.dispose()
})

function drawBg() {
  const canvas = bgRef.value
  if (!canvas) return
  const dpr = Math.min(window.devicePixelRatio || 1, 2)
  canvas.width = window.innerWidth * dpr
  canvas.height = window.innerHeight * dpr
  const context = canvas.getContext('2d')!
  const width = canvas.width
  const height = canvas.height
  context.clearRect(0, 0, width, height)
  const time = Date.now() / 1000
  for (let index = 0; index < 70; index++) {
    const x = (index * 137.5 + time * (4 + (index % 5))) % width
    const y = (index * 89.7 + Math.sin(time + index) * 30) % height
    const alpha = 0.12 + 0.2 * Math.abs(Math.sin(time / 2 + index))
    context.fillStyle = `rgba(0,209,255,${alpha.toFixed(3)})`
    context.beginPath()
    context.arc(x, y, 1.1 * dpr, 0, Math.PI * 2)
    context.fill()
  }
  bgRaf = requestAnimationFrame(drawBg)
}
</script>

<style scoped lang="scss">
.big-screen {
  position: fixed;
  inset: 0;
  overflow: hidden;
  overscroll-behavior: contain;
  color: #d7e6f7;
  background:
    radial-gradient(1000px 600px at 70% 20%, rgba(0, 80, 140, 0.25), transparent 60%),
    radial-gradient(900px 500px at 20% 80%, rgba(0, 90, 70, 0.18), transparent 55%),
    linear-gradient(165deg, #040b16 0%, #061323 55%, #040a14 100%);
}
.big-screen-inner {
  width: 1920px;
  min-height: 560px;
  display: flex;
  flex-direction: column;
  position: relative;
}
.bg-canvas { position: absolute; inset: 0; z-index: 0; pointer-events: none; }
.panel-tl, .panel-tr, .panel-bl, .panel-br {
  position: absolute; width: 120px; height: 120px; z-index: 1; pointer-events: none; border: 2px solid transparent;
}
.panel-tl { top: 0; left: 0; border-top-color: rgba(0,209,255,.7); border-left-color: rgba(0,209,255,.7); }
.panel-tr { top: 0; right: 0; border-top-color: rgba(0,209,255,.7); border-right-color: rgba(0,209,255,.7); }
.panel-bl { bottom: 0; left: 0; border-bottom-color: rgba(0,209,255,.7); border-left-color: rgba(0,209,255,.7); }
.panel-br { bottom: 0; right: 0; border-bottom-color: rgba(0,209,255,.7); border-right-color: rgba(0,209,255,.7); }
.bs-head {
  position: relative; z-index: 2; display: grid; grid-template-columns: 1fr auto 1fr; align-items: center; padding: 14px 28px;
  .head-side { display: flex; align-items: center; gap: 12px; font-size: 13px; letter-spacing: 2px; color: #9fb6d4;
    &.right { justify-content: flex-end; } }
  .hl-line { width: 90px; height: 1px; background: linear-gradient(90deg, transparent, rgba(0,209,255,.8));
    &.r { background: linear-gradient(90deg, rgba(0,209,255,.8), transparent); } }
  .head-title { text-align: center; }
  .ht-main { font-size: 26px; font-weight: 700; letter-spacing: 5px;
    background: linear-gradient(180deg, #eaf6ff 0%, #8fd8ff 60%, #4cc9ff 100%);
    -webkit-background-clip: text; background-clip: text; color: transparent; filter: drop-shadow(0 0 12px rgba(0,180,255,.35)); }
  .ht-sub { font-size: 10px; letter-spacing: 3px; color: #4d7a9e; margin-top: 4px; }
  .exit-btn { color: #7ea6c8; margin-left: 10px; &:hover { color: #fff; } }
}
.bs-clock {
  display: flex; flex-direction: column; align-items: flex-end; gap: 2px; padding-right: 4px;
  .bc-date { display: flex; align-items: center; gap: 6px; font-size: 10.5px; letter-spacing: 1.5px; color: #7ea6c8; }
  .bc-live { width: 5px; height: 5px; border-radius: 50%; background: #00e5aa; box-shadow: 0 0 8px #00e5aa; animation: pulse 1.8s infinite; }
  .bc-time {
    font-size: 27px; font-weight: 800; line-height: 1.05; letter-spacing: 3px; font-variant-numeric: tabular-nums;
    background: linear-gradient(180deg, #f2fbff 0%, #9fe4ff 55%, #3fc4ff 100%);
    -webkit-background-clip: text; background-clip: text; color: transparent; filter: drop-shadow(0 0 10px rgba(0, 190, 255, 0.45));
  }
}
.data-error {
  position: relative; z-index: 2; margin: 0 20px 6px; padding: 7px 12px; border: 1px solid rgba(255, 95, 95, .4);
  border-radius: 6px; background: rgba(120, 24, 24, .55); color: #ffc4c4; font-size: 12px;
}
.bs-body {
  position: relative; z-index: 2; flex: 1; min-height: 0; display: grid;
  grid-template-columns: 340px minmax(0, 1fr) 340px;
  grid-template-rows: minmax(0, 1fr); gap: 14px;
  padding: 8px 20px 18px;
}
.col { display: flex; flex-direction: column; gap: 14px; min-height: 0; }
.col.center { position: relative; }
.col.right > .panel { display: flex; flex-direction: column; min-height: 0; }
.warn-panel { flex: 1.3; }
.rank-panel { flex: 1.15; }
.event-panel { flex: 0.95; }
.panel {
  position: relative; background: rgba(8, 24, 42, 0.55); border: 1px solid rgba(0, 209, 255, 0.16); border-radius: 8px;
  padding: 14px 16px; backdrop-filter: blur(4px); box-shadow: inset 0 0 24px rgba(0, 140, 200, 0.06);
  &.tall { flex: 1; display: flex; flex-direction: column; min-height: 0; }
  &::after { content: ''; position: absolute; top: -1px; left: 14px; width: 46px; height: 2px; background: linear-gradient(90deg, #00b581, #00d1ff); }
}
.panel-title {
  font-size: 14px; font-weight: 600; color: #cde4f7; letter-spacing: 2px; margin-bottom: 12px; display: flex; align-items: center; gap: 8px;
  .pt-bar { width: 4px; height: 14px; border-radius: 2px; background: linear-gradient(180deg, #00b581, #00d1ff); }
  .pt-note { margin-left: auto; font-size: 10.5px; font-weight: 400; color: #5d7d9e; letter-spacing: 0.5px; }
}
.total-block .tb-main { display: flex; align-items: baseline;
  .big-num { font-size: 42px; font-weight: 800; color: #fff; font-variant-numeric: tabular-nums; text-shadow: 0 0 24px rgba(0,229,170,.45); }
  .tb-unit { margin-left: 10px; font-size: 14px; color: #7ea6c8; } }
.tb-sub { font-size: 12px; color: #6683a3; margin: 4px 0 12px; }
.mini-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 10px; }
.mini { text-align: center; background: rgba(0,180,255,0.06); border-radius: 8px; padding: 10px 6px; border: 1px solid rgba(0,180,255,0.12);
  .m-num { font-size: 18px; font-weight: 700; color: #2bd8a2; font-variant-numeric: tabular-nums; &.cyan { color: #4cc9ff; } &.warn { color: #ffb020; } }
  .m-label { font-size: 10.5px; color: #6683a3; margin-top: 4px; } }
.bs-empty { flex: 1; min-height: 70px; display: flex; align-items: center; justify-content: center; color: #6683a3; font-size: 12px; text-align: center; }
.rank-list { display: flex; flex-direction: column; gap: 12px; flex: 1; min-height: 0; overflow-y: auto; }
.rank-item { display: flex; align-items: center; gap: 10px; font-size: 12.5px;
  .rank-no { width: 18px; height: 18px; border-radius: 5px; text-align: center; line-height: 18px; font-size: 12px; background: rgba(120,160,200,.2);
    &.no0 { background: #ffb020; color: #041018; font-weight: 700; } &.no1 { background: #a8c8e8; color: #041018; } &.no2 { background: #c98d5e; color: #041018; } }
  .rank-name { width: 118px; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; color: #b9d3ea; }
  .rank-bar { flex: 1; height: 8px; border-radius: 4px; background: rgba(120,160,200,.12); overflow: hidden;
    .rank-fill { height: 100%; border-radius: 4px; background: linear-gradient(90deg, #00b581, #00d1ff); } }
  .rank-val { color: #4cc9ff; font-variant-numeric: tabular-nums; width: 62px; text-align: right; } }
.bs-chart { height: 190px; }
.map-stage { position: relative; flex: 1; min-height: 420px; }
.map-panel {
  position: absolute; inset: 0;
  background:
    radial-gradient(52% 8% at 50% 79%, rgba(0, 209, 255, 0.26), transparent 70%),
    radial-gradient(46% 6% at 50% 83%, rgba(0, 0, 0, 0.55), transparent 72%),
    radial-gradient(64% 14% at 50% 84%, rgba(0, 181, 129, 0.14), transparent 75%);
}
.map-fog {
  position: absolute; inset: 0; z-index: 2; border-radius: 12px; pointer-events: none; opacity: 0;
  background: linear-gradient(160deg, rgba(6, 22, 38, 0.42), rgba(3, 14, 26, 0.5));
  backdrop-filter: blur(13px) saturate(85%); -webkit-backdrop-filter: blur(13px) saturate(85%);
  box-shadow: inset 0 0 80px rgba(0, 209, 255, 0.06); transition: opacity 0.3s ease; &.on { opacity: 1; }
}
.map-spot {
  position: absolute; left: 50%; top: 50%; width: 130%; height: 100%; transform: translate(-50%, -50%); z-index: 3; pointer-events: none; opacity: 0; filter: drop-shadow(0 24px 40px rgba(0, 0, 0, 0.55));
  transition: opacity 0.3s ease, filter 0.3s ease;
  &.on { opacity: 1; }
}
.spot-card {
  position: absolute; left: 16px; bottom: 16px; z-index: 4; width: 218px; padding: 14px 16px; border-radius: 12px;
  background: linear-gradient(155deg, rgba(11, 36, 54, 0.94), rgba(5, 20, 34, 0.9)); border: 1px solid rgba(0, 209, 255, 0.3);
  box-shadow: 0 18px 44px rgba(0, 0, 0, 0.5), 0 0 26px rgba(0, 209, 255, 0.14), inset 0 1px 0 rgba(126, 240, 194, 0.14); backdrop-filter: blur(10px);
  .sc-head { display: flex; align-items: baseline; gap: 8px; padding-bottom: 9px; border-bottom: 1px dashed rgba(0, 209, 255, 0.22); }
  .sc-name { font-size: 19px; font-weight: 800; letter-spacing: 1px; color: #fff; text-shadow: 0 0 14px rgba(0, 229, 170, 0.5); }
  .sc-full { flex: 1; min-width: 0; font-size: 10.5px; color: #6f8fae; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
  .sc-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin-top: 10px; }
  .sc-cell { background: rgba(0, 180, 255, 0.06); border: 1px solid rgba(0, 180, 255, 0.12); border-radius: 8px; padding: 7px 9px;
    span { display: block; font-size: 10px; color: #6f8fae; letter-spacing: 0.5px; }
    b { font-size: 15px; font-weight: 700; color: #4ce6b8; font-variant-numeric: tabular-nums; &.warn { color: #ffd166; } }
    i { font-style: normal; font-size: 9.5px; color: #5d7d9e; margin-left: 3px; } }
  .sc-btn { width: 100%; margin-top: 11px; border: none; color: #041018; font-weight: 700; background: linear-gradient(120deg, #4ce6b8, #00d1ff);
    box-shadow: 0 8px 18px rgba(0, 200, 170, 0.28); &:hover { background: linear-gradient(120deg, #6ff0c9, #3fdcff); } }
}
.spot-in-enter-active, .spot-in-leave-active { transition: opacity 0.25s ease, transform 0.25s ease; }
.spot-in-enter-from, .spot-in-leave-to { opacity: 0; transform: translateY(10px); }
.warn-list { flex: 1; min-height: 0; overflow-y: auto; }
.scroll-copy { display: flex; flex-direction: column; gap: 10px; }
.scroll-copy + .scroll-copy { margin-top: 10px; }
.warn-item { display: flex; gap: 10px; padding: 10px 12px; border-radius: 8px; background: rgba(255, 176, 32, 0.06); border-left: 3px solid #ffb020;
  .w-dot { width: 7px; height: 7px; border-radius: 50%; background: #ffb020; margin-top: 5px; flex-shrink: 0; animation: pulse 1.6s infinite; }
  .w-title { font-size: 12.5px; color: #d7e6f7; display: flex; align-items: center; gap: 8px; }
  .w-sub { font-size: 11px; color: #6683a3; margin-top: 4px; line-height: 1.5; } }
@keyframes pulse { 0%, 100% { opacity: 1; } 50% { opacity: 0.25; } }
.city-rank { display: flex; flex-direction: column; gap: 6px; flex: 1; min-height: 0; overflow-y: auto; }
.cr-item { display: flex; align-items: center; gap: 8px; padding: 5px 10px; border-radius: 7px; background: rgba(0, 180, 255, 0.045);
  border: 1px solid rgba(0, 180, 255, 0.08); transition: background 0.2s ease, border-color 0.2s ease; }
.cr-item:hover { background: rgba(0, 209, 255, 0.1); border-color: rgba(0, 209, 255, 0.22); }
.cr-no { width: 20px; height: 20px; flex: none; border-radius: 5px; text-align: center; line-height: 20px; font-size: 11.5px; font-weight: 700; color: #7ea6c8; background: rgba(120, 160, 200, 0.16);
  &.t1 { background: linear-gradient(135deg, #ffd76a, #ff9f1a); color: #3a2600; }
  &.t2 { background: linear-gradient(135deg, #e2edf8, #9fb6d4); color: #20344a; }
  &.t3 { background: linear-gradient(135deg, #e8b487, #b87333); color: #33200c; } }
.cr-name { width: 62px; flex: none; font-size: 12px; color: #cde4f7; letter-spacing: 0.5px; white-space: nowrap; }
.cr-bar { flex: 1; height: 6px; border-radius: 3px; background: rgba(120,160,200,.12); overflow: hidden; }
.cr-fill { height: 100%; border-radius: 3px; background: linear-gradient(90deg, #00b581, #00d1ff); }
.cr-val { width: 52px; flex: none; text-align: right; font-size: 11px; color: #4cc9ff; font-variant-numeric: tabular-nums; }
.event-list { flex: 1; min-height: 0; overflow-y: auto; }
.event-list .scroll-copy { gap: 6px; }
.event-list .scroll-copy + .scroll-copy { margin-top: 6px; }
.event-row { display: flex; gap: 8px; padding: 6px 9px; border-radius: 6px; background: rgba(0, 180, 255, 0.045); border: 1px solid rgba(0, 180, 255, 0.08); }
.er-time { width: 44px; flex: none; font-size: 10px; color: #5d7d9e; font-variant-numeric: tabular-nums; }
.er-text { flex: 1; min-width: 0; font-size: 10.5px; color: #cde4f7; line-height: 1.45; }

.warn-list, .event-list, .city-rank { scrollbar-width: thin; scrollbar-color: rgba(0, 209, 255, .22) transparent; }
.big-screen { scrollbar-width: thin; scrollbar-color: rgba(0, 209, 255, .22) transparent; }
.big-screen :deep(::-webkit-scrollbar) { width: 4px; height: 4px; }
.big-screen :deep(::-webkit-scrollbar-track) { background: transparent; }
.big-screen :deep(::-webkit-scrollbar-thumb) { background: rgba(0, 209, 255, .22); border-radius: 2px; }
.big-screen :deep(::-webkit-scrollbar-thumb:hover) { background: rgba(0, 209, 255, .4); }

</style>
