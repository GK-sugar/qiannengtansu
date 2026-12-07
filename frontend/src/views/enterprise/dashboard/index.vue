<template>
  <div class="page">
    <!-- 问候横幅 -->
    <div class="hero-banner">
      <div class="title">{{ t('你好，', 'Hello, ') }}{{ auth.user?.realName || t('企业用户', 'Enterprise User') }}{{ t(' · 今天也是减碳的一天', ' · Another day of carbon reduction') }}</div>
      <div class="sub">{{ auth.user?.orgName || t('当前企业', 'Current Enterprise') }}<template v-if="reportPeriod">{{ t(' ｜ 最近核算期 ', ' | Latest reporting period ') }}{{ reportPeriod }}</template></div>
      <div class="banner-btn">
        <el-button round class="hero-solid" @click="$router.push('/enterprise/data-entry')">{{ t('去填报', 'Go to Report') }}</el-button>
        <el-button round class="hero-ghost" @click="$router.push('/enterprise/ai')">{{ t('问 AI 碳管家', 'Ask AI Carbon Assistant') }}</el-button>
      </div>
    </div>

    <el-alert v-if="pageError" class="error-alert" type="error" :closable="false" show-icon
      :title="pageError" />

    <!-- 指标卡 -->
    <div class="stat-grid">
      <template v-for="card in statCards" :key="card.label">
        <StatCard v-if="card.value != null" :label="card.label" :value="card.value ?? 0" :icon="card.icon"
          :suffix="card.suffix" :tint="card.tint" :extra="card.extra" :decimals="card.decimals" :animated="false" />
        <div v-else class="stat-placeholder">
          <div class="stat-label">{{ card.label }}</div>
          <div class="stat-value">—</div>
          <div class="stat-extra">{{ card.emptyText }}</div>
        </div>
      </template>
    </div>

    <div class="chart-row">
      <!-- 排放趋势 -->
      <div class="page-card chart-card">
        <div class="page-card-title"><h3>{{ t('近期排放趋势（tCO₂e）', 'Recent Emission Trend (tCO₂e)') }}</h3></div>
        <div v-if="trendData.length" ref="trendRef" class="chart-box"></div>
        <EmptyState v-else :title="t('暂无排放趋势', 'No emission trend')" :desc="t('后端尚未返回真实核算报告', 'Backend has not returned real report yet')" />
      </div>
      <!-- 范围构成 -->
      <div class="page-card chart-card">
        <div class="page-card-title"><h3>{{ t('排放范围构成', 'Emission Scope Composition') }}</h3></div>
        <div v-if="pieData.length" ref="pieRef" class="chart-box"></div>
        <EmptyState v-else :title="t('暂无范围构成', 'No scope composition')" :desc="t('后端尚未返回范围一至三数据', 'Backend has not returned Scope 1-3 data yet')" />
      </div>
    </div>

    <div class="bottom-row">
      <!-- 待办 -->
      <div class="page-card">
        <div class="page-card-title">
          <h3>{{ t('待办事项', 'To-do Items') }}</h3>
          <el-button link type="primary" @click="toggleTodoFilter">{{ todoFilter === 'all' ? t('全部', 'All') : t('未读', 'Unread') }}（{{ shownTodos.length }}）</el-button>
        </div>
        <el-timeline v-if="shownTodos.length">
          <el-timeline-item v-for="todo in shownTodos" :key="todo.id" :type="todo.type" :timestamp="todo.time">
            <div class="todo-line">
              <span class="todo-text"><span v-if="todo.unread" class="unread-dot"></span>{{ todo.text }}</span>
              <el-button v-if="todo.link" link type="primary" size="small" @click="$router.push(todo.link)">{{ t('查看', 'View') }}</el-button>
            </div>
          </el-timeline-item>
        </el-timeline>
        <EmptyState v-else :title="t('暂无待办', 'No to-dos')" :desc="t('当前企业没有可展示的真实通知', 'No real notifications to display for the current enterprise')" />
      </div>
      <!-- 排放源排行 -->
      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('排放源排行', 'Emission Sources Ranking') }}</h3><el-tag size="small" round>{{ t('最近核算期', 'Latest Period') }}</el-tag></div>
        <el-table :data="rankData" size="small">
          <el-table-column prop="source" :label="t('排放源', 'Source')" />
          <el-table-column prop="value" :label="t('排放量(tCO₂e)', 'Emission (tCO₂e)')" width="130" sortable />
          <template #empty>
            <EmptyState :title="t('暂无排放源排行', 'No emission ranking')" :desc="t('后端尚未返回真实核算报告', 'Backend has not returned real report yet')" />
          </template>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import StatCard from '@/components/StatCard.vue'
import EmptyState from '@/components/EmptyState.vue'
import { useAuthStore } from '@/stores/auth'
import request from '@/utils/request'
import { locale, t } from '@/utils/i18n'

interface ActivityRow {
  id?: number
  orgId?: number
  period: string
}

interface ReportData {
  period?: string
  total?: number
  intensity?: number
  source?: string
  trend?: Array<{ month: string; value: number }>
  pie?: Array<{ name: string; value: number }>
  rank?: Array<{ source: string; value: number }>
}

interface FinanceProfile {
  orgId?: number
  historyCount?: number
  score?: number
  level?: string
  creditQuotaWan?: number
  applyCount?: number
}

interface NotificationRow {
  id?: number
  userId?: number
  bizType?: string
  title?: string
  content?: string
  readFlag?: number
  createTime?: string
}

interface Todo {
  id: number
  text: string
  type: 'primary' | 'success' | 'warning' | 'danger' | 'info'
  time: string
  unread: boolean
  link?: string
}

const auth = useAuthStore()
const pageError = ref('')
const reportPeriod = ref('')
const report = ref<ReportData | null>(null)
const finance = ref<FinanceProfile | null>(null)
const notifications = ref<NotificationRow[]>([])
const trendRef = ref<HTMLElement>()
const pieRef = ref<HTMLElement>()
let trendChart: echarts.ECharts | null = null
let pieChart: echarts.ECharts | null = null

const trendData = computed(() => report.value?.source === 'DB' ? report.value.trend || [] : [])
const pieData = computed(() => report.value?.source === 'DB' ? report.value.pie || [] : [])
const rankData = computed(() => report.value?.source === 'DB' ? report.value.rank || [] : [])

const statCards = computed(() => [
  {
    label: t('最近核算期碳排放（tCO₂e）', 'Latest Period Emission (tCO₂e)'), value: report.value?.total ?? null, suffix: ' t', icon: 'Odometer',
    tint: '#00b581', decimals: 2, extra: reportPeriod.value || t('暂无真实报告', 'No real report yet'), emptyText: t('暂无真实核算报告', 'No real report yet')
  },
  {
    label: t('产品碳强度', 'Product Carbon Intensity'), value: report.value?.intensity ?? null, suffix: ' kgCO₂e/t', icon: 'TrendCharts',
    tint: '#00d1ff', decimals: 4, extra: reportPeriod.value || t('暂无真实报告', 'No real report yet'), emptyText: t('暂无真实核算报告', 'No real report yet')
  },
  {
    label: t('护照申请', 'Passport Applications'), value: finance.value?.applyCount ?? null, suffix: ' 本', icon: 'Stamp',
    tint: '#a06bff', decimals: 0, extra: t('来自企业信誉档案', 'From enterprise credit profile'), emptyText: t('暂无真实企业档案', 'No enterprise profile yet')
  },
  {
    label: t('绿色金融信誉分', 'Green Finance Credit Score'), value: finance.value?.score ?? null, suffix: ' 分', icon: 'Money',
    tint: '#ffb020', decimals: 0,
    extra: finance.value?.level ? `${finance.value.level} ${t('级 · 预授信 ', '· Pre-credit ')}${Number(finance.value.creditQuotaWan || 0).toLocaleString()} ${t('万', '10k')}` : '',
    emptyText: t('暂无真实金融数据', 'No finance data yet')
  }
])

const todoLinks: Record<string, string> = {
  REVIEW: '/enterprise/data-entry',
  INSPECTION: '/enterprise/rectify',
  PASSPORT: '/enterprise/footprint',
  PACKAGE: '/enterprise/export',
  FACTOR: '/enterprise/data-entry',
  RECTIFY: '/enterprise/rectify',
  FINANCE: '/enterprise/finance'
}
const todoTypes: Record<string, Todo['type']> = {
  REVIEW: 'warning', INSPECTION: 'danger', PASSPORT: 'success', PACKAGE: 'primary',
  FACTOR: 'info', RECTIFY: 'danger', FINANCE: 'primary'
}

const todos = computed<Todo[]>(() => notifications.value.map((item) => ({
  id: Number(item.id),
  text: item.title || item.content || t('业务通知', 'Business Notification'),
  type: todoTypes[item.bizType || ''] || 'primary',
  time: formatTime(item.createTime),
  unread: item.readFlag === 0,
  link: todoLinks[item.bizType || '']
})))
const todoFilter = ref<'all' | 'unread'>('all')
const shownTodos = computed(() => todoFilter.value === 'unread' ? todos.value.filter((todo) => todo.unread) : todos.value)

function formatTime(value?: string): string {
  if (!value) return ''
  return value.replace('T', ' ').slice(0, 16)
}

function toggleTodoFilter() {
  todoFilter.value = todoFilter.value === 'all' ? 'unread' : 'all'
}

function isCurrentOrg(row: ActivityRow): boolean {
  return row.id != null && (auth.user?.orgId == null || Number(row.orgId) === Number(auth.user.orgId))
}

async function loadDashboard() {
  pageError.value = ''
  report.value = null
  finance.value = null
  notifications.value = []
  reportPeriod.value = ''

  let period = ''
  try {
    const response: any = await request.get('/v1/enterprise/energy-data/list', { params: { page: 1, size: 200 } })
    const pageData = response?.data
    const rows: ActivityRow[] = Array.isArray(pageData?.records) ? pageData.records : Array.isArray(pageData) ? pageData : []
    period = [...new Set(rows.filter(isCurrentOrg).map((row) => row.period).filter(Boolean))].sort((a, b) => b.localeCompare(a))[0] || ''
  } catch (error: any) {
    pageError.value = t('核算期加载失败：', 'Failed to load period: ') + (error?.message || t('请稍后重试', 'Please try again later'))
  }

  const requests: Promise<any>[] = [
    request.get('/v1/enterprise/finance/profile'),
    request.get('/v1/notify/list', { params: { page: 1, size: 20 } })
  ]
  if (period) requests.unshift(request.get('/v1/enterprise/report/' + encodeURIComponent(period)))
  const results = await Promise.allSettled(requests)
  let index = 0

  if (period) {
    const result = results[index++]
    if (result.status === 'fulfilled') {
      const data = result.value?.data
      if (data?.source === 'DEMO') {
        pageError.value = t('当前核算期暂无真实报告数据', 'No real report data for current period')
      } else if (data?.source === 'DB') {
        report.value = data
        reportPeriod.value = data.period || period
      }
    } else {
      pageError.value = t('核算报告加载失败：', 'Failed to load report: ') + ((result.reason as any)?.message || t('请稍后重试', 'Please try again later'))
    }
  }

  const financeResult = results[index++]
  if (financeResult.status === 'fulfilled') {
    const data = financeResult.value?.data
    // 后端异常降级 profile 不带 orgId；没有活动数据时也不展示默认评分。
    finance.value = data?.orgId != null && Number(data.historyCount) > 0 ? data : null
  }

  const notificationResult = results[index]
  if (notificationResult.status === 'fulfilled') {
    const pageData = notificationResult.value?.data
    const rows: NotificationRow[] = Array.isArray(pageData?.records) ? pageData.records : Array.isArray(pageData) ? pageData : []
    // 后端演示通知没有持久化 id，不进入待办列表。
    notifications.value = rows.filter((row) => row.id != null)
  }
}

function renderCharts() {
  if (!trendData.value.length) {
    trendChart?.dispose()
    trendChart = null
  } else if (trendRef.value) {
    trendChart = trendChart || echarts.init(trendRef.value)
    trendChart.setOption({
      tooltip: { trigger: 'axis' },
      grid: { left: 10, right: 14, top: 24, bottom: 6, containLabel: true },
      xAxis: { type: 'category', data: trendData.value.map((item) => item.month), axisLine: { lineStyle: { color: '#d8e0ea' } }, axisLabel: { color: '#93a1b5' } },
      yAxis: { type: 'value', splitLine: { lineStyle: { color: '#eef2f7' } }, axisLabel: { color: '#93a1b5' } },
      series: [{
        name: t('碳排放', 'Emission'), type: 'line', smooth: true, data: trendData.value.map((item) => item.value),
        itemStyle: { color: '#00b581' }, areaStyle: { opacity: 0.12, color: '#00b581' }
      }]
    })
  }

  if (!pieData.value.length) {
    pieChart?.dispose()
    pieChart = null
  } else if (pieRef.value) {
    pieChart = pieChart || echarts.init(pieRef.value)
    pieChart.setOption({
      tooltip: { trigger: 'item', formatter: '{b}: {c} t ({d}%)' },
      legend: { bottom: 0, textStyle: { color: '#5c6b82' } },
      series: [{
        type: 'pie', radius: ['48%', '72%'], center: ['50%', '44%'],
        itemStyle: { borderRadius: 8, borderColor: '#fff', borderWidth: 3 },
        label: { color: '#5c6b82', formatter: '{b}\n{d}%' },
        data: pieData.value.map((item, index) => ({
          value: item.value, name: item.name,
          itemStyle: { color: ['#00b581', '#00d1ff', '#a06bff'][index % 3] }
        }))
      }]
    })
  }
}

watch([trendData, pieData], async () => {
  await nextTick()
  renderCharts()
}, { deep: true })

const resize = () => { trendChart?.resize(); pieChart?.resize() }
// 语言切换后重绘已渲染图表
watch(locale, () => { renderCharts() })

onMounted(() => {
  window.addEventListener('resize', resize)
  void loadDashboard()
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  trendChart?.dispose()
  pieChart?.dispose()
})
</script>

<style scoped lang="scss">
.banner-btn { margin-top: 16px; display: flex; gap: 10px; }
.error-alert { margin-bottom: 16px; }
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; }
.stat-placeholder { background: var(--qn-card); border: 1px solid var(--qn-border); border-radius: var(--qn-radius); padding: 20px; box-shadow: var(--qn-shadow); }
.stat-placeholder .stat-label { font-size: 13px; color: var(--qn-text-2); margin-bottom: 4px; }
.stat-placeholder .stat-value { font-size: 26px; font-weight: 700; color: var(--qn-text); }
.stat-placeholder .stat-extra { margin-top: 4px; font-size: 12px; color: var(--qn-text-3); }
.chart-row { display: grid; grid-template-columns: 3fr 2fr; gap: 16px; }
.chart-box { height: 320px; }
.bottom-row { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; }
.todo-line { display: flex; align-items: center; justify-content: space-between; font-size: 13.5px; color: var(--qn-text); }
.todo-text { display: inline-flex; align-items: flex-start; gap: 7px; }
.unread-dot { width: 7px; height: 7px; border-radius: 50%; background: #ff5f56; margin-top: 6px; flex-shrink: 0; }
@media (max-width: 1100px) {
  .stat-grid { grid-template-columns: 1fr 1fr; }
  .chart-row, .bottom-row { grid-template-columns: 1fr; }
}
</style>
