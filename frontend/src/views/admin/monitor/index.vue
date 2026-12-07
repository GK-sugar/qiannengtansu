<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('系统运行与接口监控', 'System Operation & API Monitoring') }}</div>
      <div class="sub">{{ t('服务器指标由后端实时采集；负载曲线仅记录本页真实刷新结果，接口统计来自审计日志', 'Server metrics collected by backend in real time. Load curve only records real refresh results on this page. API stats come from audit logs.') }}</div>
      <div class="banner-actions">
        <el-button :icon="Refresh" :loading="refreshing" @click="refresh">{{ t('刷新真实指标', 'Refresh Real Metrics') }}</el-button>
      </div>
    </div>

    <el-alert
      v-for="item in errors"
      :key="item"
      class="error-alert"
      :title="item"
      type="error"
      show-icon
      :closable="false"
    />

    <div v-if="metrics" class="stat-grid">
      <StatCard
        :label="t('CPU 使用率', 'CPU Usage')"
        :value="metrics.cpu >= 0 ? metrics.cpu : 0"
        suffix="%"
        icon="Cpu"
        tint="#00b581"
        :trend="cpuTrend"
        :trend-type="cpuTrendDirection"
        :extra="metrics.cpu >= 0 ? metrics.processors + ' ' + t('核', ' cores') : t('当前系统未提供 CPU 采样', 'Current system does not provide CPU sampling')"
        :animated="false"
      />
      <StatCard
        :label="t('JVM 内存使用率', 'JVM Memory Usage')"
        :value="metrics.memory"
        suffix="%"
        icon="Memory"
        tint="#4da3ff"
        :extra="t('已用', 'Used') + ' ' + metrics.memoryUsedMb + ' MB'"
        :animated="false"
      />
      <StatCard
        :label="t('磁盘使用率', 'Disk Usage')"
        :value="metrics.disk"
        suffix="%"
        icon="Coin"
        tint="#a06bff"
        :extra="t('已用', 'Used') + ' ' + metrics.diskUsedGb + ' / ' + metrics.diskTotalGb + ' GB'"
        :animated="false"
      />
      <StatCard
        :label="t('服务运行时长', 'Service Uptime')"
        :value="uptimeHours"
        :suffix="t(' 小时', ' hrs')"
        icon="Timer"
        tint="#ffb020"
        :extra="metrics.jvm"
        :decimals="1"
        :animated="false"
      />
    </div>
    <el-empty v-else-if="!metricsLoading && !refreshing" :description="t('暂无真实服务器指标', 'No real server metrics')" />

    <div class="chart-grid">
      <div class="page-card chart-card">
        <div class="page-card-title">
          <h3>{{ t('服务器负载趋势', 'Server Load Trend') }}</h3>
          <el-tag size="small" round type="info">{{ t('本页实际采样', 'Page real sampling') }} {{ samples.length }} {{ t('次', ' times') }}</el-tag>
        </div>
        <div ref="loadRef" class="chart"></div>
        <el-empty v-if="!samples.length" class="chart-empty" :description="t('暂无真实采样数据', 'No real sampling data')" :image-size="70" />
      </div>

      <div class="page-card session-card">
        <div class="page-card-title">
          <h3>{{ t('在线会话', 'Online Sessions') }}</h3>
          <el-tag size="small" round type="success">{{ sessions.length }} {{ t('人', 'users') }}</el-tag>
        </div>
        <el-table :data="sessions" size="small" max-height="250" :empty-text="t('最近 30 分钟无活跃会话', 'No active sessions in the last 30 minutes')">
          <el-table-column prop="username" :label="t('账号', 'Account')" width="120"><template #default="{ row }"><span class="mono">{{ row.username }}</span></template></el-table-column>
          <el-table-column prop="real_name" :label="t('姓名', 'Name')" width="100" />
          <el-table-column prop="org_name" :label="t('机构', 'Organization')" min-width="140" show-overflow-tooltip />
          <el-table-column :label="t('最近活跃', 'Last Active')" width="150">
            <template #default="{ row }">{{ formatSessionTime(row.last_active_time) }}</template>
          </el-table-column>
        </el-table>
        <div class="dim-note"><el-icon><InfoFilled /></el-icon>{{ t('按 JWT 最近活跃时间统计（30 分钟窗口），不伪造会话。', 'Based on latest JWT activity within 30 minutes. No simulated sessions.') }}</div>
      </div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('接口调用统计', 'API Call Statistics') }}</h3>
        <el-button size="small" plain :loading="logsLoading" @click="loadAuditLogs">{{ t('刷新审计统计', 'Refresh Audit Stats') }}</el-button>
      </div>
      <el-table :data="apiStats" size="small" v-loading="logsLoading" :empty-text="t('暂无接口审计记录', 'No API audit records')">
        <el-table-column prop="path" :label="t('接口路径', 'API Path')" min-width="260">
          <template #default="{ row }"><span class="mono">{{ row.path }}</span></template>
        </el-table-column>
        <el-table-column prop="module" :label="t('模块', 'Module')" width="120" />
        <el-table-column prop="calls" :label="t('审计样本内调用', 'Calls in Audit Sample')" width="130" align="right" />
        <el-table-column prop="avg" :label="t('平均耗时', 'Avg Duration')" width="110" align="right" />
        <el-table-column :label="t('最近响应状态', 'Recent Response Status')" width="130">
          <template #default="{ row }">
            <el-tag size="small" round :type="statusTagType(row.status)">{{ row.status ?? '—' }}</el-tag>
          </template>
        </el-table-column>
      </el-table>
      <div class="table-note">{{ t('统计范围为最近 200 条 sys_audit_log，仅用于审计样本分析，不代表全量 QPS。', 'Stats are from last 200 sys_audit_log entries, for audit sample analysis only. Not full QPS.') }}</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { InfoFilled, Refresh } from '@element-plus/icons-vue'
import request, { unwrapData } from '@/utils/request'
import StatCard from '@/components/StatCard.vue'
import { locale, t } from '@/utils/i18n'

interface Metrics {
  cpu: number
  memory: number
  memoryUsedMb: number
  disk: number
  diskUsedGb: number
  diskTotalGb: number
  uptimeSec: number
  jvm: string
  processors: number
  collectedAt?: string
}

interface AuditLog {
  id?: number
  module?: string
  url?: string
  responseStatus?: number | null
  durationMs?: number | null
  operateTime?: string
}

interface AuditPage {
  total: number
  records: AuditLog[]
}

interface Sample {
  time: string
  cpu: number | null
  memory: number | null
}

interface SessionRow {
  id: number
  username: string
  real_name?: string
  org_name?: string
  user_type?: string
  last_active_time?: string
}

const metrics = ref<Metrics | null>(null)
const samples = ref<Sample[]>([])
const logs = ref<AuditLog[]>([])
const sessions = ref<SessionRow[]>([])
const metricsLoading = ref(false)
const logsLoading = ref(false)
const refreshing = ref(false)
const errors = ref<string[]>([])

const loadRef = ref<HTMLDivElement>()
let loadChart: echarts.ECharts | null = null

const uptimeHours = computed(() => metrics.value ? Number((metrics.value.uptimeSec / 3600).toFixed(1)) : 0)
const cpuTrend = computed(() => {
  if (samples.value.length < 2) return ''
  const previous = samples.value[samples.value.length - 2].cpu
  const current = samples.value[samples.value.length - 1].cpu
  if (previous === null || current === null) return ''
  const diff = current - previous
  return `${diff >= 0 ? '+' : ''}${diff.toFixed(1)}%`
})
const cpuTrendDirection = computed<'up' | 'down'>(() => {
  if (samples.value.length < 2) return 'down'
  return Number(samples.value[samples.value.length - 1].cpu) >= Number(samples.value[samples.value.length - 2].cpu) ? 'up' : 'down'
})

const apiStats = computed(() => {
  const grouped = new Map<string, { path: string; module: string; calls: number; durationTotal: number; durationCount: number; status: number | null }>()
  for (const row of logs.value) {
    if (!row.url) continue
    const key = row.url
    if (!grouped.has(key)) {
      grouped.set(key, {
        path: row.url,
        module: row.module || '—',
        calls: 0,
        durationTotal: 0,
        durationCount: 0,
        status: row.responseStatus ?? null
      })
    }
    const item = grouped.get(key)!
    item.calls += 1
    if (typeof row.durationMs === 'number') {
      item.durationTotal += row.durationMs
      item.durationCount += 1
    }
  }
  return [...grouped.values()]
    .map((item) => ({
      ...item,
      avg: item.durationCount ? `${(item.durationTotal / item.durationCount).toFixed(1)} ms` : '—'
    }))
    .sort((a, b) => b.calls - a.calls || parseFloat(b.avg) - parseFloat(a.avg) || 0)
    .slice(0, 10)
})

function formatSampleTime(value?: string) {
  if (!value) return new Date().toLocaleTimeString('zh-CN', { hour12: false })
  return String(value).replace('T', ' ').slice(11, 19)
}

function statusTagType(status?: number | null) {
  if (!status) return 'info' as const
  return status >= 400 ? 'danger' as const : 'success' as const
}

function updateLoadChart() {
  if (!loadChart) return
  loadChart.setOption({
    grid: { left: 42, right: 14, top: 30, bottom: 28 },
    tooltip: { trigger: 'axis' },
    legend: { data: [t('CPU', 'CPU'), t('内存', 'Memory')], right: 8, top: 0, itemWidth: 12 },
    xAxis: {
      type: 'category',
      data: samples.value.map((item) => item.time),
      boundaryGap: false,
      axisLabel: { fontSize: 10, color: '#93a1b5' }
    },
    yAxis: {
      type: 'value',
      max: 100,
      axisLabel: { fontSize: 10, color: '#93a1b5', formatter: '{value}%' },
      splitLine: { lineStyle: { color: '#edf1f6' } }
    },
    series: samples.value.length ? [
      { name: t('CPU', 'CPU'), type: 'line', smooth: true, data: samples.value.map((item) => item.cpu), symbol: 'none', lineStyle: { width: 2, color: '#00b581' }, areaStyle: { color: 'rgba(0,181,129,0.12)' } },
      { name: t('内存', 'Memory'), type: 'line', smooth: true, data: samples.value.map((item) => item.memory), symbol: 'none', lineStyle: { width: 2, color: '#4da3ff' }, areaStyle: { color: 'rgba(77,163,255,0.10)' } }
    ] : []
  }, true)
}

async function loadMetrics(showSuccess = false) {
  metricsLoading.value = true
  try {
    const data = unwrapData<Metrics>(await request.get('/v1/admin/monitor/metrics'))
    if (!data) throw new Error(t('监控指标响应为空', 'Monitoring metrics response is empty'))
    metrics.value = data
    samples.value.push({
      time: formatSampleTime(data.collectedAt),
      cpu: Number.isFinite(data.cpu) && data.cpu >= 0 ? data.cpu : null,
      memory: Number.isFinite(data.memory) ? data.memory : null
    })
    if (samples.value.length > 30) samples.value.shift()
    updateLoadChart()
    if (showSuccess) ElMessage.success(t('已从后端刷新真实指标', 'Real metrics refreshed from backend'))
  } catch {
    errors.value = [t('服务器指标加载失败，保留已有真实采样', 'Failed to load server metrics, keeping existing real samples')]
    if (showSuccess) ElMessage.error(t('服务器指标刷新失败', 'Server metrics refresh failed'))
  } finally {
    metricsLoading.value = false
  }
}

async function loadAuditLogs() {
  logsLoading.value = true
  try {
    const data = unwrapData<AuditPage>(await request.get('/v1/admin/audit-center/logs', {
      params: { page: 1, size: 100 }
    }))
    if (!data || !Array.isArray(data.records)) throw new Error(t('审计日志响应格式不正确', 'Audit log response format is incorrect'))
    logs.value = data.records
  } catch {
    logs.value = []
    errors.value = [t('接口审计统计加载失败', 'Failed to load API audit stats')]
  } finally {
    logsLoading.value = false
  }
}

async function loadSessions() {
  try {
    const res = await request.get('/v1/admin/monitor/sessions') as { data?: SessionRow[] }
    sessions.value = Array.isArray(res?.data) ? res.data : []
  } catch {
    sessions.value = []
  }
}

function formatSessionTime(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '—'
}

async function refresh() {
  refreshing.value = true
  errors.value = []
  await Promise.all([loadMetrics(true), loadAuditLogs(), loadSessions()])
  refreshing.value = false
}

const resize = () => loadChart?.resize()

watch(locale, () => { updateLoadChart() })

onMounted(async () => {
  await nextTick()
  loadChart = echarts.init(loadRef.value!)
  updateLoadChart()
  window.addEventListener('resize', resize)
  await refresh()
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  loadChart?.dispose()
})
</script>

<style scoped lang="scss">
.banner-actions { margin-top: 14px; display: flex; gap: 10px; }
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; }
.chart-grid { display: grid; grid-template-columns: 1.4fr 1fr; gap: 16px; margin: 16px 0; }
.chart-card, .session-card { position: relative; min-height: 320px; }
.chart { height: 260px; }
.chart-empty { position: absolute; inset: 52px 0 0; display: grid; place-items: center; pointer-events: none; }
.session-card { display: flex; flex-direction: column; }
.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12px; color: #4d6c89; }
.dim-note { margin-top: auto; font-size: 11px; color: var(--qn-text-3); display: flex; align-items: flex-start; gap: 5px; line-height: 1.6; }
.table-note { margin-top: 10px; font-size: 11.5px; color: var(--qn-text-3); }
.error-alert { margin-bottom: 14px; }
@media (max-width: 1100px) { .stat-grid, .chart-grid { grid-template-columns: 1fr 1fr; } }
@media (max-width: 760px) { .stat-grid, .chart-grid { grid-template-columns: 1fr; } }
</style>
