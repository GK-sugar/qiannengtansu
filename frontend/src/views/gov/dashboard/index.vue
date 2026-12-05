<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('监管工作台', 'Regulator Dashboard') }}</div>
      <div class="sub">{{ auth.user?.orgName }} · {{ t('应对气候变化处 ｜ 全省碳数据监管与初审动态', 'Climate Change Division | Provincial carbon data supervision') }}</div>
      <div class="banner-btn">
        <el-button round class="hero-solid" @click="goBigScreen"><el-icon><DataBoard /></el-icon>{{ t('进入态势大屏', 'Enter Situation Big Screen') }}</el-button>
        <el-button round class="hero-ghost" @click="$router.push('/gov/review')">{{ t('开始初审', 'Start Preliminary Review') }}</el-button>
      </div>
    </div>

    <el-alert v-if="loadError" type="error" show-icon :closable="false" :title="loadError" class="load-error" />
    <el-skeleton v-if="loading" :rows="4" animated />

    <template v-else>
      <div v-if="summary && verification" class="stat-grid">
        <StatCard :label="t('待初审核算', 'Pending Reviews')" :value="summary.pendingReviews" icon="Warning" suffix=" 家" tint="#ffb020" :extra="t('其中高预警', 'High alert') + ` ${summary.highAlerts} ` + t('家', '')" />
        <StatCard :label="t('纳入监测企业', 'Enterprises Monitored')" :value="summary.enterprises" icon="OfficeBuilding" suffix=" 家" />
        <StatCard :label="t('核查执行中', 'Verifications in Progress')" :value="verification.task_doing ?? 0" icon="Position" tint="#00d1ff" />
        <StatCard v-if="coverage !== null" :label="t('数据覆盖率', 'Data Coverage')" :value="coverage" suffix="%" icon="DataLine" tint="#a06bff" />
        <div v-else class="stat-unavailable"><span>{{ t('数据覆盖率', 'Data Coverage') }}</span><strong>—</strong><small>{{ t('后端未返回覆盖率', 'Backend did not return coverage') }}</small></div>
      </div>
      <el-empty v-else :description="t('暂无可用监管统计', 'No supervision statistics available')" :image-size="100" />
    </template>

    <div class="main-grid">
      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('初审任务', 'Review Tasks') }}</h3><el-button link type="primary" @click="$router.push('/gov/review')">{{ t('全部', 'All') }}</el-button></div>
        <el-table :data="reviewTasks" size="small">
          <el-table-column prop="no" :label="t('任务编号', 'Task No.')" width="145" />
          <el-table-column prop="org" :label="t('企业', 'Enterprise')" min-width="170" />
          <el-table-column prop="period" :label="t('核算期', 'Period')" width="100" />
          <el-table-column prop="flag" :label="t('预警说明', 'Warning Note')" min-width="190">
            <template #default="{ row }"><span :class="{ warning: row.flag }">{{ row.flag || '—' }}</span></template>
          </el-table-column>
          <el-table-column :label="t('状态', 'Status')" width="100">
            <template #default="{ row }"><el-tag size="small" round :type="$tag('VERIFY_CONCLUSION', row.status)">{{ $dict('VERIFY_CONCLUSION', row.status) }}</el-tag></template>
          </el-table-column>
          <template #empty><EmptyState :title="t('暂无初审任务', 'No review tasks')" :desc="t('后端接口未返回核算初审任务', 'Backend did not return review tasks')" /></template>
        </el-table>
      </div>

      <div class="page-card dist-card" :title="t('点击放大查看', 'Click to enlarge')" @click="openZoom">
        <div class="page-card-title">
          <h3>{{ t('各市州排放量', 'Emissions by City/State') }}</h3>
          <div class="dist-actions">
            <el-tag size="small" round>tCO₂e</el-tag>
            <button type="button" class="zoom-btn" :aria-label="t('放大查看', 'Enlarge')" @click.stop="openZoom">
              <el-icon :size="14"><FullScreen /></el-icon>
            </button>
          </div>
        </div>
        <div v-if="distData.length" ref="barRef" class="chart-box"></div>
        <EmptyState v-else :title="t('暂无市州排放数据', 'No city emission data')" :desc="t('后端态势接口未返回市州汇总', 'Backend did not return city summary')" />
      </div>
    </div>

    <div class="page-card">
      <div class="page-card-title"><h3>{{ t('快捷入口', 'Quick Entries') }}</h3></div>
      <div class="quick-grid-inner">
        <button v-for="q in quicks" :key="q.path" class="qk-card" @click="$router.push(q.path)">
          <el-icon :size="24" :color="q.color"><component :is="q.icon" /></el-icon>
          <div class="qk-name">{{ q.name }}</div>
          <div class="qk-desc">{{ q.desc }}</div>
        </button>
      </div>
    </div>

    <el-dialog
      v-model="zoomVisible"
      width="min(940px, 94vw)"
      top="7vh"
      append-to-body
      destroy-on-close
      modal-class="glass-modal"
      class="dist-dialog"
    >
      <template #header>
        <div class="dd-head">
          <div>
            <div class="dd-title">{{ t('各市州排放量', 'Emissions by City/State') }}</div>
            <div class="dd-sub">{{ t('数据来自省厅态势接口 · 点击柱体进入市州专页', 'Data from provincial situation API · Click bar for city detail') }}</div>
          </div>
          <el-tag round size="small" effect="plain" class="dd-tag">tCO₂e</el-tag>
        </div>
      </template>
      <div ref="zoomRef" class="zoom-chart"></div>
      <div class="dd-foot">{{ t('市州排放量由后端汇总接口提供，本页不补造缺失数值。', 'City emissions from backend summary, no placeholder values.') }}</div>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import * as echarts from 'echarts'
import StatCard from '@/components/StatCard.vue'
import EmptyState from '@/components/EmptyState.vue'
import { useAuthStore } from '@/stores/auth'
import request from '@/utils/request'
import { locale, t } from '@/utils/i18n'

interface ScreenSummary {
  enterprises: number
  totalEmission: number
  pendingReviews: number
  highAlerts: number
  covered: string
}
interface VerificationSummary {
  task_doing?: number
}
interface ReviewRow {
  no: string
  org: string
  period: string
  status: string
  flag: string
}
interface CityRow {
  name: string
  value: number | string
}

const auth = useAuthStore()
const router = useRouter()
const loading = ref(false)
const loadError = ref('')
const summary = ref<ScreenSummary | null>(null)
const verification = ref<VerificationSummary | null>(null)
const reviewTasks = ref<ReviewRow[]>([])
const cityRows = ref<CityRow[]>([])
const barRef = ref<HTMLElement>()
const zoomRef = ref<HTMLElement>()
let bar: echarts.ECharts | null = null
let zoom: echarts.ECharts | null = null

const quicks = [
  { name: t('态势感知大屏', 'Situation Big Screen'), desc: t('全省热力与动态数据', 'Provincial heat and dynamics'), path: '/gov/big-screen', icon: 'DataBoard', color: '#00b581' },
  { name: t('智能初审台', 'Smart Review Console'), desc: t('异常比对与预警', 'Anomaly comparison & alert'), path: '/gov/review', icon: 'Warning', color: '#ffb020' },
  { name: t('核查派单', 'Verification Dispatch'), desc: t('线下核查与 H5 打卡', 'Field verification & H5 check-in'), path: '/gov/dispatch', icon: 'Position', color: '#00d1ff' },
  { name: t('因子库管理', 'Factor Library Mgmt'), desc: t('省级因子版本维护', 'Provincial factor versioning'), path: '/gov/factors', icon: 'Collection', color: '#a06bff' },
  { name: t('意见书回传', 'Opinion Letter Return'), desc: t('盖章文件归档', 'Sealed document archive'), path: '/gov/seal', icon: 'Stamp', color: '#ff6b6b' }
]
const fullCity: Record<string, string> = {
  贵阳: '贵阳市', 六盘水: '六盘水市', 遵义: '遵义市', 安顺: '安顺市', 毕节: '毕节市', 铜仁: '铜仁市',
  黔西南: '黔西南布依族苗族自治州', 黔东南: '黔东南苗族侗族自治州', 黔南: '黔南布依族苗族自治州'
}
const coverage = computed(() => {
  const value = Number.parseFloat(String(summary.value?.covered ?? ''))
  return Number.isFinite(value) ? value : null
})
const distData = computed(() => cityRows.value.map((row) => ({ city: row.name, value: Number(row.value) }))
  .filter((row) => Number.isFinite(row.value))
  .sort((a, b) => b.value - a.value))

function goBigScreen() { router.push('/gov/big-screen') }

async function loadDashboard() {
  loading.value = true
  loadError.value = ''
  const [summaryResult, cityResult, reviewResult, verificationResult] = await Promise.allSettled([
    request.get('/v1/gov/screen/summary'),
    request.get('/v1/gov/screen/by-city'),
    request.get('/v1/gov/review/tasks'),
    request.get('/v1/gov/verification/summary')
  ])
  const errors: string[] = []
  if (summaryResult.status === 'fulfilled') summary.value = summaryResult.value?.data ?? null
  else { summary.value = null; errors.push(summaryResult.reason instanceof Error ? summaryResult.reason.message : t('监管汇总加载失败', 'Failed to load summary')) }
  if (cityResult.status === 'fulfilled') cityRows.value = Array.isArray(cityResult.value?.data) ? cityResult.value.data : []
  else { cityRows.value = []; errors.push(cityResult.reason instanceof Error ? cityResult.reason.message : t('市州排放加载失败', 'Failed to load city emissions')) }
  if (reviewResult.status === 'fulfilled') reviewTasks.value = Array.isArray(reviewResult.value?.data) ? reviewResult.value.data.map((row: ReviewRow) => ({ ...row, flag: row.flag ?? '' })) : []
  else { reviewTasks.value = []; errors.push(reviewResult.reason instanceof Error ? reviewResult.reason.message : t('初审任务加载失败', 'Failed to load review tasks')) }
  if (verificationResult.status === 'fulfilled') verification.value = verificationResult.value?.data ?? null
  else { verification.value = null; errors.push(verificationResult.reason instanceof Error ? verificationResult.reason.message : t('核查汇总加载失败', 'Failed to load verification summary')) }
  loadError.value = errors.join('；')
  loading.value = false
}

function barColor(value: number) {
  if (value >= 12000) return new echarts.graphic.LinearGradient(0, 0, 1, 0, [{ offset: 0, color: '#ff9a6b' }, { offset: 1, color: '#f5563c' }])
  if (value >= 6000) return new echarts.graphic.LinearGradient(0, 0, 1, 0, [{ offset: 0, color: '#ffd166' }, { offset: 1, color: '#ff9838' }])
  return new echarts.graphic.LinearGradient(0, 0, 1, 0, [{ offset: 0, color: '#7fe3c4' }, { offset: 1, color: '#00b581' }])
}
function distOption(big: boolean): echarts.EChartsOption {
  return {
    animationDuration: 700,
    tooltip: {
      trigger: 'item',
      backgroundColor: 'rgba(255,255,255,.92)',
      borderColor: 'rgba(255,255,255,.9)',
      padding: [10, 14],
      textStyle: { color: '#1e293b', fontSize: 12 },
      extraCssText: 'backdrop-filter: blur(10px); border-radius: 10px; box-shadow: 0 12px 30px rgba(15,23,42,.16);',
      formatter: (params: any) =>
        `${fullCity[params.name] ?? params.name}<br/>${t('排放量', 'Emissions')} <b style="color:#e2572b">${Number(params.value).toLocaleString()} tCO₂e</b>`
        + (big ? `<br/><span style="color:#94a3b8;font-size:11px">${t('点击查看该市州专页', 'Click for city detail')}</span>` : '')
    },
    grid: big ? { left: 34, right: 90, top: 26, bottom: 26, containLabel: true } : { left: 4, right: 70, top: 6, bottom: 4, containLabel: true },
    xAxis: { type: 'value', show: false, max: (value: any) => Math.max(1, Math.ceil(value.max * 1.18)) },
    yAxis: {
      type: 'category',
      inverse: true,
      data: distData.value.map((row) => row.city),
      axisLine: { show: false },
      axisTick: { show: false },
      axisLabel: { color: '#475569', fontSize: big ? 13 : 11.5, fontWeight: 600, margin: big ? 14 : 8 }
    },
    series: [{
      type: 'bar',
      barWidth: big ? 18 : 11,
      showBackground: true,
      backgroundStyle: { color: '#f2f6fa', borderRadius: 99 },
      itemStyle: { borderRadius: 99, color: (params: any) => barColor(params.value) },
      label: {
        show: true, position: 'right', distance: big ? 10 : 6,
        formatter: (params: any) => `${Number(params.value).toLocaleString()} tCO₂e`,
        color: '#475569', fontSize: big ? 12 : 10, fontWeight: 600
      },
      data: distData.value.map((row) => row.value)
    }]
  }
}
function renderBar() {
  if (!barRef.value || !distData.value.length) return
  if (!bar) bar = echarts.init(barRef.value)
  bar.setOption(distOption(false), true)
}
function renderZoom() {
  if (!zoomRef.value || !distData.value.length) return
  if (!zoom) zoom = echarts.init(zoomRef.value)
  zoom.setOption(distOption(true), true)
  zoom.off('click')
  zoom.on('click', (params: any) => {
    const full = fullCity[params.name] ?? params.name
    zoomVisible.value = false
    router.push({ name: 'GovCityDetail', params: { name: full } })
  })
}

const zoomVisible = ref(false)
function openZoom() {
  if (distData.value.length) zoomVisible.value = true
}
watch(zoomVisible, async (visible) => {
  if (visible) await nextTick(renderZoom)
  else { zoom?.dispose(); zoom = null }
})
watch(distData, async () => {
  await nextTick()
  if (distData.value.length) renderBar()
  else { bar?.dispose(); bar = null }
})
const resize = () => { bar?.resize(); zoom?.resize() }
watch(locale, () => { renderBar(); renderZoom() })

onMounted(async () => {
  window.addEventListener('resize', resize)
  await loadDashboard()
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  bar?.dispose()
  zoom?.dispose()
})
</script>

<style scoped lang="scss">
.banner-btn { margin-top: 16px; display: flex; gap: 10px; }
.load-error { margin-bottom: 16px; }
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; }
.stat-unavailable { display: flex; flex-direction: column; justify-content: center; gap: 6px; padding: 20px; border: 1px solid var(--qn-border); border-radius: var(--qn-radius); background: var(--qn-card);
  span { font-size: 13px; color: var(--qn-text-2); } strong { font-size: 26px; color: var(--qn-text); } small { font-size: 11.5px; color: var(--qn-text-3); } }
.main-grid { display: grid; grid-template-columns: 3fr 2fr; gap: 16px; }
.chart-box { height: 280px; }
.warning { color: #d99000; }
.dist-card {
  position: relative;
  overflow: hidden;
  cursor: pointer;
  transition: transform 0.25s ease, box-shadow 0.25s ease;
  &::before {
    content: '';
    position: absolute;
    inset: 0;
    pointer-events: none;
    background: radial-gradient(420px 220px at 88% -30%, rgba(0, 209, 255, 0.1), transparent 70%);
  }
  &:hover { transform: translateY(-4px); box-shadow: 0 18px 40px rgba(9, 60, 90, 0.14); }
}
.dist-actions { display: flex; align-items: center; gap: 8px; }
.zoom-btn {
  display: inline-flex; align-items: center; justify-content: center;
  width: 26px; height: 26px; border-radius: 8px; border: 1px solid var(--qn-border);
  background: #fff; color: #00659a; cursor: pointer; transition: all 0.2s ease;
  &:hover { background: #e6f7ff; border-color: #9ad8f5; transform: scale(1.06); }
}
.dd-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; padding-right: 30px; }
.dd-title { font-size: 19px; font-weight: 700; color: var(--qn-text); letter-spacing: 0.5px; }
.dd-sub { font-size: 12px; color: #64748b; margin-top: 5px; }
.dd-tag { flex: none; color: #00659a; background: #e9f7ff; border-color: #bfe6f8; }
.zoom-chart { height: min(56vh, 470px); }
.dd-foot { padding: 2px 10px 6px; font-size: 11.5px; color: #94a3b8; text-align: center; }
:global(.glass-modal) {
  background: linear-gradient(145deg, rgba(226, 240, 248, 0.42), rgba(203, 226, 239, 0.36)) !important;
  backdrop-filter: blur(18px) saturate(125%);
  -webkit-backdrop-filter: blur(18px) saturate(125%);
}
:global(.dist-dialog) {
  border-radius: 22px !important; overflow: hidden; border: 1px solid rgba(255, 255, 255, 0.85);
  background: linear-gradient(160deg, rgba(255, 255, 255, 0.96), rgba(240, 248, 253, 0.9)) !important;
  box-shadow: 0 36px 90px rgba(4, 40, 62, 0.3), inset 0 1px 0 rgba(255, 255, 255, 0.9);
}
:global(.dist-dialog .el-dialog__header) { padding: 22px 26px 4px; margin-right: 0; }
:global(.dist-dialog .el-dialog__body) { padding: 6px 18px 8px; }
.quick-grid-inner { display: grid; grid-template-columns: repeat(5, 1fr); gap: 14px; }
.qk-card { padding: 20px 14px; border-radius: 12px; border: 1px solid var(--qn-border); background: #fbfcfe; cursor: pointer; text-align: center; transition: all 0.2s;
  &:hover { transform: translateY(-3px); box-shadow: var(--qn-shadow); border-color: var(--qn-primary); }
  .qk-name { font-size: 14px; font-weight: 600; color: var(--qn-text); margin-top: 10px; }
  .qk-desc { font-size: 11.5px; color: var(--qn-text-3); margin-top: 4px; } }
@media (max-width: 1100px) { .stat-grid, .main-grid { grid-template-columns: 1fr 1fr; } .quick-grid-inner { grid-template-columns: repeat(2, 1fr); } }
</style>
