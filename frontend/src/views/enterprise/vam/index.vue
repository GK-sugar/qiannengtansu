<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">瓦斯抽采与 GB 21522 合规</div>
      <div class="sub">按月登记瓦斯抽采量、浓度、抽采纯量、利用与销毁量，系统自动核算逃逸排放并做 GB 21522—2024 合规校验</div>
    </div>

    <el-alert class="rule-tip" type="warning" :closable="false" show-icon
      title="GB 21522—2024：甲烷浓度 > 8% 且抽采纯量 > 10 m³/min 禁止直接排放；新建矿井 2025-04-01、现有矿井 2027-04-01 起执行" />

    <div class="grid">
      <div class="page-card">
        <div class="page-card-title"><h3>本期瓦斯台账</h3><el-tag size="small" round type="success">{{ form.period }}</el-tag></div>
        <el-form label-width="120px" label-position="left">
          <el-form-item label="核算期"><el-input v-model="form.period" placeholder="YYYY-MM" /></el-form-item>
          <el-form-item label="矿井名称"><el-input v-model="form.mineName" /></el-form-item>
          <el-form-item label="矿井类型">
            <el-select v-model="form.mineType" style="width:60%">
              <el-option label="新建矿井（2025-04-01 起）" value="NEW" />
              <el-option label="现有矿井（2027-04-01 起）" value="EXISTING" />
            </el-select>
          </el-form-item>
          <el-form-item label="抽采量"><el-input-number v-model="form.drainageVolume" :min="0" :step="10" style="width:60%" /><span class="unit">万m³</span></el-form-item>
          <el-form-item label="甲烷浓度"><el-input-number v-model="form.ch4Conc" :min="0" :max="100" :step="0.5" style="width:60%" /><span class="unit">%</span></el-form-item>
          <el-form-item label="抽采纯量"><el-input-number v-model="form.pureFlow" :min="0" :step="1" style="width:60%" /><span class="unit">m³/min</span></el-form-item>
          <el-form-item label="利用量"><el-input-number v-model="form.utilizationVolume" :min="0" :step="5" style="width:60%" /><span class="unit">万m³</span></el-form-item>
          <el-form-item label="销毁量"><el-input-number v-model="form.destroyedVolume" :min="0" :step="1" style="width:60%" /><span class="unit">万m³</span></el-form-item>
          <el-form-item label="VAM 通风瓦斯"><el-input-number v-model="form.vamVolume" :min="0" :step="10" style="width:60%" /><span class="unit">万m³</span></el-form-item>
          <el-form-item label="VAM 浓度"><el-input-number v-model="form.vamConc" :min="0" :max="5" :step="0.05" style="width:60%" /><span class="unit">%</span></el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="saving" @click="onSave">保存并校验</el-button>
          </el-form-item>
        </el-form>
        <el-alert v-if="result" :type="resultType" :closable="false" show-icon class="result">
          <template #title>逃逸排放 {{ result.emissionCo2e }} tCO₂e · {{ statusText(result.complianceStatus) }}</template>
          <div>{{ result.note }}</div>
        </el-alert>
      </div>

      <div class="page-card">
        <div class="page-card-title"><h3>历史台账</h3>
          <el-button size="small" @click="load">刷新</el-button>
        </div>
        <el-table :data="rows" size="small" stripe v-loading="loading" max-height="520">
          <el-table-column prop="period" label="核算期" width="92" />
          <el-table-column prop="mine_type" label="类型" width="80">
            <template #default="{ row }">{{ row.mine_type === 'NEW' ? '新建' : '现有' }}</template>
          </el-table-column>
          <el-table-column prop="drainage_volume" label="抽采(万m³)" width="105" />
          <el-table-column prop="ch4_conc" label="浓度(%)" width="85" />
          <el-table-column prop="pure_flow" label="纯量(m³/min)" width="110" />
          <el-table-column prop="emission_co2e" label="逃逸(tCO₂e)" width="110" />
          <el-table-column label="合规" width="90">
            <template #default="{ row }">
              <el-tag size="small" round :type="tagType(row.compliance_status)">{{ statusText(row.compliance_status) }}</el-tag>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'

const rows = ref<any[]>([])
const loading = ref(false)
const saving = ref(false)
const result = ref<any>(null)
const form = reactive({
  period: new Date().toISOString().slice(0, 7),
  mineName: '主矿井',
  mineType: 'EXISTING',
  drainageVolume: 120,
  ch4Conc: 12,
  pureFlow: 14,
  utilizationVolume: 40,
  destroyedVolume: 10,
  vamVolume: 260,
  vamConc: 0.75
})

async function load() {
  loading.value = true
  try {
    const r: any = await request.get('/v1/enterprise/vam/list')
    rows.value = Array.isArray(r?.data) ? r.data : []
  } catch {
    rows.value = []
  } finally {
    loading.value = false
  }
}

async function onSave() {
  saving.value = true
  try {
    const r: any = await request.post('/v1/enterprise/vam/save', { ...form })
    result.value = r?.data ?? null
    if (result.value?.complianceStatus === 'VIOLATION') ElMessage.error('触发 GB 21522 禁止排放条件，请立即整改')
    else if (result.value?.complianceStatus === 'WARNING') ElMessage.warning('已触发阈值，处于过渡期，请提前建设利用/销毁设施')
    else ElMessage.success('台账已保存，合规校验通过')
    await load()
  } catch (e: any) {
    ElMessage.error('保存失败：' + (e?.message || '请稍后重试'))
  } finally {
    saving.value = false
  }
}

function statusText(s: string) {
  return ({ COMPLIANT: '合规', WARNING: '过渡期预警', VIOLATION: '违规', PENDING: '待核' } as Record<string, string>)[s] || s
}
function tagType(s: string) {
  return s === 'VIOLATION' ? 'danger' : s === 'WARNING' ? 'warning' : 'success'
}
const resultType = computed(() => (result.value?.complianceStatus === 'VIOLATION' ? 'error' : result.value?.complianceStatus === 'WARNING' ? 'warning' : 'success'))
onMounted(load)
</script>

<style scoped lang="scss">
.rule-tip { margin-bottom: 16px; }
.grid { display: grid; grid-template-columns: 5fr 6fr; gap: 16px; align-items: start; }
.unit { margin-left: 10px; color: var(--qn-text-3); font-size: 12px; }
.result { margin-top: 8px; }
@media (max-width: 1100px) { .grid { grid-template-columns: 1fr; } }
</style>
