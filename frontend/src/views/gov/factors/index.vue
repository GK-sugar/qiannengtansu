<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">省级因子库管理</div>
      <div class="sub">排放因子、版本和审核状态统一从后端因子库读取；新增版本、生效与回滚均调用真实接口</div>
    </div>

    <el-alert v-if="loadError" type="error" show-icon :closable="false" :title="loadError" class="load-error" />

    <div class="page-card">
      <div class="page-card-title">
        <h3>因子清单</h3>
        <div class="toolbar">
          <el-button size="small" :loading="loading" @click="loadFactors">刷新</el-button>
          <el-button size="small" type="primary" :icon="Plus" @click="onAdd()">新增因子</el-button>
        </div>
      </div>

      <el-tabs v-model="tab">
        <el-tab-pane label="全部因子" name="all" />
        <el-tab-pane v-for="category in categories" :key="category" :label="categoryLabel(category)" :name="category" />
        <el-tab-pane label="版本记录" name="versions" />
      </el-tabs>

      <el-table v-if="tab !== 'versions'" :data="filteredFactors" size="small" stripe v-loading="loading">
        <el-table-column prop="factorCode" label="因子编码" width="165" />
        <el-table-column prop="factorName" label="因子名称" min-width="200" />
        <el-table-column label="分类" width="110">
          <template #default="{ row }">{{ categoryLabel(row.category) }}</template>
        </el-table-column>
        <el-table-column prop="factorValue" label="因子值" width="130" sortable>
          <template #default="{ row }">{{ formatValue(row.factorValue) }}</template>
        </el-table-column>
        <el-table-column prop="unit" label="单位" width="145" />
        <el-table-column prop="scope" label="范围" width="75" />
        <el-table-column prop="version" label="版本" width="90" />
        <el-table-column label="有效期" width="175">
          <template #default="{ row }">{{ formatDate(row.validFrom) }} ~ {{ formatDate(row.validTo) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="95">
          <template #default="{ row }"><el-tag size="small" :type="statusMeta[row.status]?.type ?? 'info'" round>{{ statusMeta[row.status]?.text ?? row.status ?? '—' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="270" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="onAdd(row)">新增版本</el-button>
            <el-button link size="small" @click="openVersions(row)">版本对比</el-button>
            <el-button v-if="row.status !== 'EFFECTIVE'" link type="success" size="small" :loading="busyId === row.id" @click="activateFactor(row)">生效</el-button>
            <el-button v-else-if="versionCount(row.factorCode) > 1" link type="warning" size="small" :loading="busyId === row.id" @click="rollbackFactor(row)">回滚</el-button>
          </template>
        </el-table-column>
        <template #empty><EmptyState title="暂无排放因子" desc="后端因子库未返回数据" /></template>
      </el-table>

      <el-table v-else :data="versionRows" size="small" v-loading="loading">
        <el-table-column prop="factorCode" label="因子编码" width="170" />
        <el-table-column prop="factorName" label="因子名称" min-width="200" />
        <el-table-column prop="version" label="版本" width="100" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }"><el-tag size="small" :type="statusMeta[row.status]?.type ?? 'info'" round>{{ statusMeta[row.status]?.text ?? row.status ?? '—' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="创建时间" width="175">
          <template #default="{ row }">{{ formatDateTime(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="审核时间" width="175">
          <template #default="{ row }">{{ formatDateTime(row.auditTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }"><el-button link type="primary" size="small" @click="openVersions(row)">查看版本</el-button></template>
        </el-table-column>
        <template #empty><EmptyState title="暂无版本记录" desc="后端因子库未返回版本数据" /></template>
      </el-table>
    </div>

    <el-dialog v-model="diffVisible" :title="`版本对比 · ${diffCode}`" width="820px">
      <el-alert v-if="diffError" type="error" show-icon :closable="false" :title="diffError" />
      <el-table v-else :data="versionDiff" size="small" border>
        <el-table-column prop="factorCode" label="因子编码" width="160" />
        <el-table-column prop="factorName" label="因子名称" min-width="180" />
        <el-table-column prop="oldVersion" label="历史版本" width="100" />
        <el-table-column prop="oldValue" label="历史值" min-width="140" />
        <el-table-column prop="newVersion" label="最新版本" width="100" />
        <el-table-column prop="newValue" label="最新值" min-width="140" />
      </el-table>
      <el-empty v-if="!diffLoading && !diffError && !versionDiff.length" description="该因子暂无可对比的历史版本" :image-size="90" />
      <template #footer><el-button type="primary" @click="diffVisible = false">关闭</el-button></template>
    </el-dialog>

    <el-dialog v-model="factorDlg" :title="baseRow ? `新增因子版本 · ${baseRow.factorCode}` : '新增因子'" width="620px">
      <el-form :model="factorForm" label-width="105px">
        <el-form-item label="因子编码"><el-input v-model="factorForm.factorCode" :disabled="!!baseRow" placeholder="因子唯一编码" /></el-form-item>
        <el-form-item label="因子名称"><el-input v-model="factorForm.factorName" /></el-form-item>
        <el-form-item label="因子分类">
          <el-select v-model="factorForm.category" style="width: 100%">
            <el-option v-for="option in categoryOptions" :key="option.value" :label="option.label" :value="option.value" />
          </el-select>
        </el-form-item>
        <el-form-item label="因子值"><el-input v-model="factorForm.factorValue" inputmode="decimal" /></el-form-item>
        <el-form-item label="单位"><el-input v-model="factorForm.unit" /></el-form-item>
        <el-form-item label="排放范围">
          <el-select v-model="factorForm.scope" style="width: 100%">
            <el-option label="范围一" value="1" />
            <el-option label="范围二" value="2" />
            <el-option label="范围三" value="3" />
          </el-select>
        </el-form-item>
        <el-form-item label="版本号"><el-input v-model="factorForm.version" placeholder="留空由后端自动生成" /></el-form-item>
        <el-form-item label="发布年度"><el-input-number v-model="factorForm.factorYear" :min="1900" :step="1" /></el-form-item>
        <el-form-item label="地域口径">
          <el-select v-model="factorForm.geoScope" style="width: 100%" clearable>
            <el-option label="全国" value="NATIONAL" />
            <el-option label="贵州" value="PROVINCE_GZ" />
            <el-option label="区域" value="REGIONAL" />
            <el-option label="CBAM 默认" value="CBAM_DEFAULT" />
          </el-select>
        </el-form-item>
        <el-form-item label="来源机构"><el-input v-model="factorForm.sourceOrg" /></el-form-item>
        <el-form-item label="生效日期"><el-date-picker v-model="factorForm.validFrom" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item label="失效日期"><el-date-picker v-model="factorForm.validTo" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
      </el-form>
      <div class="form-tip">新因子默认进入待审核状态，审核生效后才会参与企业核算。</div>
      <template #footer>
        <el-button @click="factorDlg = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveFactor">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import request from '@/utils/request'
import EmptyState from '@/components/EmptyState.vue'

interface FactorRow {
  id: number
  factorCode: string
  factorName: string
  category: string
  factorValue: number | string
  unit: string
  scope?: string
  factorYear?: number
  geoScope?: string
  version: string
  sourceOrg?: string
  validFrom?: string
  validTo?: string
  status: string
  createTime?: string
  auditTime?: string
}

const loading = ref(false)
const saving = ref(false)
const busyId = ref<number | null>(null)
const loadError = ref('')
const tab = ref('all')
const factors = ref<FactorRow[]>([])
const factorDlg = ref(false)
const baseRow = ref<FactorRow | null>(null)
const diffVisible = ref(false)
const diffLoading = ref(false)
const diffError = ref('')
const diffCode = ref('')
const factorVersions = ref<FactorRow[]>([])
const factorForm = reactive({
  factorCode: '',
  factorName: '',
  category: 'ENERGY',
  factorValue: '',
  unit: '',
  scope: '1',
  factorYear: undefined as number | undefined,
  geoScope: '',
  version: '',
  sourceOrg: '',
  validFrom: '',
  validTo: ''
})

const categoryOptions = [
  { value: 'ENERGY', label: '能源' },
  { value: 'MATERIAL', label: '物料' },
  { value: 'TRANSPORT', label: '交通' },
  { value: 'PROCESS', label: '工业过程' },
  { value: 'WASTE', label: '废弃物' }
]
const statusMeta: Record<string, { text: string; type: 'info' | 'warning' | 'success' | 'danger' }> = {
  PENDING: { text: '待审核', type: 'warning' },
  EFFECTIVE: { text: '生效中', type: 'success' },
  ARCHIVED: { text: '已归档', type: 'info' },
  EXPIRED: { text: '已失效', type: 'danger' }
}
const categories = computed(() => {
  const order = categoryOptions.map((option) => option.value)
  return [...new Set(factors.value.map((row) => row.category).filter(Boolean))].sort((a, b) => order.indexOf(a) - order.indexOf(b))
})
const filteredFactors = computed(() => tab.value === 'all' ? factors.value : factors.value.filter((row) => row.category === tab.value))
const versionRows = computed(() => [...factors.value].sort((a, b) => String(b.createTime ?? '').localeCompare(String(a.createTime ?? ''))))
const versionDiff = computed(() => {
  const rows = [...factorVersions.value].sort((a, b) => String(b.createTime ?? '').localeCompare(String(a.createTime ?? '')))
  if (rows.length < 2) return []
  const [latest, previous] = rows
  return [{
    factorCode: latest.factorCode,
    factorName: latest.factorName,
    oldVersion: previous.version,
    oldValue: `${formatValue(previous.factorValue)} ${previous.unit ?? ''}`,
    newVersion: latest.version,
    newValue: `${formatValue(latest.factorValue)} ${latest.unit ?? ''}`
  }]
})

function categoryLabel(category?: string) {
  return categoryOptions.find((option) => option.value === category)?.label ?? category ?? '—'
}
function formatValue(value: number | string | null | undefined) {
  const number = Number(value)
  return value === null || value === undefined || value === '' || !Number.isFinite(number)
    ? '—'
    : number.toLocaleString('zh-CN', { maximumFractionDigits: 6 })
}
function formatDate(value?: string) { return value ? String(value).slice(0, 10) : '—' }
function formatDateTime(value?: string) { return value ? String(value).replace('T', ' ').slice(0, 19) : '—' }
function versionCount(factorCode: string) { return factors.value.filter((row) => row.factorCode === factorCode).length }

async function loadFactors() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await request.get('/v1/gov/factors')
    factors.value = Array.isArray(res?.data) ? res.data : []
    if (tab.value !== 'all' && tab.value !== 'versions' && !categories.value.includes(tab.value)) tab.value = 'all'
  } catch (error) {
    factors.value = []
    loadError.value = error instanceof Error ? error.message : '因子库加载失败'
  } finally {
    loading.value = false
  }
}

function onAdd(row?: FactorRow) {
  baseRow.value = row ?? null
  Object.assign(factorForm, {
    factorCode: row?.factorCode ?? '',
    factorName: row?.factorName ?? '',
    category: row?.category ?? 'ENERGY',
    factorValue: '',
    unit: row?.unit ?? '',
    scope: row?.scope ?? '1',
    factorYear: row?.factorYear,
    geoScope: row?.geoScope ?? '',
    version: '',
    sourceOrg: row?.sourceOrg ?? '',
    validFrom: '',
    validTo: ''
  })
  factorDlg.value = true
}

async function saveFactor() {
  if (saving.value) return
  const value = Number(factorForm.factorValue)
  if (!factorForm.factorCode.trim() || !factorForm.factorName.trim() || !factorForm.unit.trim()) {
    ElMessage.warning('请填写因子编码、名称和单位')
    return
  }
  if (factorForm.factorValue === '' || !Number.isFinite(value) || value < 0) {
    ElMessage.warning('请填写有效的非负因子值')
    return
  }
  saving.value = true
  try {
    const res = await request.post('/v1/gov/factors', {
      factorCode: factorForm.factorCode.trim(),
      factorName: factorForm.factorName.trim(),
      category: factorForm.category,
      factorValue: value,
      unit: factorForm.unit.trim(),
      scope: factorForm.scope,
      factorYear: factorForm.factorYear,
      geoScope: factorForm.geoScope || undefined,
      version: factorForm.version.trim() || undefined,
      sourceOrg: factorForm.sourceOrg.trim() || undefined,
      validFrom: factorForm.validFrom || undefined,
      validTo: factorForm.validTo || undefined,
      status: 'PENDING'
    })
    factorDlg.value = false
    ElMessage.success(res?.data?.version ? `因子版本 ${res.data.version} 已保存` : '因子版本已保存')
    await loadFactors()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '因子保存失败')
  } finally {
    saving.value = false
  }
}

async function openVersions(row: FactorRow) {
  diffCode.value = row.factorCode
  diffVisible.value = true
  diffLoading.value = true
  diffError.value = ''
  factorVersions.value = []
  try {
    const res = await request.get('/v1/gov/factors/versions', { params: { factorCode: row.factorCode } })
    factorVersions.value = Array.isArray(res?.data) ? res.data : []
  } catch (error) {
    factorVersions.value = []
    diffError.value = error instanceof Error ? error.message : '因子版本加载失败'
  } finally {
    diffLoading.value = false
  }
}

async function activateFactor(row: FactorRow) {
  if (busyId.value !== null) return
  busyId.value = row.id
  try {
    await request.post(`/v1/gov/factors/${row.id}/activate`)
    ElMessage.success(`因子 ${row.factorCode} 版本已生效`)
    await loadFactors()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '因子生效失败')
  } finally {
    busyId.value = null
  }
}
async function rollbackFactor(row: FactorRow) {
  if (busyId.value !== null) return
  busyId.value = row.id
  try {
    await request.post(`/v1/gov/factors/${row.id}/rollback`)
    ElMessage.success(`因子 ${row.factorCode} 已回滚至上一历史版本`)
    await loadFactors()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '因子回滚失败')
  } finally {
    busyId.value = null
  }
}

onMounted(loadFactors)
</script>

<style scoped lang="scss">
.toolbar { display: flex; gap: 10px; }
.load-error { margin-bottom: 14px; }
.form-tip { margin-top: 8px; font-size: 11.5px; color: var(--qn-text-3); }
</style>
