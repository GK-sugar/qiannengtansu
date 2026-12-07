<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('产品碳足迹与 EPD', 'Product Carbon Footprint & EPD') }}</div>
      <div class="sub">{{ t('按 ISO 14067 / GB/T 24067 汇总投入项排放，计算单位产品碳足迹，并发起 EPD 环境声明', 'Aggregate input emissions per ISO 14067 / GB/T 24067, calculate unit carbon footprint, and issue EPD') }}</div>
    </div>

    <el-alert v-if="loadError" class="error-alert" type="error" :closable="false" show-icon
      :title="loadError" />

    <div class="grid">
      <div class="page-card">
        <div class="page-card-title">
          <h3>{{ t('足迹计算', 'Footprint Calculation') }}</h3>
          <el-tag v-if="form.standard" size="small" round type="success">{{ form.standard }}</el-tag>
        </div>
        <el-form label-width="110px" label-position="left">
          <el-form-item :label="t('产品名称', 'Product Name')"><el-input v-model="form.productName" :placeholder="t('请输入产品名称', 'Enter product name')" /></el-form-item>
          <el-form-item :label="t('核算期', 'Period')"><el-input v-model="form.period" placeholder="YYYY-MM" /></el-form-item>
          <el-form-item :label="t('产量', 'Output')">
            <el-input-number v-model="form.output" :min="0" :step="100" style="width:55%" /><span class="unit">t</span>
          </el-form-item>
          <el-form-item :label="t('功能单位', 'Functional Unit')"><el-input v-model="form.functionalUnit" :placeholder="t('如：1 t', 'e.g. 1 t')" /></el-form-item>
          <el-form-item :label="t('核算标准', 'Standard')">
            <el-select v-model="form.standard" style="width:60%" :placeholder="t('请选择标准', 'Select standard')" clearable>
              <el-option label="ISO 14067" value="ISO14067" />
              <el-option label="GB/T 24067" value="GB_T_24067" />
              <el-option label="PAS 2050" value="PAS2050" />
            </el-select>
          </el-form-item>
          <el-form-item :label="t('系统边界', 'System Boundary')"><el-input v-model="form.boundary" :placeholder="t('请输入系统边界', 'Enter system boundary')" /></el-form-item>
        </el-form>

        <div class="items-head">
          <b>{{ t('投入项', 'Inputs') }}</b>
          <el-button size="small" plain @click="addItem">{{ t('新增投入项', 'Add Input') }}</el-button>
        </div>
        <el-table :data="items" size="small" border>
          <el-table-column :label="t('名称', 'Name')" min-width="110">
            <template #default="{ row }"><el-input v-model="row.activityName" size="small" :placeholder="t('投入项名称', 'Input name')" /></template>
          </el-table-column>
          <el-table-column :label="t('数量', 'Quantity')" width="120">
            <template #default="{ row }"><el-input-number v-model="row.quantity" :min="0" size="small" controls-position="right" style="width:100%" /></template>
          </el-table-column>
          <el-table-column :label="t('单位', 'Unit')" width="90">
            <template #default="{ row }"><el-input v-model="row.unit" size="small" placeholder="t" /></template>
          </el-table-column>
          <el-table-column :label="t('因子(kg/单位)', 'Factor (kg/unit)')" width="130">
            <template #default="{ row }"><el-input-number v-model="row.factorValue" :min="0" :step="10" size="small" controls-position="right" style="width:100%" /></template>
          </el-table-column>
          <el-table-column :label="t('范围', 'Scope')" width="90">
            <template #default="{ row }">
              <el-select v-model="row.scope" size="small" :placeholder="t('请选择', 'Select')" clearable>
                <el-option label="1" value="1" /><el-option label="2" value="2" /><el-option label="3" value="3" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column width="60" align="center">
            <template #default="{ $index }"><el-button link type="danger" @click="items.splice($index, 1)">{{ t('删', 'Del') }}</el-button></template>
          </el-table-column>
          <template #empty>
            <EmptyState :title="t('暂无投入项', 'No inputs yet')" :desc="t('点击「新增投入项」后填写真实活动数据', 'Click Add Input to enter activity data')" />
          </template>
        </el-table>
        <el-button type="primary" class="compute-btn" :loading="computing" @click="compute">{{ t('计算并保存', 'Calculate & Save') }}</el-button>
      </div>

      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('足迹记录', 'Footprint Records') }}</h3><el-button size="small" :loading="loading" @click="load">{{ t('刷新', 'Refresh') }}</el-button></div>
        <el-table :data="rows" size="small" stripe v-loading="loading">
          <el-table-column prop="product_name" :label="t('产品', 'Product')" min-width="130" />
          <el-table-column prop="period" :label="t('核算期', 'Period')" width="90" />
          <el-table-column prop="per_unit" :label="t('单位足迹', 'Unit Footprint')" width="120" />
          <el-table-column prop="standard" :label="t('标准', 'Standard')" width="110" />
          <el-table-column :label="'EPD'" width="190">
            <template #default="{ row }">
              <el-button v-if="row.epd_file_id" size="small" link type="success" @click="downloadEpdCert(row)">{{ t('下载 EPD 证书', 'Download EPD Certificate') }}</el-button>
              <template v-else-if="row.epd_no">
                <el-tooltip :content="row.epd_no" placement="top">
                  <el-tag size="small" :type="statusTagType('EPD_STATUS', row.epd_status)" round>{{ dictLabel('EPD_STATUS', row.epd_status) }}</el-tag>
                </el-tooltip>
              </template>
              <el-button v-else size="small" link type="primary" @click="declareEpd(row.id)">{{ t('发起 EPD', 'Issue EPD') }}</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <EmptyState :title="t('暂无足迹记录', 'No footprint records')" :desc="t('完成投入项核算后，记录将在这里展示', 'Records appear after calculation')" />
          </template>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="resultVisible" :title="t('产品碳足迹结果', 'Product Footprint Result')" width="460px">
      <el-descriptions v-if="result" :column="2" border size="small">
        <el-descriptions-item :label="t('产品', 'Product')">{{ result.productName }}</el-descriptions-item>
        <el-descriptions-item :label="t('总量', 'Total')">{{ result.totalCo2e }} kgCO₂e</el-descriptions-item>
        <el-descriptions-item :label="t('单位足迹', 'Unit Footprint')">{{ result.perUnit }} kgCO₂e/{{ result.unit }}</el-descriptions-item>
        <el-descriptions-item :label="t('标准', 'Standard')">{{ result.standard }}</el-descriptions-item>
        <el-descriptions-item :label="t('范围一', 'Scope 1')">{{ result.scope1 }} kgCO₂e</el-descriptions-item>
        <el-descriptions-item :label="t('范围二', 'Scope 2')">{{ result.scope2 }} kgCO₂e</el-descriptions-item>
        <el-descriptions-item :label="t('范围三', 'Scope 3')">{{ result.scope3 }} kgCO₂e</el-descriptions-item>
      </el-descriptions>
      <template #footer><el-button type="primary" @click="resultVisible = false">{{ t('知道了', 'OK') }}</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import EmptyState from '@/components/EmptyState.vue'
import { t } from '@/utils/i18n'
import { dictLabel, statusTagType } from '@/utils/statusDict'
import { downloadFileById } from '@/utils/file'
import { errorMessage } from '@/types/api'

interface FootprintItem {
  activityType: string
  activityName: string
  quantity?: number
  unit: string
  factorValue?: number
  scope: string
}

interface FootprintRow {
  id: number
  epd_no?: string
  epd_status?: string
  epd_file_id?: number | null
}

const rows = ref<FootprintRow[]>([])
const loading = ref(false)
const computing = ref(false)
const loadError = ref('')
const resultVisible = ref(false)
const result = ref<any>(null)

const form = reactive({
  productName: '',
  period: '',
  output: undefined as number | undefined,
  functionalUnit: '',
  standard: '',
  boundary: ''
})
const items = ref<FootprintItem[]>([])

function addItem() {
  items.value.push({ activityType: 'MATERIAL', activityName: '', quantity: undefined, unit: 't', factorValue: undefined, scope: '' })
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const response: any = await request.get('/v1/enterprise/product-footprint/list')
    rows.value = Array.isArray(response?.data) ? response.data : []
  } catch (error: any) {
    rows.value = []
    loadError.value = t('足迹记录加载失败：', 'Failed to load footprint records: ') + (error?.message || t('请稍后重试', 'Please try again later'))
  } finally {
    loading.value = false
  }
}

function validate(): boolean {
  if (!form.productName.trim() || !/^\d{4}-\d{2}$/.test(form.period)) {
    ElMessage.warning(t('请填写产品名称和有效的核算期（YYYY-MM）', 'Enter product name and valid period (YYYY-MM)'))
    return false
  }
  if (!form.output || form.output <= 0) {
    ElMessage.warning(t('产量必须大于 0', 'Output must be greater than 0'))
    return false
  }
  if (!form.functionalUnit.trim() || !form.standard || !form.boundary.trim()) {
    ElMessage.warning(t('请填写功能单位、核算标准和系统边界', 'Enter functional unit, standard and boundary'))
    return false
  }
  if (!items.value.length) {
    ElMessage.warning(t('请至少新增一条投入项', 'Add at least one input'))
    return false
  }
  const invalid = items.value.some((item) =>
    !item.activityName.trim() || !item.unit.trim() || !item.scope ||
    item.quantity == null || item.quantity <= 0 || item.factorValue == null || item.factorValue <= 0
  )
  if (invalid) {
    ElMessage.warning(t('请完整填写每条投入项，数量与因子必须大于 0', 'Complete each input; quantity and factor must be > 0'))
    return false
  }
  return true
}

async function compute() {
  if (!validate()) return
  computing.value = true
  try {
    const response: any = await request.post('/v1/enterprise/product-footprint/compute', { ...form, items: items.value })
    if (!response?.data?.saved) throw new Error(t('后端未返回已保存的足迹结果', 'Backend did not return saved result'))
    result.value = response.data
    resultVisible.value = true
    await load()
  } catch (error: any) {
    ElMessage.error(t('计算失败：', 'Calculation failed: ') + (error?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    computing.value = false
  }
}

async function declareEpd(id: number) {
  try {
    const response: any = await request.post(`/v1/enterprise/product-footprint/${id}/epd`)
    if (!response?.data?.epdNo) throw new Error(t('后端未返回 EPD 声明编号', 'Backend did not return EPD number'))
    ElMessage.success(t('EPD 声明已生成：', 'EPD issued: ') + response.data.epdNo)
    await load()
  } catch (error: any) {
    ElMessage.error(t('声明失败：', 'EPD failed: ') + (error?.message || t('请稍后重试', 'Please try again later')))
  }
}

async function downloadEpdCert(row: FootprintRow) {
  if (!row.epd_file_id) return
  try {
    await downloadFileById(row.epd_file_id, `${row.epd_no || 'EPD'}_EPD环境声明.html`)
  } catch (error) {
    ElMessage.error(t('证书下载失败：', 'Certificate download failed: ') + errorMessage(error, t('请稍后重试', 'Please try again later')))
  }
}

onMounted(load)
</script>

<style scoped lang="scss">
.error-alert { margin-bottom: 16px; }
.grid { display: grid; grid-template-columns: 6fr 5fr; gap: 16px; align-items: start; }
.items-head { display: flex; justify-content: space-between; align-items: center; margin: 6px 0 10px; }
.compute-btn { margin-top: 14px; width: 100%; }
.unit { margin-left: 10px; color: var(--qn-text-3); font-size: 12px; }
@media (max-width: 1100px) { .grid { grid-template-columns: 1fr; } }
</style>
