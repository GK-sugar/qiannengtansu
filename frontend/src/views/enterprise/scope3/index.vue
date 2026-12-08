<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('Scope 3 供应链排放分摊', 'Scope 3 Supply-chain Emission Allocation') }}</div>
      <div class="sub">{{ t('按 GHG Protocol Scope 3 Standard 对上游采购、物流运输、废弃物等 15 个类别进行自动分摊计算', 'Auto-allocates 15 Scope 3 categories (purchased goods, logistics, waste, etc.) per the GHG Protocol Scope 3 Standard') }}</div>
    </div>

    <el-alert v-if="loadError" type="error" :closable="false" show-icon :title="loadError" class="load-error" />

    <div class="summary-row">
      <div class="page-card">
        <div class="page-card-title">
          <h3>{{ t('Scope 3 分类汇总', 'Scope 3 Category Summary') }}</h3>
          <el-button type="primary" :loading="calculating" @click="onCalculate">{{ t('触发重算', 'Trigger Recalculation') }}</el-button>
        </div>
        <div v-if="!summary.length" class="empty">{{ t('暂无分摊结果，请先登记物料流转并点击重算', 'No allocation results yet; register material flows and recalculate') }}</div>
        <div v-else class="pie-wrap">
          <div ref="chartRef" class="chart"></div>
          <div class="total-hud">
            <div class="hud-title">{{ t('Scope 3 总排放', 'Scope 3 Total') }}</div>
            <div class="hud-value">{{ totalEmission.toFixed(2) }}</div>
            <div class="hud-unit">kgCO₂e</div>
          </div>
        </div>
      </div>

      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('子类别明细', 'Subcategory Details') }}</h3></div>
        <el-table :data="summary" size="small" border v-loading="loading">
          <el-table-column prop="scope" label="Scope 3" width="90" align="center">
            <template #default="{ row }"><el-tag size="small" round>{{ t('类别', 'Cat.') }} {{ row.scope }}</el-tag></template>
          </el-table-column>
          <el-table-column prop="label" :label="t('子类别', 'Subcategory')" min-width="200" />
          <el-table-column :label="t('排放 (kgCO₂e)', 'Emission (kgCO₂e)')" min-width="150" align="right">
            <template #default="{ row }">
              <span class="num-green">{{ Number(row.emission).toFixed(2) }}</span>
            </template>
          </el-table-column>
          <el-table-column :label="t('活动量', 'Activity')" min-width="120" align="right">
            <template #default="{ row }">{{ Number(row.quantity).toFixed(2) }} {{ row.activityUnit }}</template>
          </el-table-column>
          <el-table-column prop="description" :label="t('分摊依据', 'Allocation Basis')" min-width="180" show-overflow-tooltip />
          <template #empty>
            <div class="empty">{{ t('暂无数据', 'No Data') }}</div>
          </template>
        </el-table>
      </div>
    </div>

    <div class="page-card" style="margin-top: 16px">
      <div class="page-card-title"><h3>{{ t('最近分摊记录', 'Recent Allocations') }}</h3></div>
      <el-table :data="summary" size="small" v-loading="loading">
        <el-table-column prop="scope" label="Scope" width="80" />
        <el-table-column prop="label" :label="t('子类别', 'Subcategory')" min-width="200" />
        <el-table-column :label="t('排放', 'Emission')" min-width="120" align="right">
          <template #default="{ row }">{{ Number(row.emission).toFixed(2) }} kgCO₂e</template>
        </el-table-column>
        <el-table-column :label="t('占比', 'Share')" width="120" align="right">
          <template #default="{ row }">
            <el-progress :percentage="percent(row.emission)" :stroke-width="6" />
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import * as echarts from 'echarts'
import { locale, t } from '@/utils/i18n'

interface Scope3Row {
  scope: number
  label: string
  emission: number | string
  quantity: number | string
  activityUnit: string
  description: string
}

const loading = ref(false)
const calculating = ref(false)
const loadError = ref('')
const summary = ref<Scope3Row[]>([])
const chartRef = ref<HTMLElement>()
let chart: echarts.ECharts | null = null

const totalEmission = computed(() =>
  summary.value.reduce((s, r) => s + (Number(r.emission) || 0), 0)
)

function percent(v: number | string) {
  const total = totalEmission.value
  if (!total) return 0
  return Math.round(((Number(v) || 0) / total) * 100)
}

async function loadSummary() {
  loading.value = true
  loadError.value = ''
  try {
    const res: any = await request.get('/v1/enterprise/scope3/summary')
    summary.value = Array.isArray(res?.data) ? res.data : []
    await nextTick()
    renderChart()
  } catch (e: any) {
    loadError.value = t('Scope 3 汇总加载失败：', 'Scope 3 summary failed: ') + (e?.message || t('请稍后重试', 'Please try again later'))
    summary.value = []
  } finally {
    loading.value = false
  }
}

async function onCalculate() {
  calculating.value = true
  try {
    const res: any = await request.post('/v1/enterprise/scope3/calculate')
    const d = res?.data || {}
    ElMessage.success(t('重算完成：更新 ', 'Recalculation done: updated ') + (d.updated || 0) + t(' 条物料流，总分摊 ', ' items, total allocation ') + Number(d.totalAllocated || 0).toFixed(2) + ' kgCO₂e')
    await loadSummary()
  } catch (e: any) {
    ElMessage.error(t('重算失败：', 'Failed: ') + (e?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    calculating.value = false
  }
}

function renderChart() {
  if (!chartRef.value) return
  if (!chart) {
    chart = echarts.init(chartRef.value)
  }
  const colors = ['#00b581', '#00d1ff', '#a06bff', '#4da3ff', '#f59e0b', '#ff6b6b', '#3dd598']
  const data = summary.value.map((r, i) => ({
    name: r.label,
    value: Number(r.emission) || 0,
    itemStyle: { color: colors[i % colors.length] }
  })).filter((d) => d.value > 0)

  chart.setOption({
    tooltip: { trigger: 'item', formatter: '{b}: {c} kgCO₂e ({d}%)' },
    legend: { type: 'scroll', bottom: 0, textStyle: { fontSize: 11 } },
    series: [{
      name: t('Scope 3 分摊', 'Scope 3 Allocation'),
      type: 'pie',
      radius: ['45%', '75%'],
      avoidLabelOverlap: true,
      itemStyle: { borderRadius: 4, borderColor: '#fff', borderWidth: 2 },
      label: { show: true, formatter: '{b}\n{d}%', fontSize: 11 },
      data
    }]
  }, true)
}

const onResize = () => chart?.resize()

watch(locale, () => renderChart())

onMounted(async () => {
  window.addEventListener('resize', onResize)
  await loadSummary()
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  chart?.dispose()
})
</script>

<style scoped lang="scss">
.load-error { margin-bottom: 16px; }
.summary-row { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 16px; align-items: start; }
.pie-wrap { position: relative; min-height: 360px; }
.chart { width: 100%; height: 360px; }
.total-hud { position: absolute; top: 12px; right: 12px; padding: 12px 16px; border-radius: 10px; background: linear-gradient(120deg, #e6f9f2, #e6f7ff); }
.hud-title { font-size: 11.5px; color: var(--qn-text-2); }
.hud-value { font-size: 22px; font-weight: 700; color: var(--qn-primary); }
.hud-unit { font-size: 11px; color: var(--qn-text-3); }
.empty { padding: 40px 0; text-align: center; color: var(--qn-text-3); font-size: 12px; }
.num-green { color: var(--qn-primary); font-weight: 600; }
@media (max-width: 1100px) { .summary-row { grid-template-columns: 1fr; } }
</style>
