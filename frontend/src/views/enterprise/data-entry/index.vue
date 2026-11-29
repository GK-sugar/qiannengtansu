<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">碳数据填报</div>
      <div class="sub">按月填报原煤消耗、外购电力与运输周转量，系统按 F1 = AD × EF × GWP 自动核算并分范围入库</div>
    </div>

    <div class="entry-grid">
      <!-- 左：填报表单 -->
      <div class="page-card">
        <div class="page-card-title"><h3>2026 年 10 月 · 活动数据</h3>
          <el-tag type="success" size="small" round :title="formulaHint('F1')">核算公式 F1</el-tag>
        </div>
        <el-form :model="form" label-width="130px" label-position="left">
          <el-divider content-position="left"><span class="scope-tag scope1">范围一 · 直接排放（原煤燃烧）</span></el-divider>
          <el-form-item label="原煤消耗量" required>
            <el-input-number v-model="form.coal" :min="0" :step="100" style="width: 62%" controls-position="right" />
            <span class="unit">吨 / 月</span>
          </el-form-item>
          <el-form-item label="低位发热量">
            <el-input v-model="form.ncv" style="width: 62%" /><span class="unit">GJ/t（来自化验单）</span>
          </el-form-item>
          <el-divider content-position="left"><span class="scope-tag scope2">范围二 · 间接排放（外购电力）</span></el-divider>
          <el-form-item label="外购电量" required>
            <el-input-number v-model="form.power" :min="0" :step="1000" style="width: 62%" controls-position="right" />
            <span class="unit">kWh / 月</span>
          </el-form-item>
          <el-divider content-position="left"><span class="scope-tag scope3">范围三 · 运输排放</span></el-divider>
          <el-form-item label="运输周转量">
            <el-input-number v-model="form.freight" :min="0" :step="1000" style="width: 62%" controls-position="right" />
            <span class="unit">t·km / 月</span>
          </el-form-item>
          <el-form-item label="产品产量" required>
            <el-input-number v-model="form.output" :min="0" :step="100" style="width: 62%" controls-position="right" />
            <span class="unit">吨 / 月</span>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" @click="onSave">保存草稿</el-button>
            <el-button type="success" plain @click="onSubmit">校验并提交</el-button>
            <el-button @click="onPreview">预览核算</el-button>
          </el-form-item>
        </el-form>
      </div>

      <!-- 右：历史记录 -->
      <div class="page-card">
        <div class="page-card-title">
          <h3>历史填报记录</h3>
          <div class="filters">
            <el-select v-model="year" style="width: 110px" size="small">
              <el-option v-for="y in [2026, 2025, 2024]" :key="y" :label="y + ' 年'" :value="y" />
            </el-select>
            <el-button size="small" type="primary" plain @click="exportRecords"><el-icon><Download /></el-icon>导出</el-button>
          </div>
        </div>
        <el-table :data="records" size="small" stripe>
          <el-table-column prop="period" label="核算期" width="92" />
          <el-table-column prop="coal" label="原煤(t)" />
          <el-table-column prop="power" label="电力(kWh)" />
          <el-table-column prop="freight" label="运输(t·km)" />
          <el-table-column prop="total" label="排放(tCO₂e)" sortable />
          <el-table-column prop="status" label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="row.status === '已提交' ? 'success' : 'warning'" size="small" round>{{ row.status }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Download } from '@element-plus/icons-vue'
import { formulaHint } from '@/utils/formulas'
import request from '@/utils/request'

const PERIOD = '2026-10'
const year = ref(2026)
const form = reactive({
  coal: 6800,
  ncv: '22.42',
  power: 462000,
  freight: 526000,
  output: 20000
})

/** 原煤排放因子（kgCO2e/t）= NCV(GJ/t) × 26.37(tC/TJ) ÷ 1000 × 44/12 × 0.93(氧化率) × 1000 */
function coalFactor(): number {
  const ncv = parseFloat(form.ncv) || 22.42
  return ncv * 26.37 * (44 / 12) * 0.93
}
const POWER_FACTOR = 0.5703 // kgCO2e/kWh（贵州电网）
const FREIGHT_FACTOR = 0.062 // kgCO2e/(t·km)

interface ApiRow {
  id?: number
  period: string
  periodType?: string
  activityName: string
  activityType: string
  quantity: number
  unit: string
  factorValue: number
  emissionCo2e?: number
  scope: string
  dataStatus: string
}
type RecordRow = { period: string; coal: number; power: number; freight: number; total: number; status: string }

const rawList = ref<ApiRow[]>([])
const loading = ref(false)
const saving = ref(false)
const submitting = ref(false)
const savedIds = ref<number[]>([])

const demoRecords: RecordRow[] = [
  { period: '2026-09', coal: 7420, power: 458000, freight: 630000, total: 12840.6, status: '已提交' },
  { period: '2026-08', coal: 7660, power: 451000, freight: 640000, total: 12431.2, status: '已提交' },
  { period: '2026-07', coal: 7920, power: 462000, freight: 650000, total: 13128.8, status: '已提交' },
  { period: '2026-06', coal: 8350, power: 459000, freight: 680000, total: 13602.5, status: '已提交' },
  { period: '2026-05', coal: 8120, power: 448000, freight: 660000, total: 13031.9, status: '已提交' },
  { period: '2026-04', coal: 7980, power: 436000, freight: 620000, total: 12791.3, status: '已退回' }
]

/** 按核算期聚合活动数据为“原煤/电力/运输/总排放”行 */
const records = computed<RecordRow[]>(() => {
  if (!rawList.value.length) return demoRecords
  const map = new Map<string, RawRowAgg>()
  for (const r of rawList.value) {
    const period = r.period || '—'
    const agg = map.get(period) ?? { period, coal: 0, power: 0, freight: 0, total: 0, submitted: 0, count: 0 }
    const q = Number(r.quantity) || 0
    const e = r.emissionCo2e != null ? Number(r.emissionCo2e) : q * (Number(r.factorValue) || 0)
    if (r.scope === '1' || (r.activityName || '').includes('原煤')) agg.coal += q
    else if (r.scope === '2' || (r.activityName || '').includes('电')) agg.power += q
    else agg.freight += q
    agg.total += e / 1000 // kg → tCO2e
    if (r.dataStatus === 'SUBMITTED') agg.submitted++
    agg.count++
    map.set(period, agg)
  }
  return [...map.values()]
    .sort((a, b) => b.period.localeCompare(a.period))
    .map((a) => ({
      period: a.period,
      coal: Math.round(a.coal),
      power: Math.round(a.power),
      freight: Math.round(a.freight),
      total: Number((a.total).toFixed(1)),
      status: a.submitted === a.count ? '已提交' : '草稿'
    }))
})
type RawRowAgg = { period: string; coal: number; power: number; freight: number; total: number; submitted: number; count: number }

async function loadRecords() {
  loading.value = true
  try {
    const r: any = await request.get('/v1/enterprise/energy-data/list', { params: { page: 1, size: 200 } })
    const pageData = r?.data
    rawList.value = Array.isArray(pageData?.records) ? pageData.records : Array.isArray(pageData) ? pageData : []
  } catch {
    rawList.value = [] // 后端不可达时展示演示记录
  } finally {
    loading.value = false
  }
}

function validate(): boolean {
  if (!form.coal && !form.power) { ElMessage.warning('原煤消耗与外购电量至少填报一项'); return false }
  if (!form.output) { ElMessage.warning('产品产量为必填项，用于计算碳强度（F5）'); return false }
  if (!form.ncv) { ElMessage.info('建议先完成化验单识别以读取低位发热量，缺省将使用默认因子') }
  return true
}

/** 组装三条活动数据：原煤(范围一)/外购电(范围二)/运输(范围三) */
function buildItems(): ApiRow[] {
  return [
    { period: PERIOD, periodType: 'MONTH', activityType: 'ENERGY', activityName: '原煤（燃烧）', quantity: form.coal, unit: 't', factorValue: Number(coalFactor().toFixed(4)), scope: '1', dataStatus: 'DRAFT' },
    { period: PERIOD, periodType: 'MONTH', activityType: 'ENERGY', activityName: '外购电力', quantity: form.power, unit: 'kWh', factorValue: POWER_FACTOR, scope: '2', dataStatus: 'DRAFT' },
    { period: PERIOD, periodType: 'MONTH', activityType: 'TRANSPORT', activityName: '公路运输', quantity: form.freight, unit: 't·km', factorValue: FREIGHT_FACTOR, scope: '3', dataStatus: 'DRAFT' }
  ]
}

async function saveDraft(): Promise<number[]> {
  const ids: number[] = []
  for (const item of buildItems()) {
    const r: any = await request.post('/v1/enterprise/energy-data/save', item)
    const id = r?.data?.id
    if (id != null) ids.push(Number(id))
  }
  return ids
}

async function onSave() {
  if (!validate()) return
  saving.value = true
  try {
    savedIds.value = await saveDraft()
    ElMessage.success('草稿已保存到活动数据记录（' + savedIds.value.length + ' 条）')
    await loadRecords()
  } catch (e: any) {
    ElMessage.error('保存失败：' + (e?.message || '请稍后重试'))
  } finally {
    saving.value = false
  }
}

async function onSubmit() {
  if (!validate()) return
  submitting.value = true
  try {
    if (!savedIds.value.length) savedIds.value = await saveDraft()
    for (const id of savedIds.value) {
      await request.post('/v1/enterprise/energy-data/submit/' + id)
    }
    ElMessage.success('校验通过，已按 F1 核算并提交省厅初审（哈希链存证块 +1）')
    savedIds.value = []
    await loadRecords()
  } catch (e: any) {
    ElMessage.error('提交失败：' + (e?.message || '请稍后重试'))
  } finally {
    submitting.value = false
  }
}

function onPreview() {
  if (!validate()) return
  const coalE = (form.coal * coalFactor() / 1000).toFixed(1)
  const powerE = (form.power * POWER_FACTOR / 1000).toFixed(1)
  const freightE = (form.freight * FREIGHT_FACTOR / 1000).toFixed(1)
  ElMessageBox.alert(
    `原煤燃烧：${coalE} tCO₂e（F1）\n外购电：${powerE} tCO₂e（F2）\n运输：${freightE} tCO₂e（F3）\n合计 ≈ ${(parseFloat(coalE) + parseFloat(powerE) + parseFloat(freightE)).toFixed(1)} tCO₂e`,
    '核算预览（F1~F3）',
    { confirmButtonText: '知道了' }
  )
}

function exportRecords() {
  const head = ['核算期', '原煤(t)', '电力(kWh)', '运输(t·km)', '排放(tCO₂e)', '状态']
  const body = records.value.map((r) => [r.period, r.coal, r.power, r.freight, r.total, r.status])
  const csv = '\uFEFF' + [head, ...body].map((row) => row.map((c) => String(c)).join(',')).join('\r\n')
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' })
  const a = document.createElement('a')
  a.href = URL.createObjectURL(blob)
  a.download = `碳数据填报记录_${new Date().toISOString().slice(0, 10)}.csv`
  a.click()
  URL.revokeObjectURL(a.href)
  ElMessage.success('填报记录已导出：' + a.download + '（共 ' + records.value.length + ' 期）')
}

onMounted(loadRecords)
</script>

<style scoped lang="scss">
.entry-grid { display: grid; grid-template-columns: 5fr 6fr; gap: 16px; align-items: start; }
.unit { margin-left: 10px; color: var(--qn-text-3); font-size: 12px; }
.scope-tag { font-size: 12.5px; font-weight: 600; letter-spacing: 1px;
  &.scope1 { color: #00a97e; } &.scope2 { color: #00a3d1; } &.scope3 { color: #a06bff; }
}
.filters { display: flex; gap: 8px; }
@media (max-width: 1100px) { .entry-grid { grid-template-columns: 1fr; } }
</style>