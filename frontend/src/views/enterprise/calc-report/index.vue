<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">碳排核算与报告</div>
      <div class="sub">活动数据来自后端数据库，核算与哈希存证分别调用真实引擎接口</div>
      <div class="banner-btn">
        <el-button round class="hero-solid" :disabled="!hasReportData" @click="reportVisible = true">查看核算报告</el-button>
      </div>
    </div>

    <el-alert v-if="pageError" class="error-alert" type="error" :closable="false" show-icon
      :title="pageError" />

    <div class="month-bar page-card">
      <span class="bar-label">核算期</span>
      <el-select v-model="month" style="width: 160px" placeholder="暂无核算期" :loading="loading">
        <el-option v-for="item in periods" :key="item" :label="item" :value="item" />
      </el-select>
      <el-divider direction="vertical" />
      <span class="bar-label">产品产量</span>
      <el-input-number v-model="output" :min="0" :step="100" style="width: 130px" controls-position="right" />
      <el-select v-model="outputUnit" style="width: 90px">
        <el-option label="t" value="t" /><el-option label="kWh" value="kwh" />
      </el-select>
      <el-divider direction="vertical" />
      <el-button type="primary" :loading="calculating" :disabled="!month || !output || !activityRows.length" @click="runCalc">运行核算</el-button>
      <el-button :loading="sealing" :disabled="!calcResult" @click="sealCurrent">哈希存证</el-button>
      <el-button plain :disabled="!rows.length" @click="exportDetail"><el-icon><Download /></el-icon>导出明细</el-button>
    </div>

    <div class="stat-grid">
      <StatCard v-if="total != null" label="核算总量" :value="total ?? 0" suffix=" tCO₂e" icon="Odometer" :animated="false" />
      <div v-else class="stat-placeholder"><div class="stat-label">核算总量</div><div class="stat-value">—</div><div class="stat-extra">暂无真实核算数据</div></div>

      <StatCard v-if="intensity != null" label="产品碳强度" :value="intensity ?? 0" :suffix="intensitySuffix" icon="TrendCharts" tint="#00d1ff" :animated="false" />
      <div v-else class="stat-placeholder"><div class="stat-label">产品碳强度</div><div class="stat-value">—</div><div class="stat-extra">填写产量并运行核算</div></div>

      <StatCard v-if="recordCount != null" label="数据记录数" :value="recordCount ?? 0" suffix=" 条" icon="DataLine" tint="#a06bff" :animated="false" />
      <div v-else class="stat-placeholder"><div class="stat-label">数据记录数</div><div class="stat-value">—</div><div class="stat-extra">暂无活动数据</div></div>

      <div class="hash-card">
        <div class="stat-label">核算记录哈希</div>
        <div class="stat-value hash-line">{{ hashText ? hashText.slice(0, 18) + '…' : '待存证' }}</div>
        <div class="stat-extra">{{ sealResult ? `区块 #${sealResult.blockSeq} · 后端 SHA-256 存证` : '仅展示后端返回的存证哈希' }}</div>
      </div>
    </div>

    <div class="chart-row">
      <div class="page-card">
        <div class="page-card-title"><h3>分排放源排放量（tCO₂e）</h3></div>
        <div v-if="rows.length" ref="barRef" class="chart-box"></div>
        <EmptyState v-else title="暂无排放源数据" desc="选择核算期或运行后端核算后展示" />
      </div>
      <div class="page-card">
        <div class="page-card-title"><h3>范围构成占比</h3></div>
        <div v-if="hasScopeData" ref="pieRef" class="chart-box"></div>
        <EmptyState v-else title="暂无范围构成" desc="后端尚未返回范围一至三的核算结果" />
      </div>
    </div>

    <div class="page-card">
      <div class="page-card-title"><h3>核算明细（{{ month || '未选择核算期' }}）</h3></div>
      <el-table :data="rows" size="small" stripe v-loading="loading">
        <el-table-column prop="scope" label="范围" width="90" />
        <el-table-column prop="source" label="排放源" />
        <el-table-column prop="ad" label="活动数据(AD)" />
        <el-table-column prop="ef" label="排放因子(EF)" />
        <el-table-column prop="gwp" label="GWP" width="80" />
        <el-table-column prop="emission" label="排放量 tCO₂e" sortable>
          <template #default="{ row }">{{ row.emission == null ? '—' : row.emission }}</template>
        </el-table-column>
        <el-table-column prop="share" label="占比" width="90">
          <template #default="{ row }"><el-progress :percentage="row.share" :stroke-width="6" /></template>
        </el-table-column>
        <template #empty>
          <EmptyState title="暂无核算明细" desc="当前核算期没有可展示的活动数据" />
        </template>
      </el-table>
    </div>

    <!-- 报告预览弹窗 -->
    <el-dialog v-model="reportVisible" title="碳核算报告预览" width="720px" class="report-dialog">
      <div class="report-preview">
        <div class="rp-head">
          <img src="@/assets/logo/logo.svg" class="rp-logo" />
          <div>
            <div class="rp-title">产品碳足迹核算报告</div>
            <div class="rp-sub">CARBON FOOTPRINT ACCOUNTING REPORT</div>
          </div>
          <el-tag type="info" round>核算期 {{ month || '未选择' }}</el-tag>
        </div>
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="报告主体">{{ auth.user?.orgName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="核算期">{{ month || '—' }}</el-descriptions-item>
          <el-descriptions-item label="功能单位">{{ output ? `${output} ${outputUnit}` : '—' }}</el-descriptions-item>
          <el-descriptions-item label="数据记录">{{ recordCount ?? '—' }} 条</el-descriptions-item>
          <el-descriptions-item label="核算总量">{{ total ?? '—' }} tCO₂e</el-descriptions-item>
          <el-descriptions-item label="产品碳强度">{{ intensity ?? '—' }} {{ intensitySuffix }}</el-descriptions-item>
          <el-descriptions-item label="范围一 / 二 / 三">{{ scopeText }} tCO₂e</el-descriptions-item>
          <el-descriptions-item label="存证哈希"><span class="hash">{{ hashText || '未存证' }}</span></el-descriptions-item>
        </el-descriptions>
        <div class="rp-note">{{ report?.note || '数据来源：后端活动数据与碳核算引擎' }}</div>
      </div>
      <template #footer>
        <el-button @click="reportVisible = false">关闭</el-button>
        <el-button :loading="reportDownloading" @click="downloadReport">生成并下载报告</el-button>
        <el-button type="primary" :loading="calculating || sealing" :disabled="!month || !output || !activityRows.length" @click="runAndSeal">核算并存证</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import { Download } from '@element-plus/icons-vue'
import StatCard from '@/components/StatCard.vue'
import EmptyState from '@/components/EmptyState.vue'
import { useAuthStore } from '@/stores/auth'
import request from '@/utils/request'
import { downloadFileById } from '@/utils/file'

interface ActivityRow {
  id?: number
  orgId?: number
  period: string
  activityName: string
  activityType: string
  quantity: number | string
  unit: string
  factorValue: number | string
  emissionCo2e?: number | string | null
  gwp?: number | string | null
  scope: string
}

interface ReportData {
  period?: string
  total?: number
  scope1?: number
  scope2?: number
  scope3?: number
  intensity?: number
  recordCount?: number
  source?: string
  note?: string
}

interface CalcItemResult {
  activityName: string
  activityType: string
  quantity: number | string
  unit: string
  factorValue: number | string
  scope: string
  emission: number | string
  formula?: string
}

interface CalcResult {
  period?: string
  scope1?: number | string
  scope2?: number | string
  scope3?: number | string
  total?: number | string
  intensity?: number | string
  intensityUnit?: string
  items?: CalcItemResult[]
}

interface SealResult {
  blockSeq?: number
  dataHash?: string
  sealed?: boolean
}

interface ReportRow {
  scope: string
  source: string
  ad: string
  ef: string
  gwp: string | number
  emission: number | null
  share: number
}

const auth = useAuthStore()
const periods = ref<string[]>([])
const month = ref('')
const output = ref<number>()
const outputUnit = ref('t')
const reportVisible = ref(false)
const reportDownloading = ref(false)
const loading = ref(false)
const calculating = ref(false)
const sealing = ref(false)
const pageError = ref('')
const reportError = ref('')
const activityRows = ref<ActivityRow[]>([])
const report = ref<ReportData | null>(null)
const calcResult = ref<CalcResult | null>(null)
const sealResult = ref<SealResult | null>(null)
const hashText = ref('')
const barRef = ref<HTMLElement>()
const pieRef = ref<HTMLElement>()
let barChart: echarts.ECharts | null = null
let pieChart: echarts.ECharts | null = null

const displayedError = computed(() => pageError.value || reportError.value)

const rows = computed<ReportRow[]>(() => {
  let next: Omit<ReportRow, 'share'>[]
  if (calcResult.value?.items?.length) {
    next = calcResult.value.items.map((item) => ({
      scope: '范围' + (item.scope || '—'),
      source: item.activityName,
      ad: `${item.quantity ?? '—'} ${item.unit || ''}`.trim(),
      ef: String(item.factorValue ?? '—'),
      gwp: '—',
      emission: item.emission == null ? null : Number(item.emission) / 1000
    }))
  } else {
    next = activityRows.value.map((item) => ({
      scope: '范围' + (item.scope || '—'),
      source: item.activityName,
      ad: `${item.quantity ?? '—'} ${item.unit || ''}`.trim(),
      ef: String(item.factorValue ?? '—'),
      gwp: item.gwp ?? '—',
      emission: item.emissionCo2e == null ? null : Number(item.emissionCo2e) / 1000
    }))
  }
  const sum = next.reduce((total, row) => total + (row.emission || 0), 0)
  return next.map((row) => ({ ...row, share: sum > 0 ? Math.round((row.emission || 0) / sum * 100) : 0 }))
})

const total = computed<number | null>(() => {
  if (calcResult.value?.total != null) return Number(calcResult.value.total) / 1000
  if (report.value?.total != null) return Number(report.value.total)
  if (!rows.value.length) return null
  return Number(rows.value.reduce((sum, row) => sum + (row.emission || 0), 0).toFixed(2))
})

const intensity = computed<number | null>(() => {
  if (calcResult.value?.intensity != null) return Number(calcResult.value.intensity)
  if (report.value?.intensity != null) return Number(report.value.intensity)
  return null
})
const intensitySuffix = computed(() => calcResult.value?.intensityUnit || 'kgCO₂e/t')
const recordCount = computed<number | null>(() => {
  if (calcResult.value?.items) return calcResult.value.items.length
  if (report.value?.recordCount != null) return Number(report.value.recordCount)
  return activityRows.value.length || null
})

function scopeSum(scope: 1 | 2 | 3): number {
  const key = `scope${scope}` as const
  if (calcResult.value?.[key] != null) return Number(calcResult.value[key]) / 1000
  if (report.value?.[key] != null) return Number(report.value[key])
  return Number(rows.value.filter((row) => row.scope === `范围${scope}`)
    .reduce((sum, row) => sum + (row.emission || 0), 0).toFixed(2))
}

const scopeData = computed(() => [scopeSum(1), scopeSum(2), scopeSum(3)])
const hasScopeData = computed(() => scopeData.value.some((value) => value > 0))
const scopeText = computed(() => scopeData.value.map((value) => value.toLocaleString()).join(' / '))
const hasReportData = computed(() => total.value != null || rows.value.length > 0)

function isCurrentOrg(row: ActivityRow): boolean {
  return row.id != null && (auth.user?.orgId == null || Number(row.orgId) === Number(auth.user.orgId))
}

async function loadPeriods() {
  pageError.value = ''
  try {
    const response: any = await request.get('/v1/enterprise/energy-data/list', { params: { page: 1, size: 200 } })
    const pageData = response?.data
    const rowsFromApi: ActivityRow[] = Array.isArray(pageData?.records) ? pageData.records : Array.isArray(pageData) ? pageData : []
    periods.value = [...new Set(rowsFromApi.filter(isCurrentOrg).map((row) => row.period).filter(Boolean))].sort((a, b) => b.localeCompare(a))
    const latest = periods.value[0] || ''
    if (month.value !== latest) month.value = latest
    else if (latest) await loadPeriod()
  } catch (error: any) {
    periods.value = []
    month.value = ''
    pageError.value = '核算期加载失败：' + (error?.message || '请稍后重试')
  }
}

async function loadPeriod() {
  activityRows.value = []
  report.value = null
  calcResult.value = null
  sealResult.value = null
  hashText.value = ''
  reportError.value = ''
  pageError.value = ''
  if (!month.value) return

  loading.value = true
  const period = month.value
  const [reportResult, activityResult] = await Promise.allSettled([
    request.get('/v1/enterprise/report/' + encodeURIComponent(period)),
    request.get('/v1/enterprise/energy-data/list', { params: { period, page: 1, size: 200 } })
  ])

  let reportReady = false
  if (reportResult.status === 'fulfilled') {
    const data = (reportResult.value as any)?.data
    if (data?.source === 'DB') {
      report.value = data
      reportReady = true
    } else {
      reportError.value = data?.source === 'DEMO' ? '当前核算期暂无真实报告数据' : '后端未返回真实报告数据'
    }
  } else {
    reportError.value = '核算报告加载失败：' + ((reportResult.reason as any)?.message || '请稍后重试')
  }

  if (activityResult.status === 'fulfilled') {
    const pageData = (activityResult.value as any)?.data
    const rowsFromApi: ActivityRow[] = Array.isArray(pageData?.records) ? pageData.records : Array.isArray(pageData) ? pageData : []
    // 报告接口明确降级或失败时不展示活动数据，避免把服务端演示记录当作真实明细。
    activityRows.value = reportReady ? rowsFromApi.filter(isCurrentOrg) : []
  } else {
    pageError.value = '活动数据加载失败：' + ((activityResult.reason as any)?.message || '请稍后重试')
  }
  loading.value = false
}

function buildCalcItems() {
  return activityRows.value.map((row) => ({
    activityType: row.activityType,
    activityName: row.activityName,
    quantity: Number(row.quantity),
    unit: row.unit,
    factorValue: Number(row.factorValue),
    scope: row.scope
  }))
}

async function runCalc(): Promise<boolean> {
  calcResult.value = null
  sealResult.value = null
  hashText.value = ''
  if (!month.value || !output.value || output.value <= 0) {
    ElMessage.warning('请选择核算期并填写大于 0 的产品产量')
    return false
  }
  if (!activityRows.value.length) {
    ElMessage.warning('当前核算期没有可用于核算的活动数据')
    return false
  }
  const hasMissingSource = activityRows.value.some((row) =>
    row.quantity == null || String(row.quantity).trim() === '' ||
    row.factorValue == null || String(row.factorValue).trim() === ''
  )
  const items = buildCalcItems()
  if (hasMissingSource || items.some((item) => !Number.isFinite(item.quantity) || !Number.isFinite(item.factorValue))) {
    ElMessage.warning('活动数据缺少有效的数量或排放因子，请先完善后端数据')
    return false
  }

  calculating.value = true
  try {
    const response: any = await request.post('/v1/enterprise/calc/run', {
      period: month.value,
      output: output.value,
      outputUnit: outputUnit.value,
      items
    })
    if (!response?.data) throw new Error('后端未返回核算结果')
    calcResult.value = response.data
    ElMessage.success('后端核算完成')
    return true
  } catch (error: any) {
    ElMessage.error('核算失败：' + (error?.message || '请稍后重试'))
    return false
  } finally {
    calculating.value = false
  }
}

async function sealCurrent() {
  if (!calcResult.value) {
    ElMessage.warning('请先运行核算，再执行哈希存证')
    return
  }
  sealing.value = true
  try {
    const snapshot = {
      period: month.value,
      orgId: auth.user?.orgId,
      output: output.value,
      outputUnit: outputUnit.value,
      scope1: calcResult.value.scope1,
      scope2: calcResult.value.scope2,
      scope3: calcResult.value.scope3,
      total: calcResult.value.total,
      intensity: calcResult.value.intensity,
      intensityUnit: calcResult.value.intensityUnit,
      items: calcResult.value.items
    }
    const response: any = await request.post('/v1/enterprise/calc/seal', snapshot)
    if (!response?.data?.sealed || !response.data.dataHash) throw new Error('后端未返回有效的存证结果')
    sealResult.value = response.data
    hashText.value = response.data.dataHash
    ElMessage.success('核算快照已写入哈希链')
  } catch (error: any) {
    sealResult.value = null
    hashText.value = ''
    ElMessage.error('存证失败：' + (error?.message || '请稍后重试'))
  } finally {
    sealing.value = false
  }
}

async function runAndSeal() {
  if (await runCalc()) await sealCurrent()
}

function renderCharts() {
  if (!rows.value.length) {
    barChart?.dispose()
    barChart = null
  } else if (barRef.value) {
    barChart = barChart || echarts.init(barRef.value)
    barChart.setOption({
      tooltip: { trigger: 'axis' },
      grid: { left: 10, right: 14, top: 24, bottom: 6, containLabel: true },
      xAxis: { type: 'category', data: rows.value.map((row) => row.source), axisLabel: { color: '#93a1b5', interval: 0 }, axisLine: { lineStyle: { color: '#d8e0ea' } } },
      yAxis: { type: 'value', splitLine: { lineStyle: { color: '#eef2f7' } }, axisLabel: { color: '#93a1b5' } },
      series: [{
        type: 'bar', barWidth: 22, data: rows.value.map((row) => row.emission ?? 0),
        itemStyle: { borderRadius: [6, 6, 0, 0], color: '#00b581' }
      }]
    })
  }

  if (!hasScopeData.value) {
    pieChart?.dispose()
    pieChart = null
  } else if (pieRef.value) {
    pieChart = pieChart || echarts.init(pieRef.value)
    pieChart.setOption({
      tooltip: { trigger: 'item', formatter: '{b}: {c} t ({d}%)' },
      legend: { bottom: 0, textStyle: { color: '#5c6b82' } },
      series: [{
        type: 'pie', radius: ['46%', '70%'], center: ['50%', '48%'],
        itemStyle: { borderRadius: 8, borderColor: '#fff', borderWidth: 3 },
        label: { color: '#5c6b82' },
        data: [
          { value: scopeData.value[0], name: '范围一', itemStyle: { color: '#00b581' } },
          { value: scopeData.value[1], name: '范围二', itemStyle: { color: '#00d1ff' } },
          { value: scopeData.value[2], name: '范围三', itemStyle: { color: '#a06bff' } }
        ]
      }]
    })
  }
}


async function downloadReport() {
  reportDownloading.value = true
  try {
    const response: any = await request.post('/v1/enterprise/report/download', { period: month.value })
    if (response?.code === 0 && response.data?.fileId) {
      await downloadFileById(response.data.fileId, response.data.name)
      hashText.value = response.data.sha256 || ''
      ElMessage.success(`报告已落盘下载（区块 #${response.data.blockSeq} · SHA-256 ${String(response.data.sha256 || '').slice(0, 12)}…）`)
      reportVisible.value = false
    }
  } catch {
    /* 错误提示由拦截器统一弹出 */
  } finally {
    reportDownloading.value = false
  }
}

function exportDetail() {
  if (!rows.value.length) {
    ElMessage.warning('当前没有可导出的核算明细')
    return
  }
  const head = ['范围', '排放源', '活动数据(AD)', '排放因子(EF)', 'GWP', '排放量(tCO₂e)', '占比(%)']
  const body = rows.value.map((row) => [row.scope, row.source, row.ad, row.ef, row.gwp, row.emission ?? '', row.share])
  const csv = '\uFEFF' + [head, ...body].map((row) => row.map((cell) => '"' + String(cell).replace(/"/g, '""') + '"').join(',')).join('\r\n')
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' })
  const anchor = document.createElement('a')
  anchor.href = URL.createObjectURL(blob)
  anchor.download = `核算明细_${month.value || '未选择核算期'}.csv`
  anchor.click()
  URL.revokeObjectURL(anchor.href)
  ElMessage.success('核算明细已导出')
}

watch(month, () => { void loadPeriod() })
watch([output, outputUnit], () => {
  calcResult.value = null
  sealResult.value = null
  hashText.value = ''
})
watch([rows, scopeData], async () => {
  await nextTick()
  renderCharts()
}, { deep: true })

const resize = () => { barChart?.resize(); pieChart?.resize() }
onMounted(() => {
  window.addEventListener('resize', resize)
  void loadPeriods()
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', resize)
  barChart?.dispose()
  pieChart?.dispose()
})
</script>

<style scoped lang="scss">
.banner-btn { margin-top: 14px; }
.error-alert { margin-bottom: 16px; }
.month-bar { display: flex; align-items: center; gap: 12px; font-size: 13px; color: var(--qn-text-2); flex-wrap: wrap; }
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; }
.stat-placeholder { background: var(--qn-card); border: 1px solid var(--qn-border); border-radius: var(--qn-radius); padding: 20px; box-shadow: var(--qn-shadow); }
.stat-placeholder .stat-label { font-size: 13px; color: var(--qn-text-2); margin-bottom: 4px; }
.stat-placeholder .stat-value { font-size: 26px; font-weight: 700; color: var(--qn-text); }
.stat-placeholder .stat-extra { margin-top: 4px; font-size: 12px; color: var(--qn-text-3); }
.chart-row { display: grid; grid-template-columns: 3fr 2fr; gap: 16px; }
.chart-box { height: 300px; }
.report-preview { overflow: visible; }
.rp-head { display: flex; align-items: center; gap: 14px; margin-bottom: 18px;
  .rp-logo { width: 34px; height: 34px; }
  .rp-title { font-size: 17px; font-weight: 700; color: var(--qn-text); }
  .rp-sub { font-size: 10px; color: var(--qn-text-3); letter-spacing: 2px; }
}
.hash { font-family: monospace; font-size: 11px; word-break: break-all; }
.rp-note { margin-top: 14px; font-size: 12px; color: var(--qn-text-3); text-align: center; }
@media (max-width: 1100px) { .stat-grid { grid-template-columns: 1fr 1fr; } .chart-row { grid-template-columns: 1fr; } }
@media (max-width: 640px) {
  .rp-head { flex-wrap: wrap; gap: 10px; }
  .rp-title { font-size: 15px; }
  .rp-head .el-tag { margin-left: 0; }
}
</style>

<style lang="scss">
.hash-card { background: var(--qn-card); border: 1px solid var(--qn-border); border-radius: var(--qn-radius); padding: 20px; box-shadow: var(--qn-shadow); }
.hash-line { font-family: monospace; font-size: 15px; font-weight: 700; color: var(--qn-text); word-break: break-all; }
.hash-card .stat-label { font-size: 13px; color: var(--qn-text-2); margin-bottom: 4px; }
.hash-card .stat-extra { margin-top: 4px; font-size: 12px; color: var(--qn-text-3); }
</style>
