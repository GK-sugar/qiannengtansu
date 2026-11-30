<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">碳数据填报</div>
      <div class="sub">按月填报原煤消耗、外购电力与运输周转量，排放量由后端核算引擎计算并按范围入库</div>
    </div>

    <el-alert v-if="loadError" class="error-alert" type="error" :closable="false" show-icon
      :title="loadError" />

    <div class="entry-grid">
      <!-- 左：填报表单 -->
      <div class="page-card">
        <div class="page-card-title">
          <h3>{{ form.period || '未选择核算期' }} · 活动数据</h3>
          <el-tag type="success" size="small" round>后端核算</el-tag>
        </div>
        <el-form :model="form" label-width="130px" label-position="left">
          <el-form-item label="核算期" required>
            <el-input v-model="form.period" placeholder="YYYY-MM" style="width: 62%" />
          </el-form-item>
          <el-divider content-position="left"><span class="scope-tag scope1">范围一 · 直接排放（原煤燃烧）</span></el-divider>
          <el-form-item label="原煤消耗量" required>
            <el-input-number v-model="form.coal" :min="0" :step="100" style="width: 62%" controls-position="right" />
            <span class="unit">{{ coalFactorSource?.unit || '单位待配置' }} / 月</span>
            <div class="factor-line">因子：{{ factorText(coalFactorSource) }}</div>
          </el-form-item>
          <el-divider content-position="left"><span class="scope-tag scope2">范围二 · 间接排放（外购电力）</span></el-divider>
          <el-form-item label="外购电量" required>
            <el-input-number v-model="form.power" :min="0" :step="1000" style="width: 62%" controls-position="right" />
            <span class="unit">{{ powerFactorSource?.unit || '单位待配置' }} / 月</span>
            <div class="factor-line">因子：{{ factorText(powerFactorSource) }}</div>
          </el-form-item>
          <el-divider content-position="left"><span class="scope-tag scope3">范围三 · 运输排放</span></el-divider>
          <el-form-item label="运输周转量">
            <el-input-number v-model="form.freight" :min="0" :step="1000" style="width: 62%" controls-position="right" />
            <span class="unit">{{ freightFactorSource?.unit || '单位待配置' }} / 月</span>
            <div class="factor-line">因子：{{ factorText(freightFactorSource) }}</div>
          </el-form-item>
          <el-form-item label="产品产量" required>
            <el-input-number v-model="form.output" :min="0" :step="100" style="width: 62%" controls-position="right" />
            <span class="unit">t / 月</span>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="saving" @click="onSave">保存草稿</el-button>
            <el-button type="success" plain :loading="submitting" @click="onSubmit">校验并提交</el-button>
            <el-button :loading="previewing" @click="onPreview">预览核算</el-button>
          </el-form-item>
        </el-form>
      </div>

      <!-- 右：历史记录 -->
      <div class="page-card">
        <div class="page-card-title">
          <h3>历史填报记录</h3>
          <div class="filters">
            <el-select v-model="year" style="width: 110px" size="small" placeholder="全部年份" clearable>
              <el-option v-for="y in years" :key="y" :label="y + ' 年'" :value="y" />
            </el-select>
            <el-button size="small" type="primary" plain :disabled="!records.length" @click="exportRecords">
              <el-icon><Download /></el-icon>导出
            </el-button>
          </div>
        </div>
        <el-table :data="filteredRecords" size="small" stripe v-loading="loading">
          <el-table-column prop="period" label="核算期" width="92" />
          <el-table-column prop="coal" label="原煤" />
          <el-table-column prop="power" label="电力" />
          <el-table-column prop="freight" label="运输" />
          <el-table-column prop="total" label="排放(tCO₂e)" sortable />
          <el-table-column prop="status" label="状态" width="90">
            <template #default="{ row }">
              <el-tag :type="statusTagType(row.status)" size="small" round>{{ row.status }}</el-tag>
            </template>
          </el-table-column>
          <template #empty>
            <EmptyState title="暂无填报记录" desc="填写左侧活动数据并保存后，记录将在这里展示" />
          </template>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Download } from '@element-plus/icons-vue'
import request from '@/utils/request'
import { useAuthStore } from '@/stores/auth'
import EmptyState from '@/components/EmptyState.vue'

interface ApiRow {
  id?: number
  orgId?: number
  period: string
  periodType?: string
  activityName: string
  activityType: string
  quantity: number
  unit: string
  factorId?: number
  factorValue: number
  emissionCo2e?: number
  scope: string
  dataStatus: string
  createTime?: string
}

interface FactorSource {
  activityName: string
  unit: string
  factorValue: number
  factorId?: number
}

type RecordRow = {
  period: string
  coal: number
  power: number
  freight: number
  total: number
  status: string
}

type RawRowAgg = RecordRow & { submitted: number; count: number }

const auth = useAuthStore()
const year = ref<number | ''>('')
const form = reactive({
  period: '',
  coal: undefined as number | undefined,
  power: undefined as number | undefined,
  freight: undefined as number | undefined,
  output: undefined as number | undefined
})

const rawList = ref<ApiRow[]>([])
const loading = ref(false)
const saving = ref(false)
const submitting = ref(false)
const previewing = ref(false)
const loadError = ref('')
const savedIds = ref<number[]>([])
const savedPeriod = ref('')

/** 聚合后端活动数据；空列表或请求失败时保持为空。 */
const records = computed<RecordRow[]>(() => {
  const map = new Map<string, RawRowAgg>()
  for (const r of rawList.value) {
    const period = r.period || '—'
    const agg = map.get(period) ?? {
      period, coal: 0, power: 0, freight: 0, total: 0,
      status: '草稿', submitted: 0, count: 0
    }
    const quantity = Number(r.quantity) || 0
    const name = r.activityName || ''
    if (name.includes('煤')) agg.coal += quantity
    else if (r.scope === '2' || name.includes('电')) agg.power += quantity
    else if (r.scope === '3' || name.includes('运输')) agg.freight += quantity

    // 排放量只取后端落库结果，不在前端重新核算。
    agg.total += r.emissionCo2e == null ? 0 : Number(r.emissionCo2e) / 1000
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
      total: Number(a.total.toFixed(1)),
      status: a.submitted === a.count ? '已提交' : '草稿'
    }))
})

const years = computed(() => [...new Set(records.value.map((r) => r.period.slice(0, 4)).filter(Boolean))]
  .sort((a, b) => b.localeCompare(a)))
const filteredRecords = computed(() => records.value.filter((r) => !year.value || r.period.startsWith(String(year.value))))

function latestFactor(scope: string, keyword: string): FactorSource | null {
  const rows = rawList.value
    .filter((r) => r.scope === scope && r.activityName.includes(keyword))
    .filter((r) => r.factorValue != null && Number.isFinite(Number(r.factorValue)) && Number(r.factorValue) > 0)
    .sort((a, b) => String(b.createTime || b.period || '').localeCompare(String(a.createTime || a.period || '')))
  const row = rows[0]
  if (!row) return null
  return {
    activityName: row.activityName,
    unit: row.unit,
    factorValue: Number(row.factorValue),
    factorId: row.factorId
  }
}

const coalFactorSource = computed(() => latestFactor('1', '煤'))
const powerFactorSource = computed(() => latestFactor('2', '电'))
const freightFactorSource = computed(() => latestFactor('3', '运输'))

function factorText(source: FactorSource | null): string {
  return source ? `${source.factorValue}（来自活动数据）` : '暂无，请先由后端配置因子'
}

async function loadRecords() {
  loading.value = true
  loadError.value = ''
  try {
    const response: any = await request.get('/v1/enterprise/energy-data/list', { params: { page: 1, size: 200 } })
    const pageData = response?.data
    const rows: ApiRow[] = Array.isArray(pageData?.records) ? pageData.records : Array.isArray(pageData) ? pageData : []
    rawList.value = rows.filter((row) => {
      if (row.id == null) return false
      return auth.user?.orgId == null || Number(row.orgId) === Number(auth.user.orgId)
    })
    if (rawList.value.length) {
      const latestPeriod = [...new Set(rawList.value.map((row) => row.period).filter(Boolean))].sort((a, b) => b.localeCompare(a))[0]
      if (!latestPeriod) throw new Error('后端活动数据缺少有效核算期')
      const reportResponse: any = await request.get('/v1/enterprise/report/' + encodeURIComponent(latestPeriod))
      if (reportResponse?.data?.source !== 'DB') {
        throw new Error('后端未返回真实活动数据报告，已停止展示演示记录')
      }
    }
  } catch (error: any) {
    rawList.value = []
    loadError.value = '历史填报记录加载失败：' + (error?.message || '请稍后重试')
  } finally {
    loading.value = false
  }
}

function validate(): boolean {
  if (!/^\d{4}-\d{2}$/.test(form.period)) {
    ElMessage.warning('请填写有效的核算期，格式为 YYYY-MM')
    return false
  }
  if (!form.coal && !form.power) {
    ElMessage.warning('原煤消耗与外购电量至少填报一项')
    return false
  }
  if (!form.output || form.output <= 0) {
    ElMessage.warning('产品产量为必填项，且必须大于 0')
    return false
  }
  if (form.coal && !coalFactorSource.value) {
    ElMessage.warning('原煤排放因子尚未从后端活动数据中获取，暂不能保存')
    return false
  }
  if (form.power && !powerFactorSource.value) {
    ElMessage.warning('外购电力排放因子尚未从后端活动数据中获取，暂不能保存')
    return false
  }
  if (form.freight && !freightFactorSource.value) {
    ElMessage.warning('运输排放因子尚未从后端活动数据中获取，暂不能保存')
    return false
  }
  return true
}

function buildItems(): ApiRow[] {
  const items: ApiRow[] = []
  if (form.coal && coalFactorSource.value) {
    const source = coalFactorSource.value
    items.push({
      period: form.period, periodType: 'MONTH', activityType: 'ENERGY',
      activityName: source.activityName, quantity: form.coal, unit: source.unit,
      factorId: source.factorId, factorValue: source.factorValue, scope: '1', dataStatus: 'DRAFT'
    })
  }
  if (form.power && powerFactorSource.value) {
    const source = powerFactorSource.value
    items.push({
      period: form.period, periodType: 'MONTH', activityType: 'ENERGY',
      activityName: source.activityName, quantity: form.power, unit: source.unit,
      factorId: source.factorId, factorValue: source.factorValue, scope: '2', dataStatus: 'DRAFT'
    })
  }
  if (form.freight && freightFactorSource.value) {
    const source = freightFactorSource.value
    items.push({
      period: form.period, periodType: 'MONTH', activityType: 'TRANSPORT',
      activityName: source.activityName, quantity: form.freight, unit: source.unit,
      factorId: source.factorId, factorValue: source.factorValue, scope: '3', dataStatus: 'DRAFT'
    })
  }
  return items
}

async function saveDraft(): Promise<number[]> {
  const ids: number[] = []
  for (const item of buildItems()) {
    const response: any = await request.post('/v1/enterprise/energy-data/save', item)
    const id = response?.data?.id
    if (id == null) throw new Error('后端未返回已保存的活动数据编号')
    ids.push(Number(id))
  }
  return ids
}

async function onSave() {
  if (!validate()) return
  saving.value = true
  try {
    savedIds.value = await saveDraft()
    savedPeriod.value = form.period
    ElMessage.success('草稿已保存到活动数据记录（' + savedIds.value.length + ' 条）')
    await loadRecords()
  } catch (error: any) {
    ElMessage.error('保存失败：' + (error?.message || '请稍后重试'))
  } finally {
    saving.value = false
  }
}

async function onSubmit() {
  if (!validate()) return
  submitting.value = true
  try {
    if (savedPeriod.value !== form.period || !savedIds.value.length) {
      savedIds.value = await saveDraft()
      savedPeriod.value = form.period
    }
    for (const id of savedIds.value) {
      await request.post('/v1/enterprise/energy-data/submit/' + id)
    }
    ElMessage.success('活动数据已提交，等待后台核算引擎汇总')
    savedIds.value = []
    savedPeriod.value = ''
    await loadRecords()
  } catch (error: any) {
    ElMessage.error('提交失败：' + (error?.message || '请稍后重试'))
  } finally {
    submitting.value = false
  }
}

async function onPreview() {
  if (!validate()) return
  previewing.value = true
  try {
    const response: any = await request.post('/v1/enterprise/calc/run', {
      period: form.period,
      output: form.output,
      outputUnit: 't',
      items: buildItems()
    })
    const result = response?.data
    if (!result) throw new Error('后端未返回核算结果')
    await ElMessageBox.alert(
      `范围一：${result.scope1 ?? '—'} kgCO₂e\n` +
      `范围二：${result.scope2 ?? '—'} kgCO₂e\n` +
      `范围三：${result.scope3 ?? '—'} kgCO₂e\n` +
      `合计：${result.total ?? '—'} kgCO₂e\n` +
      `产品碳强度：${result.intensity ?? '—'} ${result.intensityUnit || 'kgCO₂e/t'}`,
      '后端核算预览',
      { confirmButtonText: '知道了' }
    )
  } catch (error: any) {
    if (error !== 'cancel' && error?.message !== 'cancel') {
      ElMessage.error('核算预览失败：' + (error?.message || '请稍后重试'))
    }
  } finally {
    previewing.value = false
  }
}

function statusTagType(status: string) {
  return status === '已提交' ? 'success' : 'warning'
}

function exportRecords() {
  if (!filteredRecords.value.length) {
    ElMessage.warning('当前没有可导出的填报记录')
    return
  }
  const head = ['核算期', '原煤', '电力', '运输', '排放(tCO₂e)', '状态']
  const body = filteredRecords.value.map((r) => [r.period, r.coal, r.power, r.freight, r.total, r.status])
  const csv = '\uFEFF' + [head, ...body].map((row) => row.map((cell) => String(cell)).join(',')).join('\r\n')
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' })
  const anchor = document.createElement('a')
  anchor.href = URL.createObjectURL(blob)
  anchor.download = `碳数据填报记录_${new Date().toISOString().slice(0, 10)}.csv`
  anchor.click()
  URL.revokeObjectURL(anchor.href)
  ElMessage.success('填报记录已导出（共 ' + filteredRecords.value.length + ' 期）')
}

watch(() => [form.period, form.coal, form.power, form.freight, form.output], () => {
  savedIds.value = []
  savedPeriod.value = ''
})

onMounted(loadRecords)
</script>

<style scoped lang="scss">
.error-alert { margin-bottom: 16px; }
.entry-grid { display: grid; grid-template-columns: 5fr 6fr; gap: 16px; align-items: start; }
.unit { margin-left: 10px; color: var(--qn-text-3); font-size: 12px; }
.factor-line { margin-left: 10px; color: var(--qn-text-3); font-size: 12px; }
.scope-tag { font-size: 12.5px; font-weight: 600; letter-spacing: 1px;
  &.scope1 { color: #00a97e; } &.scope2 { color: #00a3d1; } &.scope3 { color: #a06bff; }
}
.filters { display: flex; gap: 8px; }
@media (max-width: 1100px) { .entry-grid { grid-template-columns: 1fr; } }
</style>
