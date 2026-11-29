<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">产品碳足迹与 EPD</div>
      <div class="sub">按 ISO 14067 / GB/T 24067 汇总投入项排放，计算单位产品碳足迹，并可发起 EPD 环境声明</div>
    </div>

    <div class="grid">
      <div class="page-card">
        <div class="page-card-title"><h3>足迹计算</h3><el-tag size="small" round type="success">{{ form.standard }}</el-tag></div>
        <el-form label-width="110px" label-position="left">
          <el-form-item label="产品名称"><el-input v-model="form.productName" /></el-form-item>
          <el-form-item label="核算期"><el-input v-model="form.period" placeholder="YYYY-MM" /></el-form-item>
          <el-form-item label="产量"><el-input-number v-model="form.output" :min="1" :step="100" style="width:55%" /><span class="unit">t</span></el-form-item>
          <el-form-item label="功能单位"><el-input v-model="form.functionalUnit" /></el-form-item>
          <el-form-item label="核算标准">
            <el-select v-model="form.standard" style="width:60%">
              <el-option label="ISO 14067" value="ISO14067" />
              <el-option label="GB/T 24067" value="GB_T_24067" />
              <el-option label="PAS 2050" value="PAS2050" />
            </el-select>
          </el-form-item>
          <el-form-item label="系统边界"><el-input v-model="form.boundary" /></el-form-item>
        </el-form>

        <div class="items-head">
          <b>投入项</b>
          <el-button size="small" plain @click="addItem">新增投入项</el-button>
        </div>
        <el-table :data="items" size="small" border>
          <el-table-column label="名称" min-width="110">
            <template #default="{ row }"><el-input v-model="row.activityName" size="small" /></template>
          </el-table-column>
          <el-table-column label="数量" width="120">
            <template #default="{ row }"><el-input-number v-model="row.quantity" :min="0" size="small" controls-position="right" style="width:100%" /></template>
          </el-table-column>
          <el-table-column label="因子(kg/t)" width="130">
            <template #default="{ row }"><el-input-number v-model="row.factorValue" :min="0" :step="10" size="small" controls-position="right" style="width:100%" /></template>
          </el-table-column>
          <el-table-column label="范围" width="90">
            <template #default="{ row }">
              <el-select v-model="row.scope" size="small">
                <el-option label="一" value="1" /><el-option label="二" value="2" /><el-option label="三" value="3" />
              </el-select>
            </template>
          </el-table-column>
          <el-table-column width="60" align="center">
            <template #default="{ $index }"><el-button link type="danger" @click="items.splice($index, 1)">删</el-button></template>
          </el-table-column>
        </el-table>
        <el-button type="primary" class="compute-btn" :loading="computing" @click="compute">计算并保存</el-button>
      </div>

      <div class="page-card">
        <div class="page-card-title"><h3>足迹记录</h3><el-button size="small" @click="load">刷新</el-button></div>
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
        </el-table>
      </div>
    </div>

    <el-dialog v-model="resultVisible" title="产品碳足迹结果" width="460px">
      <el-descriptions v-if="result" :column="2" border size="small">
        <el-descriptions-item label="产品">{{ result.productName }}</el-descriptions-item>
        <el-descriptions-item label="总量">{{ result.totalCo2e }} tCO₂e</el-descriptions-item>
        <el-descriptions-item label="单位足迹">{{ result.perUnit }} kgCO₂e/{{ result.unit }}</el-descriptions-item>
        <el-descriptions-item label="标准">{{ result.standard }}</el-descriptions-item>
        <el-descriptions-item label="范围一">{{ result.scope1 }}</el-descriptions-item>
        <el-descriptions-item label="范围二/三">{{ result.scope2 }} / {{ result.scope3 }}</el-descriptions-item>
      </el-descriptions>
      <template #footer><el-button type="primary" @click="resultVisible = false">知道了</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'

const rows = ref<any[]>([])
const loading = ref(false)
const computing = ref(false)
const resultVisible = ref(false)
const result = ref<any>(null)

const form = reactive({
  productName: '洗选精煤',
  period: new Date().toISOString().slice(0, 7),
  output: 20000,
  functionalUnit: '1 t',
  standard: 'ISO14067',
  boundary: '摇篮到大门（Cradle-to-Gate）'
})
const items = ref<any[]>([
  { activityType: 'ENERGY', activityName: '原煤', quantity: 6800, unit: 't', factorValue: 2017.4, scope: '1' },
  { activityType: 'ENERGY', activityName: '外购电力', quantity: 462000, unit: 'kWh', factorValue: 0.5703, scope: '2' },
  { activityType: 'TRANSPORT', activityName: '公路运输', quantity: 526000, unit: 't·km', factorValue: 0.062, scope: '3' }
])

function addItem() {
  items.value.push({ activityType: 'MATERIAL', activityName: '新增投入', quantity: 0, unit: 't', factorValue: 0, scope: '3' })
}
async function load() {
  loading.value = true
  try {
    const r: any = await request.get('/v1/enterprise/product-footprint/list')
    rows.value = Array.isArray(r?.data) ? r.data : []
  } catch { rows.value = [] } finally { loading.value = false }
}
async function compute() {
  if (!form.productName || !form.output) { ElMessage.warning('请填写产品名称与产量'); return }
  computing.value = true
  try {
    const r: any = await request.post('/v1/enterprise/product-footprint/compute', { ...form, items: items.value })
    result.value = r?.data ?? null
    resultVisible.value = true
    await load()
  } catch (e: any) {
    ElMessage.error('计算失败：' + (e?.message || '请稍后重试'))
  } finally { computing.value = false }
}
async function declareEpd(id: number) {
  try {
    const r: any = await request.post(`/v1/enterprise/product-footprint/${id}/epd`)
    ElMessage.success('EPD 声明已生成：' + (r?.data?.epdNo || ''))
    await load()
  } catch (e: any) {
    ElMessage.error('声明失败：' + (e?.message || '请稍后重试'))
  }
}
onMounted(load)
</script>

<style scoped lang="scss">
.grid { display: grid; grid-template-columns: 6fr 5fr; gap: 16px; align-items: start; }
.items-head { display: flex; justify-content: space-between; align-items: center; margin: 6px 0 10px; }
.compute-btn { margin-top: 14px; width: 100%; }
.unit { margin-left: 10px; color: var(--qn-text-3); font-size: 12px; }
@media (max-width: 1100px) { .grid { grid-template-columns: 1fr; } }
</style>
