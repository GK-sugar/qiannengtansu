<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('碳排核算与报告', 'Carbon Accounting & Report') }}</div>
      <div class="sub">{{ t('活动数据来自后端数据库，核算与哈希存证分别调用真实引擎接口', 'Activity data from backend DB; accounting and hash notarization call real engine APIs') }}</div>
      <div class="banner-btn">
        <el-button round class="hero-solid" :disabled="!hasReportData" @click="reportVisible = true">{{ t('查看核算报告', 'View Accounting Report') }}</el-button>
      </div>
    </div>

    <el-alert v-if="pageError" class="error-alert" type="error" :closable="false" show-icon
      :title="pageError" />

    <div class="month-bar page-card">
      <span class="bar-label">{{ t('核算期', 'Reporting Period') }}</span>
      <el-select v-model="month" style="width: 160px" :placeholder="t('暂无核算期', 'No period')" :loading="loading">
        <el-option v-for="item in periods" :key="item" :label="item" :value="item" />
      </el-select>
      <el-divider direction="vertical" />
      <span class="bar-label">{{ t('产品', 'Product') }}</span>
      <el-select v-model="productId" style="width: 190px" :placeholder="t('请选择产品', 'Select product')" :loading="productsLoading" @change="onProductChange">
        <el-option v-for="item in products" :key="item.id" :label="item.product_name" :value="item.id" />
      </el-select>
      <el-divider direction="vertical" />
      <span class="bar-label">{{ t('产品产量', 'Product Output') }}</span>
      <el-input-number v-model="output" :min="0" :step="100" style="width: 130px" controls-position="right" />
      <el-select v-model="outputUnit" style="width: 90px">
        <el-option label="t" value="t" /><el-option label="kWh" value="kwh" />
      </el-select>
      <el-divider direction="vertical" />
      <el-button type="primary" :loading="calculating" :disabled="!month || !output || !activityRows.length" @click="runCalc">{{ t('运行核算', 'Run Accounting') }}</el-button>
      <el-button :loading="sealing" :disabled="!calcResult" @click="sealCurrent">{{ t('哈希存证', 'Hash Notarization') }}</el-button>
      <el-button plain :disabled="!rows.length" @click="exportDetail"><el-icon><Download /></el-icon>{{ t('导出明细', 'Export Detail') }}</el-button>
    </div>

    <div class="stat-grid">
      <StatCard v-if="total != null" :label="t('核算总量', 'Total Emission')" :value="total ?? 0" suffix=" tCO₂e" icon="Odometer" :animated="false" />
      <div v-else class="stat-placeholder"><div class="stat-label">{{ t('核算总量', 'Total Emission') }}</div><div class="stat-value">—</div><div class="stat-extra">{{ t('暂无真实核算数据', 'No real accounting data') }}</div></div>

      <StatCard v-if="intensity != null" :label="t('产品碳强度', 'Product Carbon Intensity')" :value="intensity ?? 0" :suffix="intensitySuffix" icon="TrendCharts" tint="#00d1ff" :animated="false" />
      <div v-else class="stat-placeholder"><div class="stat-label">{{ t('产品碳强度', 'Product Carbon Intensity') }}</div><div class="stat-value">—</div><div class="stat-extra">{{ t('填写产量并运行核算', 'Enter output and run accounting') }}</div></div>

      <StatCard v-if="recordCount != null" :label="t('数据记录数', 'Data Records')" :value="recordCount ?? 0" :suffix="t(' 条', ' records')" icon="DataLine" tint="#a06bff" :animated="false" />
      <div v-else class="stat-placeholder"><div class="stat-label">{{ t('数据记录数', 'Data Records') }}</div><div class="stat-value">—</div><div class="stat-extra">{{ t('暂无活动数据', 'No activity data') }}</div></div>

      <div class="hash-card">
        <div class="stat-label">{{ t('核算记录哈希', 'Accounting Hash') }}</div>
        <div class="stat-value hash-line">{{ hashText ? hashText.slice(0, 18) + '…' : t('待存证', 'Pending') }}</div>
        <div class="stat-extra">{{ sealResult ? `Block #${sealResult.blockSeq} · SHA-256` : t('仅展示后端返回的存证哈希', 'Displaying backend notarization hash') }}</div>
      </div>
    </div>

    <div class="chart-row">
      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('分排放源排放量（tCO₂e）', 'Emission by Source (tCO₂e)') }}</h3></div>
        <div v-if="rows.length" ref="barRef" class="chart-box"></div>
        <EmptyState v-else :title="t('暂无排放源数据', 'No source data')" :desc="t('选择核算期或运行后端核算后展示', 'Select period or run accounting to display')" />
      </div>
      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('范围构成占比', 'Scope Composition') }}</h3></div>
        <div v-if="hasScopeData" ref="pieRef" class="chart-box"></div>
        <EmptyState v-else :title="t('暂无范围构成', 'No scope composition')" :desc="t('后端尚未返回范围一至三的核算结果', 'Backend has not returned Scope 1-3 results')" />
      </div>
    </div>

    <div class="page-card">
      <div class="page-card-title"><h3>{{ t('核算明细（', 'Accounting Detail (') }}{{ month || t('未选择核算期', 'No period') }}{{ t('）', ')') }}</h3></div>
      <el-table :data="rows" size="small" stripe v-loading="loading">
        <el-table-column prop="scope" :label="t('范围', 'Scope')" width="90" />
        <el-table-column prop="source" :label="t('排放源', 'Source')" />
        <el-table-column prop="ad" :label="t('活动数据(AD)', 'Activity Data (AD)')" />
        <el-table-column prop="ef" :label="t('排放因子(EF)', 'Emission Factor (EF)')" />
        <el-table-column prop="gwp" label="GWP" width="80" />
        <el-table-column prop="emission" :label="t('排放量 tCO₂e', 'Emission tCO₂e')" sortable>
          <template #default="{ row }">{{ row.emission == null ? '—' : row.emission }}</template>
        </el-table-column>
        <el-table-column prop="share" :label="t('占比', 'Share')" width="90">
          <template #default="{ row }"><el-progress :percentage="row.share" :stroke-width="6" /></template>
        </el-table-column>
        <template #empty>
          <EmptyState :title="t('暂无核算明细', 'No accounting detail')" :desc="t('当前核算期没有可展示的活动数据', 'No activity data for current period')" />
        </template>
      </el-table>
    </div>

    <!-- 报告预览弹窗 -->
    <el-dialog v-model="reportVisible" :title="t('碳核算报告预览', 'Carbon Report Preview')" width="720px" class="report-dialog">
      <div class="report-preview">
        <div class="rp-head">
          <img src="@/assets/logo/logo.svg" class="rp-logo" alt="" />
          <div>
            <div class="rp-title">{{ t('产品碳足迹核算报告', 'Product Carbon Footprint Report') }}</div>
            <div class="rp-sub">CARBON FOOTPRINT ACCOUNTING REPORT</div>
          </div>
          <el-tag type="info" round>{{ t('核算期 ', 'Period ') }}{{ month || t('未选择', 'None') }}</el-tag>
        </div>
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item :label="t('报告主体', 'Report Entity')">{{ auth.user?.orgName || '—' }}</el-descriptions-item>
          <el-descriptions-item :label="t('产品', 'Product')">{{ selectedProduct?.product_name || '—' }}</el-descriptions-item>
          <el-descriptions-item :label="t('核算期', 'Period')">{{ month || '—' }}</el-descriptions-item>
          <el-descriptions-item :label="t('功能单位', 'Functional Unit')">{{ output ? `${output} ${outputUnit}` : '—' }}</el-descriptions-item>
          <el-descriptions-item :label="t('数据记录', 'Records')">{{ recordCount ?? '—' }} {{ t('条', '') }}</el-descriptions-item>
          <el-descriptions-item :label="t('核算总量', 'Total Emission')">{{ total ?? '—' }} tCO₂e</el-descriptions-item>
          <el-descriptions-item :label="t('产品碳强度', 'Carbon Intensity')">{{ intensity ?? '—' }} {{ intensitySuffix }}</el-descriptions-item>
          <el-descriptions-item :label="t('范围一 / 二 / 三', 'Scope 1 / 2 / 3')">{{ scopeText }} tCO₂e</el-descriptions-item>
          <el-descriptions-item :label="t('存证哈希', 'Notarization Hash')"><span class="hash">{{ hashText || t('未存证', 'Not notarized') }}</span></el-descriptions-item>
        </el-descriptions>
        <div class="rp-note">{{ report?.note || t('数据来源：后端活动数据与碳核算引擎', 'Source: backend activity data & accounting engine') }}</div>
      </div>
      <template #footer>
        <el-button @click="reportVisible = false">{{ t('关闭', 'Close') }}</el-button>
        <el-button :loading="reportDownloading" :disabled="!productId || !output" @click="downloadReport">{{ t('生成并下载报告', 'Generate & Download Report') }}</el-button>
        <el-button type="primary" :loading="calculating || sealing" :disabled="!month || !output || !activityRows.length" @click="runAndSeal">{{ t('核算并存证', 'Account & Notarize') }}</el-button>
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
import { fetchAllPages } from '@/utils/pagination'
import { downloadFileById } from '@/utils/file'
import { locale, t } from '@/utils/i18n'
import { pickProductWithActivity } from '@/utils/productSelection'

interface ActivityRow {
  id?: number
  orgId?: number
  productId?: number | null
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
  scopeNo?: string | number
  source: string
  ad: string
  ef: string
  gwp: string | number
  emission: number | null
  share: number
}

interface ProductOption {
  id: number
  product_name: string
  function_unit?: string
}

const auth = useAuthStore()
const periods = ref<string[]>([])
const month = ref('')
const products = ref<ProductOption[]>([])
const productId = ref<number>()
const productPicked = ref(false)
const productsLoading = ref(false)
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
const selectedProduct = computed(() => products.value.find((item) => item.id === productId.value))

const rows = computed<ReportRow[]>(() => {
  let next: Omit<ReportRow, 'share'>[]
  if (calcResult.value?.items?.length) {
    next = calcResult.value.items.map((item) => ({
      scope: t('范围', 'Scope ') + (item.scope || '—'),
      scopeNo: item.scope,
      source: item.activityName,
      ad: `${item.quantity ?? '—'} ${item.unit || ''}`.trim(),
      ef: String(item.factorValue ?? '—'),
      gwp: '—',
      emission: item.emission == null ? null : Number(item.emission) / 1000
    }))
  } else {
    next = activityRows.value.map((item) => ({
      scope: t('范围', 'Scope ') + (item.scope || '—'),
      scopeNo: item.scope,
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
  return Number(rows.value.filter((row) => String(row.scopeNo) === String(scope))
    .reduce((sum, row) => sum + (row.emission || 0), 0).toFixed(2))
}

const scopeData = computed(() => [scopeSum(1), scopeSum(2), scopeSum(3)])
const hasScopeData = computed(() => scopeData.value.some((value) => value > 0))
const scopeText = computed(() => scopeData.value.map((value) => value.toLocaleString()).join(' / '))
const hasReportData = computed(() => total.value != null || rows.value.length > 0)

function isCurrentOrg(row: ActivityRow): boolean {
  return row.id != null && (auth.user?.orgId == null || Number(row.orgId) === Number(auth.user.orgId))
}

async function loadProducts() {
  productsLoading.value = true
  try {
    const response = await request.get('/v1/enterprise/passport/products') as { data?: ProductOption[] }
    const list = Array.isArray(response?.data) ? response.data : []
    products.value = list.map((item) => ({
      id: Number(item.id),
      product_name: item.product_name,
      function_unit: item.function_unit
    }))
    if (!productId.value && products.value.length) productId.value = products.value[0].id
  } catch {
    products.value = []
  } finally {
    productsLoading.value = false
  }
}

async function loadPeriods() {
  pageError.value = ''
  try {
    const rowsFromApi: ActivityRow[] = await fetchAllPages<ActivityRow>('/v1/enterprise/energy-data/list')
    periods.value = [...new Set(rowsFromApi.filter(isCurrentOrg).map((row) => row.period).filter(Boolean))].sort((a, b) => b.localeCompare(a))
    const latest = periods.value[0] || ''
    if (month.value !== latest) month.value = latest
    else if (latest) await loadPeriod()
  } catch (error: any) {
    periods.value = []
    month.value = ''
    pageError.value = t('核算期加载失败：', 'Failed to load period: ') + (error?.message || t('请稍后重试', 'Please try again later'))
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
    request.get('/v1/enterprise/report/' + encodeURIComponent(period), {
      params: productId.value ? { productId: productId.value } : undefined
    }),
    request.get('/v1/enterprise/energy-data/list', { params: { period, page: 1, size: 100 } })
  ])

  let reportReady = false
  if (reportResult.status === 'fulfilled') {
    const data = (reportResult.value as any)?.data
    if (data?.source === 'DB') {
      report.value = data
      reportReady = true
    } else {
      reportError.value = data?.source === 'DEMO' ? t('当前核算期暂无真实报告数据', 'No real report data for current period') : t('后端未返回真实报告数据', 'Backend did not return real report')
    }
  } else {
    reportError.value = t('核算报告加载失败：', 'Failed to load report: ') + ((reportResult.reason as any)?.message || t('请稍后重试', 'Please try again later'))
  }

  let periodRows: ActivityRow[] = []
  if (activityResult.status === 'fulfilled') {
    const pageData = (activityResult.value as any)?.data
    const rowsFromApi: ActivityRow[] = Array.isArray(pageData?.records) ? pageData.records : Array.isArray(pageData) ? pageData : []
    periodRows = rowsFromApi.filter(isCurrentOrg)
    // 报告接口明确降级或失败时不展示活动数据，避免把服务端演示记录当作真实明细。
    activityRows.value = reportReady ? periodRows : []
  } else {
    pageError.value = t('活动数据加载失败：', 'Failed to load activity data: ') + ((activityResult.reason as any)?.message || t('请稍后重试', 'Please try again later'))
  }
  loading.value = false

  // 默认产品未必属于当期活动数据：首次进入自动切到有数据的产品；用户手动选空产品时给出明确提示
  const suggestedProductId = pickProductWithActivity(periodRows, productId.value)
  if (suggestedProductId != null && suggestedProductId !== productId.value) {
    if (!productPicked.value) {
      productId.value = suggestedProductId
      ElMessage.info(t('已自动切换到当期有活动数据的产品', 'Switched to a product with activity data for this period'))
    } else {
      reportError.value = t('当前产品在核算期 ', 'Current product has no activity data in period ')
        + period + t(' 没有活动数据，请切换产品', '; switch to another product')
    }
  }
}

function onProductChange() {
  productPicked.value = true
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
    ElMessage.warning(t('请选择核算期并填写大于 0 的产品产量', 'Select period and enter output greater than 0'))
    return false
  }
  if (!activityRows.value.length) {
    ElMessage.warning(t('当前核算期没有可用于核算的活动数据', 'No activity data for current period'))
    return false
  }
  const hasMissingSource = activityRows.value.some((row) =>
    row.quantity == null || String(row.quantity).trim() === '' ||
    row.factorValue == null || String(row.factorValue).trim() === ''
  )
  const items = buildCalcItems()
  if (hasMissingSource || items.some((item) => !Number.isFinite(item.quantity) || !Number.isFinite(item.factorValue))) {
    ElMessage.warning(t('活动数据缺少有效的数量或排放因子，请先完善后端数据', 'Activity data missing valid quantity or factor'))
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
    if (!response?.data) throw new Error(t('后端未返回核算结果', 'Backend did not return result'))
    calcResult.value = response.data
    ElMessage.success(t('后端核算完成', 'Accounting completed'))
    return true
  } catch (error: any) {
    ElMessage.error(t('核算失败：', 'Accounting failed: ') + (error?.message || t('请稍后重试', 'Please try again later')))
    return false
  } finally {
    calculating.value = false
  }
}

async function sealCurrent() {
  if (!calcResult.value) {
    ElMessage.warning(t('请先运行核算，再执行哈希存证', 'Run accounting first, then notarize'))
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
    if (!response?.data?.sealed || !response.data.dataHash) throw new Error(t('后端未返回有效的存证结果', 'Backend did not return valid notarization'))
    sealResult.value = response.data
    hashText.value = response.data.dataHash
    ElMessage.success(t('核算快照已写入哈希链', 'Snapshot written to hash chain'))
  } catch (error: any) {
    sealResult.value = null
    hashText.value = ''
    ElMessage.error(t('存证失败：', 'Notarization failed: ') + (error?.message || t('请稍后重试', 'Please try again later')))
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
          { value: scopeData.value[0], name: t('范围一', 'Scope 1'), itemStyle: { color: '#00b581' } },
          { value: scopeData.value[1], name: t('范围二', 'Scope 2'), itemStyle: { color: '#00d1ff' } },
          { value: scopeData.value[2], name: t('范围三', 'Scope 3'), itemStyle: { color: '#a06bff' } }
        ]
      }]
    })
  }
}


// 语言切换后已渲染的图例/坐标轴文案需要按新语言重绘
watch(locale, () => { renderCharts() })

async function downloadReport() {
  if (!productId.value) {
    ElMessage.warning(t('请先选择产品', 'Select a product first'))
    return
  }
  if (!output.value || output.value <= 0) {
    ElMessage.warning(t('请填写大于 0 的产品产量', 'Enter a product output greater than 0'))
    return
  }
  reportDownloading.value = true
  try {
    const response: any = await request.post('/v1/enterprise/report/download', {
      period: month.value,
      productId: productId.value,
      output: output.value,
      outputUnit: outputUnit.value
    })
    if (response?.code === 0 && response.data?.fileId) {
      await downloadFileById(response.data.fileId, response.data.name)
      hashText.value = response.data.sha256 || ''
      ElMessage.success(t('报告已落盘下载（区块 #', 'Report downloaded (block #') + response.data.blockSeq + t(' · SHA-256 ', ' · SHA-256 ') + String(response.data.sha256 || '').slice(0, 12) + '…）')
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
    ElMessage.warning(t('当前没有可导出的核算明细', 'No detail to export'))
    return
  }
  const head = [t('范围', 'Scope'), t('排放源', 'Source'), t('活动数据(AD)', 'Activity Data (AD)'), t('排放因子(EF)', 'Emission Factor (EF)'), 'GWP', t('排放量(tCO₂e)', 'Emission (tCO₂e)'), t('占比(%)', 'Share (%)')]
  const body = rows.value.map((row) => [row.scope, row.source, row.ad, row.ef, row.gwp, row.emission ?? '', row.share])
  const csv = '\uFEFF' + [head, ...body].map((row) => row.map((cell) => '"' + String(cell).replace(/"/g, '""') + '"').join(',')).join('\r\n')
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' })
  const anchor = document.createElement('a')
  anchor.href = URL.createObjectURL(blob)
  anchor.download = t('核算明细', 'Accounting Detail') + '_' + (month.value || t('未选择核算期', 'no-period')) + '.csv'
  anchor.click()
  URL.revokeObjectURL(anchor.href)
  ElMessage.success(t('核算明细已导出', 'Detail exported'))
}

watch(month, () => { productPicked.value = false; void loadPeriod() })
watch(productId, () => {
  calcResult.value = null
  sealResult.value = null
  hashText.value = ''
  if (month.value) void loadPeriod()
})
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
  void loadProducts()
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
