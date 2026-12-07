<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('碳数据填报', 'Carbon Data Entry') }}</div>
      <div class="sub">{{ t('按月填报原煤消耗、外购电力与运输周转量，排放量由后端核算引擎计算并按范围入库', 'Report coal consumption, purchased electricity and freight volume monthly. Emissions are calculated by the backend engine and stored by scope') }}</div>
    </div>

    <el-alert v-if="loadError" class="error-alert" type="error" :closable="false" show-icon
      :title="loadError" />

    <div class="entry-grid">
      <!-- 左：填报表单 -->
      <div class="page-card">
        <div class="page-card-title">
          <h3>{{ form.period || t('未选择核算期', 'No period selected') }} · {{ t('活动数据', 'Activity Data') }}</h3>
          <el-tag type="success" size="small" round>{{ t('后端核算', 'Backend Calculation') }}</el-tag>
        </div>
        <el-form :model="form" label-width="130px" label-position="left">
          <el-form-item :label="t('核算期', 'Reporting Period')" required>
            <el-input v-model="form.period" :placeholder="t('YYYY-MM', 'YYYY-MM')" style="width: 62%" />
          </el-form-item>
          <el-form-item :label="t('产品', 'Product')" required>
            <el-select v-model="form.productId" style="width: 62%" :placeholder="t('请选择产品', 'Select product')" :loading="productsLoading">
              <el-option v-for="item in products" :key="item.id" :label="item.product_name" :value="item.id" />
            </el-select>
          </el-form-item>
          <el-divider content-position="left"><span class="scope-tag scope1">{{ t('范围一 · 直接排放（原煤燃烧）', 'Scope 1 · Direct Emissions (Coal Combustion)') }}</span></el-divider>
          <el-form-item :label="t('原煤消耗量', 'Coal Consumption')" required>
            <el-input-number v-model="form.coal" :min="0" :step="100" style="width: 62%" controls-position="right" />
            <span class="unit">{{ coalFactorSource?.unit || t('单位待配置', 'Unit pending') }} / {{ t('月', 'month') }}</span>
            <div class="factor-line">{{ t('因子：', 'Factor: ') }}{{ factorText(coalFactorSource) }}</div>
          </el-form-item>
          <el-divider content-position="left"><span class="scope-tag scope2">{{ t('范围二 · 间接排放（外购电力）', 'Scope 2 · Indirect Emissions (Purchased Electricity)') }}</span></el-divider>
          <el-form-item :label="t('外购电量', 'Purchased Electricity')" required>
            <el-input-number v-model="form.power" :min="0" :step="1000" style="width: 62%" controls-position="right" />
            <span class="unit">{{ powerFactorSource?.unit || t('单位待配置', 'Unit pending') }} / {{ t('月', 'month') }}</span>
            <div class="factor-line">{{ t('因子：', 'Factor: ') }}{{ factorText(powerFactorSource) }}</div>
          </el-form-item>
          <el-divider content-position="left"><span class="scope-tag scope3">{{ t('范围三 · 运输排放', 'Scope 3 · Transport Emissions') }}</span></el-divider>
          <el-form-item :label="t('运输周转量', 'Freight Volume')">
            <el-input-number v-model="form.freight" :min="0" :step="1000" style="width: 62%" controls-position="right" />
            <span class="unit">{{ freightFactorSource?.unit || t('单位待配置', 'Unit pending') }} / {{ t('月', 'month') }}</span>
            <div class="factor-line">{{ t('因子：', 'Factor: ') }}{{ factorText(freightFactorSource) }}</div>
          </el-form-item>
          <el-form-item :label="t('产品产量', 'Product Output')" required>
            <el-input-number v-model="form.output" :min="0" :step="100" style="width: 62%" controls-position="right" />
            <span class="unit">t / {{ t('月', 'month') }}</span>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="saving" @click="onSave">{{ t('保存草稿', 'Save Draft') }}</el-button>
            <el-button type="success" plain :loading="submitting" @click="onSubmit">{{ t('校验并提交', 'Validate & Submit') }}</el-button>
            <el-button :loading="previewing" @click="onPreview">{{ t('预览核算', 'Preview Calculation') }}</el-button>
          </el-form-item>
        </el-form>
      </div>

      <!-- 右：历史记录 -->
      <div class="page-card">
        <div class="page-card-title">
          <h3>{{ t('历史填报记录', 'History Records') }}</h3>
          <div class="filters">
            <el-select v-model="year" style="width: 110px" size="small" :placeholder="t('全部年份', 'All Years')" clearable>
              <el-option v-for="y in years" :key="y" :label="y + t(' 年', '')" :value="y" />
            </el-select>
            <el-button size="small" type="primary" plain :disabled="!records.length" @click="exportRecords">
              <el-icon><Download /></el-icon>{{ t('导出', 'Export') }}
            </el-button>
          </div>
        </div>
        <el-table :data="filteredRecords" size="small" stripe v-loading="loading">
          <el-table-column prop="period" :label="t('核算期', 'Period')" width="92" />
          <el-table-column prop="coal" :label="t('原煤', 'Coal')" />
          <el-table-column prop="power" :label="t('电力', 'Power')" />
          <el-table-column prop="freight" :label="t('运输', 'Freight')" />
          <el-table-column prop="total" :label="t('排放(tCO₂e)', 'Emission (tCO₂e)')" sortable />
          <el-table-column prop="status" :label="t('状态', 'Status')" width="90">
            <template #default="{ row }">
              <el-tag :type="statusTagType(row.status)" size="small" round>{{ statusText(row.status) }}</el-tag>
            </template>
          </el-table-column>
          <template #empty>
            <EmptyState :title="t('暂无填报记录', 'No records yet')" :desc="t('填写左侧活动数据并保存后，记录将在这里展示', 'Fill and save activity data on the left, records will appear here')" />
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
import { t } from '@/utils/i18n'

interface ApiRow {
  id?: number
  orgId?: number
  productId?: number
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

interface ProductOption {
  id: number
  product_name: string
}

interface FactorSource {
  activityName: string
  unit: string
  factorValue: number
  factorId?: number
  factorName?: string
  source?: 'history' | 'library'
}

interface FactorOption {
  id: number
  factorCode?: string
  factorName: string
  category?: string
  factorValue: number | string
  unit: string
  scope: string
  factorYear?: number
  geoScope?: string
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
  productId: undefined as number | undefined,
  coal: undefined as number | undefined,
  power: undefined as number | undefined,
  freight: undefined as number | undefined,
  output: undefined as number | undefined
})

const products = ref<ProductOption[]>([])
const productsLoading = ref(false)
const factorOptions = ref<FactorOption[]>([])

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
    .filter((r) => r.factorId != null)
    .filter((r) => r.factorValue != null && Number.isFinite(Number(r.factorValue)) && Number(r.factorValue) > 0)
    .sort((a, b) => String(b.createTime || b.period || '').localeCompare(String(a.createTime || a.period || '')))
  const row = rows[0]
  if (!row) return null
  return {
    activityName: row.activityName,
    unit: row.unit,
    factorValue: Number(row.factorValue),
    factorId: row.factorId,
    source: 'history'
  }
}

/** 历史因子仍存在于现行因子库时优先复用，否则回退到因子库默认因子。 */
function currentHistoryFactor(scope: string, keyword: string): FactorSource | null {
  const source = latestFactor(scope, keyword)
  if (!source || source.factorId == null) return null
  if (!factorOptions.value.length) return source
  return factorOptions.value.some((f) => Number(f.id) === Number(source.factorId)) ? source : null
}

/** 按范围与名称关键词挑选现行因子；原煤/电力/公路等首选关键词优先。 */
function libraryFactor(scope: string, keywords: string[], activityName: string): FactorSource | null {
  const rank = (name: string) => {
    const index = keywords.findIndex((keyword) => name.includes(keyword))
    return index < 0 ? 99 : index
  }
  const row = factorOptions.value
    .filter((f) => String(f.scope) === scope && Number(f.factorValue) > 0)
    .filter((f) => rank(String(f.factorName)) < 99)
    .sort((a, b) => {
      const byRank = rank(String(a.factorName)) - rank(String(b.factorName))
      if (byRank) return byRank
      const byProvince = Number(b.geoScope === 'PROVINCE_GZ') - Number(a.geoScope === 'PROVINCE_GZ')
      if (byProvince) return byProvince
      const byYear = Number(b.factorYear || 0) - Number(a.factorYear || 0)
      if (byYear) return byYear
      return Number(b.id) - Number(a.id)
    })[0]
  return row ? {
    activityName,
    unit: row.unit,
    factorValue: Number(row.factorValue),
    factorId: row.id,
    factorName: row.factorName,
    source: 'library'
  } : null
}

const coalFactorSource = computed(() => currentHistoryFactor('1', '煤')
  ?? libraryFactor('1', ['原煤', '煤'], '原煤'))
const powerFactorSource = computed(() => currentHistoryFactor('2', '电')
  ?? libraryFactor('2', ['电力', '电网', '供电'], '电力（外购）'))
const freightFactorSource = computed(() => currentHistoryFactor('3', '运输')
  ?? libraryFactor('3', ['公路', '运输'], '公路运输'))

function factorText(source: FactorSource | null): string {
  if (!source) return t('暂无可用因子，请先在因子库配置生效版本', 'No active factor; configure one in the factor library first')
  const origin = source.source === 'library' ? t('因子库', 'factor library') : t('活动数据', 'activity data')
  const name = source.factorName ? ` · ${source.factorName}` : ''
  return `${source.factorValue}（${origin}${name}）`
}

async function loadFactors() {
  try {
    const response = await request.get('/v1/enterprise/energy-data/factors') as { data?: FactorOption[] }
    factorOptions.value = Array.isArray(response?.data) ? response.data : []
  } catch {
    factorOptions.value = []
  }
}

async function loadProducts() {
  productsLoading.value = true
  try {
    const response = await request.get('/v1/enterprise/passport/products') as { data?: ProductOption[] }
    const list = Array.isArray(response?.data) ? response.data : []
    products.value = list.map((item) => ({ id: Number(item.id), product_name: item.product_name }))
    if (!form.productId && products.value.length) form.productId = products.value[0].id
  } catch {
    products.value = []
  } finally {
    productsLoading.value = false
  }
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
      if (!latestPeriod) throw new Error(t('后端活动数据缺少有效核算期', 'Backend activity data missing valid period'))
      const reportResponse: any = await request.get('/v1/enterprise/report/' + encodeURIComponent(latestPeriod))
      if (reportResponse?.data?.source !== 'DB') {
        throw new Error(t('后端未返回真实活动数据报告，已停止展示演示记录', 'Backend did not return real report, demo records stopped'))
      }
    }
  } catch (error: any) {
    rawList.value = []
    loadError.value = t('历史填报记录加载失败：', 'Failed to load history records: ') + (error?.message || t('请稍后重试', 'Please try again later'))
  } finally {
    loading.value = false
  }
}

function validate(): boolean {
  if (!/^\d{4}-\d{2}$/.test(form.period)) {
    ElMessage.warning(t('请填写有效的核算期，格式为 YYYY-MM', 'Please enter valid period in YYYY-MM format'))
    return false
  }
  if (!form.productId) {
    ElMessage.warning(t('请选择产品', 'Please select a product'))
    return false
  }
  if (!form.coal && !form.power) {
    ElMessage.warning(t('原煤消耗与外购电量至少填报一项', 'At least one of coal or electricity must be reported'))
    return false
  }
  if (!form.output || form.output <= 0) {
    ElMessage.warning(t('产品产量为必填项，且必须大于 0', 'Product output is required and must be greater than 0'))
    return false
  }
  if (form.coal && !coalFactorSource.value) {
    ElMessage.warning(t('原煤排放因子尚未从后端因子库获取，暂不能保存', 'Coal emission factor not yet available from factor library, cannot save'))
    return false
  }
  if (form.power && !powerFactorSource.value) {
    ElMessage.warning(t('外购电力排放因子尚未从后端因子库获取，暂不能保存', 'Electricity emission factor not yet available from factor library, cannot save'))
    return false
  }
  if (form.freight && !freightFactorSource.value) {
    ElMessage.warning(t('运输排放因子尚未从后端因子库获取，暂不能保存', 'Freight emission factor not yet available from factor library, cannot save'))
    return false
  }
  return true
}

function buildItems(): ApiRow[] {
  const items: ApiRow[] = []
  if (form.coal && coalFactorSource.value) {
    const source = coalFactorSource.value
    items.push({
      period: form.period, productId: form.productId, periodType: 'MONTH', activityType: 'ENERGY',
      activityName: source.activityName, quantity: form.coal, unit: source.unit,
      factorId: source.factorId, factorValue: source.factorValue, scope: '1', dataStatus: 'DRAFT'
    })
  }
  if (form.power && powerFactorSource.value) {
    const source = powerFactorSource.value
    items.push({
      period: form.period, productId: form.productId, periodType: 'MONTH', activityType: 'ENERGY',
      activityName: source.activityName, quantity: form.power, unit: source.unit,
      factorId: source.factorId, factorValue: source.factorValue, scope: '2', dataStatus: 'DRAFT'
    })
  }
  if (form.freight && freightFactorSource.value) {
    const source = freightFactorSource.value
    items.push({
      period: form.period, productId: form.productId, periodType: 'MONTH', activityType: 'TRANSPORT',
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
    if (id == null) throw new Error(t('后端未返回已保存的活动数据编号', 'Backend did not return saved activity data id'))
    ids.push(Number(id))
  }
  return ids
}

async function onSave() {
  if (saving.value || submitting.value) return
  if (!validate()) return
  saving.value = true
  try {
    savedIds.value = await saveDraft()
    savedPeriod.value = form.period
    ElMessage.success(t('草稿已保存到活动数据记录（', 'Draft saved to activity records (') + savedIds.value.length + t(' 条）', ' items)'))
    await loadRecords()
  } catch (error: any) {
    ElMessage.error(t('保存失败：', 'Failed to save: ') + (error?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    saving.value = false
  }
}

async function onSubmit() {
  if (submitting.value || saving.value) return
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
    ElMessage.success(t('活动数据已提交，等待后台核算引擎汇总', 'Activity data submitted, waiting for backend calculation engine'))
    savedIds.value = []
    savedPeriod.value = ''
    await loadRecords()
  } catch (error: any) {
    ElMessage.error(t('提交失败：', 'Failed to submit: ') + (error?.message || t('请稍后重试', 'Please try again later')))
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
    if (!result) throw new Error(t('后端未返回核算结果', 'Backend did not return calculation result'))
    await ElMessageBox.alert(
      t('范围一：', 'Scope 1: ') + (result.scope1 ?? '—') + ' kgCO₂e\n' +
      t('范围二：', 'Scope 2: ') + (result.scope2 ?? '—') + ' kgCO₂e\n' +
      t('范围三：', 'Scope 3: ') + (result.scope3 ?? '—') + ' kgCO₂e\n' +
      t('合计：', 'Total: ') + (result.total ?? '—') + ' kgCO₂e\n' +
      t('产品碳强度：', 'Carbon Intensity: ') + (result.intensity ?? '—') + ' ' + (result.intensityUnit || 'kgCO₂e/t'),
      t('后端核算预览', 'Backend Calculation Preview'),
      { confirmButtonText: t('知道了', 'OK') }
    )
  } catch (error: any) {
    if (error !== 'cancel' && error?.message !== 'cancel') {
      ElMessage.error(t('核算预览失败：', 'Preview failed: ') + (error?.message || t('请稍后重试', 'Please try again later')))
    }
  } finally {
    previewing.value = false
  }
}

function statusTagType(status: string) {
  return status === '已提交' ? 'success' : 'warning'
}

function statusText(status: string) {
  return status === '已提交' ? t('已提交', 'Submitted') : t('草稿', 'Draft')
}

function exportRecords() {
  if (!filteredRecords.value.length) {
    ElMessage.warning(t('当前没有可导出的填报记录', 'No records to export'))
    return
  }
  const head = [t('核算期', 'Period'), t('原煤', 'Coal'), t('电力', 'Power'), t('运输', 'Freight'), t('排放(tCO₂e)', 'Emission (tCO₂e)'), t('状态', 'Status')]
  const body = filteredRecords.value.map((r) => [r.period, r.coal, r.power, r.freight, r.total, statusText(r.status)])
  const csv = '\uFEFF' + [head, ...body].map((row) => row.map((cell) => String(cell)).join(',')).join('\r\n')
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' })
  const anchor = document.createElement('a')
  anchor.href = URL.createObjectURL(blob)
  anchor.download = t('碳数据填报记录', 'Carbon Data Records') + '_' + new Date().toISOString().slice(0, 10) + '.csv'
  anchor.click()
  URL.revokeObjectURL(anchor.href)
  ElMessage.success(t('填报记录已导出（共 ', 'Records exported (') + filteredRecords.value.length + t(' 期）', ' periods)'))
}

watch(() => [form.period, form.productId, form.coal, form.power, form.freight, form.output], () => {
  savedIds.value = []
  savedPeriod.value = ''
})

onMounted(() => {
  void loadProducts()
  void loadFactors()
  void loadRecords()
})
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
