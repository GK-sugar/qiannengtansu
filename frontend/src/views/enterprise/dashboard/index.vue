<template>
  <div class="page">
    <!-- 问候横幅 -->
    <div class="hero-banner">
      <div class="title">你好，{{ auth.user?.realName || '企业用户' }} · 今天也是减碳的一天</div>
      <div class="sub">{{ auth.user?.orgName || '当前企业' }}<template v-if="reportPeriod"> ｜ 最近核算期 {{ reportPeriod }}</template></div>
      <div class="banner-btn">
        <el-button round class="hero-solid" @click="$router.push('/enterprise/data-entry')">去填报</el-button>
        <el-button round class="hero-ghost" @click="$router.push('/enterprise/ai')">问 AI 碳管家</el-button>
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
        <div class="page-card-title"><h3>近期排放趋势（tCO₂e）</h3></div>
        <div v-if="trendData.length" ref="trendRef" class="chart-box"></div>
        <EmptyState v-else title="暂无排放趋势" desc="后端尚未返回真实核算报告" />
      </div>
      <!-- 范围构成 -->
      <div class="page-card chart-card">
        <div class="page-card-title"><h3>排放范围构成</h3></div>
        <div v-if="pieData.length" ref="pieRef" class="chart-box"></div>
        <EmptyState v-else title="暂无范围构成" desc="后端尚未返回范围一至三数据" />
      </div>
    </div>

    <div class="bottom-row">
      <!-- 待办 -->
      <div class="page-card">
        <div class="page-card-title">
          <h3>待办事项</h3>
          <el-button link type="primary" @click="toggleTodoFilter">{{ todoFilter === 'all' ? '全部' : '未读' }}（{{ shownTodos.length }}）</el-button>
        </div>
        <el-timeline v-if="shownTodos.length">
          <el-timeline-item v-for="todo in shownTodos" :key="todo.id" :type="todo.type" :timestamp="todo.time">
            <div class="todo-line">
              <span class="todo-text"><span v-if="todo.unread" class="unread-dot"></span>{{ todo.text }}</span>
              <el-button v-if="todo.link" link type="primary" size="small" @click="$router.push(todo.link)">查看</el-button>
            </div>
          </el-timeline-item>
        </el-timeline>
        <EmptyState v-else title="暂无待办" desc="当前企业没有可展示的真实通知" />
      </div>
      <!-- 排放源排行 -->
      <div class="page-card">
        <div class="page-card-title"><h3>排放源排行</h3><el-tag size="small" round>最近核算期</el-tag></div>
        <el-table :data="rankData" size="small">
          <el-table-column prop="source" label="排放源" />
          <el-table-column prop="value" label="排放量(tCO₂e)" width="130" sortable />
          <template #empty>
            <EmptyState title="暂无排放源排行" desc="后端尚未返回真实核算报告" />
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

const months = ['24-11', '24-12', '25-01', '25-02', '25-03', '25-04', '25-05', '25-06', '25-07', '25-08', '25-09', '25-10']
const coalSeries = [7120, 6890, 7550, 7210, 7980, 8120, 7860, 8350, 7920, 7660, 7420, 7550]
const powerSeries = [3860, 3750, 4020, 4150, 4360, 4480, 4310, 4590, 4620, 4510, 4580, 4730]
const transSeries = [460, 520, 510, 580, 620, 660, 610, 680, 650, 640, 630, 584]

const todos = [
  { id: 1, text: '2026 年 10 月活动数据填报待提交', action: '去填报', link: '/enterprise/data-entry', type: 'primary', time: '截止 11-30', unread: true },
  { id: 2, text: '化验单 BH-1029 微信小程序上传待确认', action: '去确认', link: '/enterprise/lab-report', type: 'warning', time: '今天 10:30', unread: true },
  { id: 3, text: '供应商「贵州中煤供应链」资质即将过期', action: '去处理', link: '/enterprise/supply', type: 'danger', time: '剩余 12 天', unread: false },
  { id: 4, text: '护照 QN-PP-2026-0008 已进入国际复核', link: '/enterprise/passport', type: 'success', time: '09-28', unread: false },
  { id: 5, text: '整改通知单 QN-ZG-2026-021 待提交整改证据', action: '去整改', link: '/enterprise/rectify', type: 'danger', time: '截止 11-25', unread: true },
  { id: 6, text: '暂无在途运单，可规划真实公路路线后新建运单', action: '去规划', link: '/enterprise/logistics', type: 'warning', time: '实时', unread: true },
  { id: 7, text: 'CBAM-2026Q2 数据包已签发，可下载正式版', action: '去下载', link: '/enterprise/export', type: 'success', time: '10-12', unread: false },
  { id: 8, text: '绿色信贷申请待补充三季度财务报表', action: '去补充', link: '/enterprise/finance', type: 'primary', time: '截止 11-28', unread: false }
]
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
    pageError.value = '核算期加载失败：' + (error?.message || '请稍后重试')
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
        pageError.value = '当前核算期暂无真实报告数据'
      } else if (data?.source === 'DB') {
        report.value = data
        reportPeriod.value = data.period || period
      }
    } else {
      pageError.value = '核算报告加载失败：' + ((result.reason as any)?.message || '请稍后重试')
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
        name: '碳排放', type: 'line', smooth: true, data: trendData.value.map((item) => item.value),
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
