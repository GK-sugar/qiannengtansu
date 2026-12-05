<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('能效对标', 'Energy Efficiency Benchmark') }}</div>
      <div class="sub">{{ t('按行业单位产品能耗限额（GB 21251 / GB 21346 / GB 21253 等），输入企业实际值即可输出 标杆 / 关注 / 预警 / 黑名单 四档判定', 'Per industry unit energy consumption limits (GB 21251 etc.), enter actual value to get Benchmark / Attention / Warning / Blacklist judgement') }}</div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('基准筛选', 'Benchmark Filter') }}</h3>
        <div class="filters">
          <el-select v-model="filterIndustry" size="small" clearable :placeholder="t('全部行业', 'All Industries')" style="width:200px">
            <el-option v-for="i in industries" :key="i.value" :label="i.label" :value="i.value" />
          </el-select>
          <el-input v-model="filterProduct" size="small" clearable :placeholder="t('产品关键字', 'Product Keyword')" style="width:180px" />
          <el-button size="small" type="primary" :loading="loading" @click="loadAll">{{ t('查询', 'Query') }}</el-button>
        </div>
      </div>

      <el-empty v-if="!filtered.length" :description="t('暂无能效基准，可先在 energy_benchmark 表配置', 'No benchmarks yet, configure in energy_benchmark table')" :image-size="90" />
      <el-row v-else :gutter="16">
        <el-col v-for="c in filtered" :key="c.id" :xs="24" :sm="12" :md="8" :lg="6">
          <div class="bench-card">
            <div class="bc-head">
              <el-tag size="small" round effect="plain">{{ industryLabel(c.industry) }}</el-tag>
              <span class="bc-industry">{{ c.standard_code || '—' }}</span>
            </div>
            <div class="bc-title">{{ c.product_name }}</div>
            <div class="bc-metric">{{ c.metric }}（{{ c.unit }}）</div>
            <div class="bc-values">
              <div class="bc-item">
                <div class="bc-k">{{ t('行业标准值', 'Standard Value') }}</div>
                <div class="bc-v">{{ c.benchmark_value }} <span class="unit">{{ c.unit }}</span></div>
              </div>
              <div class="bc-item">
                <div class="bc-k">{{ t('关注 / 预警 / 黑名单阈值', 'Attention / Warning / Blacklist Thresholds') }}</div>
                <div class="bc-v thresholds">
                  <span class="t-ok">{{ c.upper_alert ?? c.benchmark_value }}</span>
                  <span class="t-warn">{{ c.upper_warning ?? (c.benchmark_value * 1.2).toFixed(1) }}</span>
                  <span class="t-danger">{{ c.upper_blacklist ?? (c.benchmark_value * 1.5).toFixed(1) }}</span>
                </div>
              </div>
            </div>
            <div class="bc-foot">
              <span>{{ c.source || '—' }}</span>
              <span>{{ c.year || '—' }}</span>
            </div>
          </div>
        </el-col>
      </el-row>
    </div>

    <div class="page-card" v-if="filtered.length">
      <div class="page-card-title"><h3>{{ t('实际值对标（录入企业实测值）', 'Actual Value Benchmarking') }}</h3></div>
      <div class="calc-bar">
        <el-select v-model="calcMetricId" size="small" style="width: 300px" :placeholder="t('选择对标指标', 'Select Benchmark Metric')">
          <el-option v-for="c in filtered" :key="c.id" :label="c.product_name + ' · ' + c.metric" :value="c.id" />
        </el-select>
        <el-input-number v-model="calcActual" :min="0" :step="1" :precision="3" :placeholder="t('企业实际值', 'Actual Value')" style="width: 180px" />
        <span class="unit-hint">{{ calcMetric?.unit || '' }}</span>
        <el-button type="primary" size="small" :loading="calcLoading" :disabled="calcActual == null" @click="doCalc">{{ t('对标计算', 'Calculate') }}</el-button>
      </div>
      <div v-if="calcResult" class="calc-result">
        <el-tag :type="levelTagType(calcResult.level)" size="large" round effect="dark">{{ calcResult.levelLabel || levelLabel(calcResult.level) }}</el-tag>
        <span class="cr-text">
          {{ t('实际值', 'Actual') }} {{ calcResult.actual }} {{ calcMetric?.unit || '' }}，
          {{ t('标准值', 'Standard') }} {{ calcResult.benchmark_value ?? '—' }}；
          <template v-if="calcResult.exceed_ratio != null">
            {{ t('超出标准', 'Exceeding') }} {{ (calcResult.exceed_ratio * 100).toFixed(1) }}%
          </template>
        </span>
        <span class="dim">{{ calcResult.msg || '' }}</span>
      </div>
    </div>

    <div class="page-card" v-if="filtered.length">
      <div class="page-card-title">
        <h3>{{ t('阈值对比图', 'Threshold Comparison Chart') }}</h3>
        <div class="filters">
          <el-select v-model="chartMetricId" size="small" style="width:230px">
            <el-option v-for="c in filtered" :key="c.id" :label="c.product_name + ' · ' + c.metric" :value="c.id" />
          </el-select>
        </div>
      </div>
      <div ref="chartRef" style="width:100%;height:360px"></div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import * as echarts from 'echarts'
import { locale, t } from '@/utils/i18n'

const filterIndustry = ref('')
const filterProduct = ref('')
const loading = ref(false)
const raw = ref<any[]>([])
const chartRef = ref<HTMLDivElement | null>(null)
const chartMetricId = ref<number>(0)

const calcMetricId = ref<number>(0)
const calcActual = ref<number | undefined>(undefined)
const calcLoading = ref(false)
const calcResult = ref<any>(null)

const industries = computed(() => [
  { value: 'COAL_MINING', label: t('煤炭采选', 'Coal Mining') },
  { value: 'COKING', label: t('炼焦', 'Coking') },
  { value: 'ALUMINUM', label: t('电解铝', 'Electrolytic Aluminum') },
  { value: 'STEEL', label: t('钢铁', 'Steel') },
  { value: 'CEMENT', label: t('水泥', 'Cement') },
  { value: 'POWER', label: t('火力发电', 'Thermal Power') },
  { value: 'PHOS_CHEM', label: t('磷化工', 'Phosphorus Chemical') },
  { value: 'NEW_MATERIAL', label: t('新能源材料', 'New Energy Materials') }
])

const filtered = computed(() => {
  let list = raw.value
  if (filterIndustry.value) list = list.filter((r) => r.industry === filterIndustry.value)
  if (filterProduct.value) {
    const kw = filterProduct.value.toLowerCase()
    list = list.filter((r) => (r.product_name || '').toLowerCase().includes(kw))
  }
  return list
})

const calcMetric = computed(() => filtered.value.find((r) => r.id === calcMetricId.value))

function levelLabel(s: string) {
  const m: Record<string, string> = {
    BENCHMARK: t('标杆达标', 'Benchmark Met'),
    ATTENTION: t('关注告警', 'Attention Warning'),
    WARNING: t('预警超标', 'Warning Exceeded'),
    BLACKLIST: t('黑名单', 'Blacklist'),
    NO_BENCHMARK: t('无基准', 'No Benchmark')
  }
  return m[s] || s || '—'
}
function levelTagType(s: string): any {
  const m: Record<string, string> = { BENCHMARK: 'success', ATTENTION: 'warning', WARNING: 'danger', BLACKLIST: 'danger' }
  return m[s] || 'info'
}
function levelColor(s: string) {
  const m: Record<string, string> = { BENCHMARK: '#00a97e', ATTENTION: '#e6a23c', WARNING: '#f56c6c', BLACKLIST: '#c62828' }
  return m[s] || '#409eff'
}
function industryLabel(v: string) {
  return industries.value.find((i) => i.value === v)?.label || v || '—'
}

async function loadAll() {
  loading.value = true
  try {
    const r: any = await request.get('/v1/energy/benchmarks', { params: { industry: filterIndustry.value || undefined } })
    raw.value = Array.isArray(r?.data) ? r.data : []
    if (filtered.value.length && !filtered.value.some((x) => x.id === chartMetricId.value)) {
      chartMetricId.value = filtered.value[0].id
    }
    if (filtered.value.length && !filtered.value.some((x) => x.id === calcMetricId.value)) {
      calcMetricId.value = filtered.value[0].id
    }
  } catch (e: any) {
    ElMessage.error(t('基准加载失败：', 'Failed to load benchmarks: ') + (e?.message || t('请稍后重试', 'Please try again')))
  } finally { loading.value = false }
}

async function doCalc() {
  const m = calcMetric.value
  if (!m || calcActual.value == null) { ElMessage.warning(t('请选择指标并填写实际值', 'Please select metric and enter actual value')); return }
  calcLoading.value = true
  try {
    const r: any = await request.post('/v1/energy/benchmark/calc', {
      industry: m.industry,
      product: m.product,
      metric: m.metric,
      actual: calcActual.value
    })
    if (r?.code !== 0) throw new Error(r?.message || t('计算失败', 'Calculation failed'))
    calcResult.value = r.data
    if (!r.data.hit) ElMessage.warning(r.data.msg || t('该指标未配置基准', 'No benchmark configured for this metric'))
  } catch (e: any) {
    ElMessage.error(t('对标计算失败：', 'Calculation failed: ') + (e?.message || t('请稍后重试', 'Please try again')))
  } finally { calcLoading.value = false }
}

let chart: echarts.ECharts | null = null
async function renderChart() {
  if (!chartRef.value || !chartMetricId.value) return
  await nextTick()
  const metric = filtered.value.find((r) => r.id === chartMetricId.value)
  if (!metric) return
  if (!chart) chart = echarts.init(chartRef.value)
  const b = Number(metric.benchmark_value)
  const unit = metric.unit
  const categories = [t('行业标准值', 'Standard'), t('关注阈值', 'Attention'), t('预警阈值', 'Warning'), t('黑名单阈值', 'Blacklist')]
  const values: any[] = [
    { value: b, itemStyle: { color: '#409eff' } },
    { value: metric.upper_alert ?? b, itemStyle: { color: '#00a97e' } },
    { value: metric.upper_warning ?? b * 1.2, itemStyle: { color: '#e6a23c' } },
    { value: metric.upper_blacklist ?? b * 1.5, itemStyle: { color: '#c62828' } }
  ]
  if (calcResult.value && calcMetric.value?.id === metric.id) {
    categories.splice(1, 0, t('企业实际值', 'Actual'))
    values.splice(1, 0, { value: calcResult.value.actual, itemStyle: { color: levelColor(calcResult.value.level) } })
  }
  chart.setOption({
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' } },
    grid: { left: 50, right: 20, top: 30, bottom: 30 },
    xAxis: { type: 'category', data: categories },
    yAxis: { type: 'value', name: unit },
    series: [{
      type: 'bar',
      data: values,
      barWidth: '45%',
      label: { show: true, position: 'top', formatter: (p: any) => Number(p.value).toFixed(3) }
    }]
  }, true)
}

watch([chartMetricId, filtered], () => renderChart(), { deep: false })
watch(calcResult, () => renderChart())
watch(locale, () => { void renderChart() })

onMounted(async () => {
  await loadAll()
  await renderChart()
  window.addEventListener('resize', () => chart && chart.resize())
})
</script>

<style scoped lang="scss">
.filters { display: flex; gap: 10px; align-items: center; }
.bench-card {
  background: var(--qn-card);
  border: 1px solid var(--qn-border);
  border-radius: var(--qn-radius);
  padding: 14px 16px;
  margin-bottom: 16px;
  box-shadow: var(--qn-shadow);
  .bc-head { display: flex; align-items: center; justify-content: space-between; margin-bottom: 8px;
    .bc-industry { font-size: 11.5px; color: var(--qn-text-3); } }
  .bc-title { font-size: 15px; font-weight: 700; color: var(--qn-text); }
  .bc-metric { font-size: 12px; color: var(--qn-text-2); margin: 2px 0 10px; }
  .bc-values { display: flex; flex-direction: column; gap: 8px; }
  .bc-k { font-size: 11.5px; color: var(--qn-text-3); margin-bottom: 3px; }
  .bc-v { font-size: 16px; font-weight: 700; color: var(--qn-text);
    .unit { font-size: 11px; color: var(--qn-text-3); font-weight: 400; } }
  .thresholds { display: flex; gap: 12px; font-size: 13px;
    .t-ok { color: #00a97e; } .t-warn { color: #e6a23c; } .t-danger { color: #c62828; } }
  .bc-foot { display: flex; justify-content: space-between; margin-top: 12px; font-size: 11.5px; color: var(--qn-text-3); }
}
.calc-bar { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; margin-bottom: 12px; }
.unit-hint { font-size: 12px; color: var(--qn-text-3); }
.calc-result { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; padding: 12px 14px;
  border-radius: 10px; background: #f5f8fb; border: 1px dashed var(--qn-border);
  .cr-text { font-size: 13px; color: var(--qn-text); } .dim { color: var(--qn-text-3); font-size: 12px; } }
</style>
