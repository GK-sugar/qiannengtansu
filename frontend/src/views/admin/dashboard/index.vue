<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('系统监控看板', 'System Monitoring Dashboard') }}</div>
      <div class="sub">{{ t('展示后端实时采集的服务器指标与审计日志，不展示未接入数据源的模拟趋势', 'Shows real-time server metrics and audit logs collected by backend. No simulated trends for unconnected data sources.') }}</div>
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

    <div v-if="metrics || logsLoaded" class="stat-grid">
      <StatCard
        v-if="metrics"
        :label="t('CPU 使用率', 'CPU Usage')"
        :value="metrics.cpu >= 0 ? metrics.cpu : 0"
        suffix="%"
        icon="Cpu"
        tint="#00d1ff"
        :extra="metrics.cpu >= 0 ? metrics.processors + ' ' + t('核', ' cores') : t('当前系统未提供 CPU 采样', 'Current system does not provide CPU sampling')"
        :animated="false"
      />
      <StatCard
        v-if="metrics"
        :label="t('JVM 内存使用率', 'JVM Memory Usage')"
        :value="metrics.memory"
        suffix="%"
        icon="Coin"
        tint="#00b581"
        :extra="t('已用', 'Used') + ' ' + metrics.memoryUsedMb + ' MB · ' + metrics.jvm"
        :animated="false"
      />
      <StatCard
        v-if="metrics"
        :label="t('磁盘使用率', 'Disk Usage')"
        :value="metrics.disk"
        suffix="%"
        icon="Coin"
        tint="#a06bff"
        :extra="t('已用', 'Used') + ' ' + metrics.diskUsedGb + ' / ' + metrics.diskTotalGb + ' GB'"
        :animated="false"
      />
      <StatCard
        v-if="logsLoaded"
        :label="t('审计日志总量', 'Total Audit Logs')"
        :value="logsTotal"
        icon="Connection"
        tint="#ffb020"
        extra="sys_audit_log"
        :animated="false"
      />
    </div>
    <el-empty v-else-if="!loading" :description="t('暂无真实监控数据，请检查后端服务', 'No real monitoring data. Please check backend service')" />

    <div class="main-grid">
      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('慢接口 TOP5', 'Slow APIs TOP5') }}</h3><span class="dim">{{ t('按最近 200 条审计日志耗时排序', 'Sorted by duration from last 200 audit logs') }}</span></div>
        <el-table :data="slowApis" size="small" :empty-text="t('暂无可统计耗时的接口审计记录', 'No API audit records with measurable duration')">
          <el-table-column prop="api" :label="t('接口', 'API')" min-width="220">
            <template #default="{ row }"><span class="mono">{{ row.api }}</span></template>
          </el-table-column>
          <el-table-column prop="module" :label="t('模块', 'Module')" width="110" />
          <el-table-column prop="duration" :label="t('耗时', 'Duration')" width="100" align="right" />
          <el-table-column :label="t('响应状态', 'Response Status')" width="100">
            <template #default="{ row }">
              <el-tag size="small" round :type="statusTagType(row.status)">{{ row.status ?? '—' }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
        <div class="table-note">{{ t('接口路径、耗时和响应状态均来自后端审计日志；未接入全量 API 调用统计接口。', 'API path, duration and response status all come from backend audit logs. Full API call statistics API not connected.') }}</div>
      </div>

      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('系统事件流', 'System Event Stream') }}</h3><el-tag size="small" round type="info">{{ t('审计日志', 'Audit Logs') }}</el-tag></div>
        <el-timeline v-if="events.length">
          <el-timeline-item v-for="event in events" :key="event.id" :type="event.type" :timestamp="event.time">
            {{ event.text }}
          </el-timeline-item>
        </el-timeline>
        <el-empty v-else :description="t('暂无系统事件', 'No system events')" :image-size="70" />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import request, { unwrapData } from '@/utils/request'
import StatCard from '@/components/StatCard.vue'
import { t } from '@/utils/i18n'

interface Metrics {
  cpu: number
  memory: number
  memoryUsedMb: number
  disk: number
  diskUsedGb: number
  diskTotalGb: number
  processors: number
  jvm: string
}

interface AuditLog {
  id?: number
  realName?: string
  username?: string
  module?: string
  action?: string
  url?: string
  responseStatus?: number | null
  durationMs?: number | null
  operateTime?: string
}

interface AuditPage {
  total: number
  records: AuditLog[]
}

const metrics = ref<Metrics | null>(null)
const logs = ref<AuditLog[]>([])
const logsTotal = ref(0)
const logsLoaded = ref(false)
const loading = ref(true)
const errors = ref<string[]>([])

const slowApis = computed(() => logs.value
  .filter((row) => row.url && typeof row.durationMs === 'number')
  .sort((a, b) => Number(b.durationMs) - Number(a.durationMs))
  .slice(0, 5)
  .map((row) => ({
    api: row.url,
    module: row.module || '—',
    duration: `${row.durationMs} ms`,
    status: row.responseStatus
  })))

const events = computed(() => logs.value.slice(0, 8).map((row, index) => ({
  id: row.id ?? index,
  type: row.responseStatus && row.responseStatus >= 400 ? 'warning' as const : 'primary' as const,
  time: formatTime(row.operateTime),
  text: `${row.realName || row.username || t('未知操作人', 'Unknown Operator')} · ${row.action || row.url || t('系统操作', 'System Operation')}`
})))

function formatTime(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '—'
}

function statusTagType(status?: number | null) {
  if (!status) return 'info' as const
  return status >= 400 ? 'danger' as const : 'success' as const
}

async function loadMetrics() {
  try {
    metrics.value = unwrapData<Metrics>(await request.get('/v1/admin/monitor/metrics'))
  } catch {
    metrics.value = null
    errors.value.push(t('服务器指标加载失败', 'Failed to load server metrics'))
  }
}

async function loadLogs() {
  try {
    const data = unwrapData<AuditPage>(await request.get('/v1/admin/audit-center/logs', {
      params: { page: 1, size: 100 }
    }))
    if (!data || !Array.isArray(data.records)) throw new Error(t('审计日志响应格式不正确', 'Audit log response format is incorrect'))
    logs.value = data.records
    logsTotal.value = Number(data.total) || 0
    logsLoaded.value = true
  } catch {
    logs.value = []
    logsTotal.value = 0
    logsLoaded.value = false
    errors.value.push(t('审计日志加载失败', 'Failed to load audit logs'))
  }
}

onMounted(async () => {
  await Promise.all([loadMetrics(), loadLogs()])
  loading.value = false
})
</script>

<style scoped lang="scss">
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 14px; }
.main-grid { display: grid; grid-template-columns: 3fr 2fr; gap: 16px; margin-top: 16px; }
.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12px; }
.dim { font-size: 11.5px; color: var(--qn-text-3); }
.table-note { margin-top: 10px; font-size: 11.5px; color: var(--qn-text-3); }
.error-alert { margin-bottom: 14px; }
@media (max-width: 1200px) { .stat-grid { grid-template-columns: repeat(2, 1fr); } .main-grid { grid-template-columns: 1fr; } }
</style>
