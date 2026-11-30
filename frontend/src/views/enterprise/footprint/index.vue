<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">产品碳足迹与 EPD</div>
      <div class="sub">按 ISO 14067 / GB/T 24067 汇总投入项排放，计算单位产品碳足迹，并发起 EPD 环境声明</div>
    </div>

    <el-alert v-if="loadError" class="error-alert" type="error" :closable="false" show-icon
      :title="loadError" />

    <div class="grid">
      <div class="page-card">
        <div class="page-card-title">
          <h3>足迹计算</h3>
          <el-tag v-if="form.standard" size="small" round type="success">{{ form.standard }}</el-tag>
        </div>
        <el-form label-width="110px" label-position="left">
          <el-form-item label="产品名称"><el-input v-model="form.productName" placeholder="请输入产品名称" /></el-form-item>
          <el-form-item label="核算期"><el-input v-model="form.period" placeholder="YYYY-MM" /></el-form-item>
          <el-form-item label="产量">
            <el-input-number v-model="form.output" :min="0" :step="100" style="width:55%" /><span class="unit">t</span>
          </el-form-item>
          <el-form-item label="功能单位"><el-input v-model="form.functionalUnit" placeholder="如：1 t" /></el-form-item>
          <el-form-item label="核算标准">
            <el-select v-model="form.standard" style="width:60%" placeholder="请选择标准" clearable>
              <el-option label="ISO 14067" value="ISO14067" />
              <el-option label="GB/T 24067" value="GB_T_24067" />
              <el-option label="PAS 2050" value="PAS2050" />
            </el-select>
          </el-form-item>
          <el-form-item label="系统边界"><el-input v-model="form.boundary" placeholder="请输入系统边界" /></el-form-item>
        </el-form>

        <div class="items-head">
          <b>投入项</b>
          <el-button size="small" plain @click="addItem">新增投入项</el-button>
        </div>
        <el-table :data="items" size="small" border>
          <el-table-column label="名称" min-width="110">
            <template #default="{ row }"><el-input v-model="row.activityName" size="small" placeholder="投入项名称" /></template>
          </el-table-column>
          <el-table-column label="数量" width="120">
            <template #default="{ row }"><el-input-number v-model="row.quantity" :min="0" size="small" controls-position="right" style="width:100%" /></template>
          </el-table-column>
          <el-table-column label="单位" width="90">
            <template #default="{ row }"><el-input v-model="row.unit" size="small" placeholder="t" /></template>
          </el-table-column>
          <el-table-column label="因子(kg/单位)" width="130">
            <template #default="{ row }"><el-input-number v-model="row.factorValue" :min="0" :step="10" size="small" controls-position="right" style="width:100%" /></template>
          </el-table-column>
          <el-table-column label="范围" width="90">
            <template #default="{ row }">
              <el-select v-model="row.scope" size="small" placeholder="请选择" clearable>
                <el-option label="一" value="1" /><el-option label="二" value="2" /><el-option label="三" value="3" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column width="60" align="center">
            <template #default="{ $index }"><el-button link type="danger" @click="items.splice($index, 1)">删</el-button></template>
          </el-table-column>
          <template #empty>
            <EmptyState title="暂无投入项" desc="点击「新增投入项」后填写真实活动数据" />
          </template>
        </el-table>
        <el-button type="primary" class="compute-btn" :loading="computing" @click="compute">计算并保存</el-button>
      </div>

      <div class="page-card">
        <div class="page-card-title"><h3>足迹记录</h3><el-button size="small" :loading="loading" @click="load">刷新</el-button></div>
        <el-table :data="rows" size="small" stripe v-loading="loading">
          <el-table-column prop="product_name" label="产品" min-width="130" />
          <el-table-column prop="period" label="核算期" width="90" />
          <el-table-column prop="per_unit" label="单位足迹" width="120" />
          <el-table-column prop="standard" label="标准" width="110" />
          <el-table-column label="EPD" width="150">
            <template #default="{ row }">
              <template v-if="row.epd_no">
                <el-tag size="small" type="success" round>{{ row.epd_no }}</el-tag>
              </template>
              <el-button v-else size="small" link type="primary" @click="declareEpd(row.id)">发起 EPD</el-button>
            </template>
          </el-table-column>
          <template #empty>
            <EmptyState title="暂无足迹记录" desc="完成投入项核算后，记录将在这里展示" />
          </template>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="resultVisible" title="产品碳足迹结果" width="460px">
      <el-descriptions v-if="result" :column="2" border size="small">
        <el-descriptions-item label="产品">{{ result.productName }}</el-descriptions-item>
        <el-descriptions-item label="总量">{{ result.totalCo2e }} kgCO₂e</el-descriptions-item>
        <el-descriptions-item label="单位足迹">{{ result.perUnit }} kgCO₂e/{{ result.unit }}</el-descriptions-item>
        <el-descriptions-item label="标准">{{ result.standard }}</el-descriptions-item>
        <el-descriptions-item label="范围一">{{ result.scope1 }} kgCO₂e</el-descriptions-item>
        <el-descriptions-item label="范围二">{{ result.scope2 }} kgCO₂e</el-descriptions-item>
        <el-descriptions-item label="范围三">{{ result.scope3 }} kgCO₂e</el-descriptions-item>
      </el-descriptions>
      <template #footer><el-button type="primary" @click="resultVisible = false">知道了</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import EmptyState from '@/components/EmptyState.vue'

interface FootprintItem {
  activityType: string
  activityName: string
  quantity?: number
  unit: string
  factorValue?: number
  scope: string
}

const rows = ref<any[]>([])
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
    loadError.value = '足迹记录加载失败：' + (error?.message || '请稍后重试')
  } finally {
    loading.value = false
  }
}

function validate(): boolean {
  if (!form.productName.trim() || !/^\d{4}-\d{2}$/.test(form.period)) {
    ElMessage.warning('请填写产品名称和有效的核算期（YYYY-MM）')
    return false
  }
  if (!form.output || form.output <= 0) {
    ElMessage.warning('产量必须大于 0')
    return false
  }
  if (!form.functionalUnit.trim() || !form.standard || !form.boundary.trim()) {
    ElMessage.warning('请填写功能单位、核算标准和系统边界')
    return false
  }
  if (!items.value.length) {
    ElMessage.warning('请至少新增一条投入项')
    return false
  }
  const invalid = items.value.some((item) =>
    !item.activityName.trim() || !item.unit.trim() || !item.scope ||
    item.quantity == null || item.quantity <= 0 || item.factorValue == null || item.factorValue <= 0
  )
  if (invalid) {
    ElMessage.warning('请完整填写每条投入项，数量与因子必须大于 0')
    return false
  }
  return true
}

async function compute() {
  if (!validate()) return
  computing.value = true
  try {
    const response: any = await request.post('/v1/enterprise/product-footprint/compute', { ...form, items: items.value })
    if (!response?.data?.saved) throw new Error('后端未返回已保存的足迹结果')
    result.value = response.data
    resultVisible.value = true
    await load()
  } catch (error: any) {
    ElMessage.error('计算失败：' + (error?.message || '请稍后重试'))
  } finally {
    computing.value = false
  }
}

async function declareEpd(id: number) {
  try {
    const response: any = await request.post(`/v1/enterprise/product-footprint/${id}/epd`)
    if (!response?.data?.epdNo) throw new Error('后端未返回 EPD 声明编号')
    ElMessage.success('EPD 声明已生成：' + response.data.epdNo)
    await load()
  } catch (error: any) {
    ElMessage.error('声明失败：' + (error?.message || '请稍后重试'))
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
