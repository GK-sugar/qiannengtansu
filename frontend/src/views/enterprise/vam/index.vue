<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('瓦斯抽采与 GB 21522 合规', 'Gas Drainage & GB 21522 Compliance') }}</div>
      <div class="sub">{{ t('按月登记瓦斯抽采量、浓度、抽采纯量、利用与销毁量，由后端核算逃逸排放并执行合规校验', 'Monthly gas drainage volume, concentration, pure flow, utilization & destruction; backend calculates fugitive emissions and runs compliance checks') }}</div>
    </div>

    <el-alert v-if="thresholds" class="rule-tip" type="warning" :closable="false" show-icon
      :title="thresholdText" />
    <el-alert v-if="loadError" class="error-alert" type="error" :closable="false" show-icon
      :title="loadError" />

    <div class="grid">
      <div class="page-card">
        <div class="page-card-title">
          <h3>{{ t('本期瓦斯台账', 'Current Period') }}</h3>
          <el-tag v-if="form.period" size="small" round type="success">{{ form.period }}</el-tag>
        </div>
        <el-form label-width="120px" label-position="left">
          <el-form-item :label="t('核算期', 'Period')"><el-input v-model="form.period" placeholder="YYYY-MM" /></el-form-item>
          <el-form-item :label="t('矿井名称', 'Mine Name')"><el-input v-model="form.mineName" :placeholder="t('请输入矿井名称', 'Enter mine name')" /></el-form-item>
          <el-form-item :label="t('矿井类型', 'Mine Type')">
            <el-select v-model="form.mineType" style="width:60%">
              <el-option :label="t('新建矿井（2025-04-01 起）', 'New Mine (from 2025-04-01)')" value="NEW" />
              <el-option :label="t('现有矿井（2027-04-01 起）', 'Existing Mine (from 2027-04-01)')" value="EXISTING" />
            </el-select>
          </el-form-item>
          <el-form-item :label="t('抽采量', 'Drainage Volume')"><el-input-number v-model="form.drainageVolume" :min="0" :step="10" style="width:60%" /><span class="unit">{{ t('万m³', '10⁴ m³') }}</span></el-form-item>
          <el-form-item :label="t('甲烷浓度', 'CH₄ Conc.')"><el-input-number v-model="form.ch4Conc" :min="0" :max="100" :step="0.5" style="width:60%" /><span class="unit">%</span></el-form-item>
          <el-form-item :label="t('抽采纯量', 'Pure Flow')"><el-input-number v-model="form.pureFlow" :min="0" :step="1" style="width:60%" /><span class="unit">m³/min</span></el-form-item>
          <el-form-item :label="t('利用量', 'Utilization')"><el-input-number v-model="form.utilizationVolume" :min="0" :step="5" style="width:60%" /><span class="unit">{{ t('万m³', '10⁴ m³') }}</span></el-form-item>
          <el-form-item :label="t('销毁量', 'Destroyed')"><el-input-number v-model="form.destroyedVolume" :min="0" :step="1" style="width:60%" /><span class="unit">{{ t('万m³', '10⁴ m³') }}</span></el-form-item>
          <el-form-item :label="'VAM ' + t('通风瓦斯', 'Ventilation Air Methane')"><el-input-number v-model="form.vamVolume" :min="0" :step="10" style="width:60%" /><span class="unit">{{ t('万m³', '10⁴ m³') }}</span></el-form-item>
          <el-form-item :label="'VAM ' + t('浓度', 'Conc.')"><el-input-number v-model="form.vamConc" :min="0" :max="5" :step="0.05" style="width:60%" /><span class="unit">%</span></el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="saving" @click="onSave">{{ t('保存并校验', 'Save & Verify') }}</el-button>
          </el-form-item>
        </el-form>
        <el-alert v-if="result" :type="resultType" :closable="false" show-icon class="result">
          <template #title>{{ t('逃逸排放 ', 'Fugitive Emission ') }}{{ result.emissionCo2e }} tCO₂e · {{ statusText(result.complianceStatus) }}</template>
          <div>{{ result.note }}</div>
        </el-alert>
      </div>

      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('历史台账', 'History') }}</h3>
          <el-button size="small" :loading="loading" @click="load">{{ t('刷新', 'Refresh') }}</el-button>
        </div>
        <el-table :data="rows" size="small" stripe v-loading="loading" max-height="520">
          <el-table-column prop="period" :label="t('核算期', 'Period')" width="92" />
          <el-table-column prop="mine_type" :label="t('类型', 'Type')" width="80">
            <template #default="{ row }">{{ row.mine_type === 'NEW' ? t('新建', 'New') : t('现有', 'Existing') }}</template>
          </el-table-column>
          <el-table-column prop="drainage_volume" :label="t('抽采(万m³)', 'Drainage')" width="105" />
          <el-table-column prop="ch4_conc" :label="t('浓度(%)', 'Conc. (%)')" width="85" />
          <el-table-column prop="pure_flow" :label="t('纯量(m³/min)', 'Pure Flow')" width="110" />
          <el-table-column prop="emission_co2e" :label="t('逃逸(tCO₂e)', 'Fugitive')" width="110" />
          <el-table-column :label="t('合规', 'Compliance')" width="90">
            <template #default="{ row }">
              <el-tag size="small" round :type="tagType(row.compliance_status)">{{ statusText(row.compliance_status) }}</el-tag>
            </template>
          </el-table-column>
          <template #empty>
            <EmptyState :title="t('暂无瓦斯台账', 'No records')" :desc="t('保存本期真实数据后，记录将在这里展示', 'Records appear after saving')" />
          </template>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import EmptyState from '@/components/EmptyState.vue'
import { t } from '@/utils/i18n'

interface VamThresholds {
  ch4ConcGt?: number
  pureFlowGt?: number
  newMineDate?: string
  existMineDate?: string
  standard?: string
}

const rows = ref<any[]>([])
const loading = ref(false)
const saving = ref(false)
const loadError = ref('')
const thresholds = ref<VamThresholds | null>(null)
const result = ref<any>(null)
const form = reactive({
  period: '',
  mineName: '',
  mineType: 'EXISTING',
  drainageVolume: undefined as number | undefined,
  ch4Conc: undefined as number | undefined,
  pureFlow: undefined as number | undefined,
  utilizationVolume: undefined as number | undefined,
  destroyedVolume: undefined as number | undefined,
  vamVolume: undefined as number | undefined,
  vamConc: undefined as number | undefined
})

const thresholdText = computed(() => {
  if (!thresholds.value) return ''
  const value = thresholds.value
  return `${value.standard || 'GB 21522'}${t('：甲烷浓度 > ', ': CH₄ conc. > ') }${value.ch4ConcGt ?? '—'}${t('% 且抽采纯量 > ', '% and pure flow > ') }${value.pureFlowGt ?? '—'} m³/min${t(' 禁止直接排放；', ' must not be directly discharged; ') }` +
    `${t('新建矿井 ', 'New mines ') }${value.newMineDate || '—'}${t('、现有矿井 ', ', existing mines ') }${value.existMineDate || '—'}${t(' 起执行', ' take effect') }`
})

async function loadThresholds() {
  try {
    const response: any = await request.get('/v1/enterprise/vam/thresholds')
    thresholds.value = response?.data ?? null
  } catch (error: any) {
    thresholds.value = null
    loadError.value = t('合规阈值加载失败：', 'Failed to load thresholds: ') + (error?.message || t('请稍后重试', 'Please try again later'))
  }
}

async function load() {
  loading.value = true
  try {
    const response: any = await request.get('/v1/enterprise/vam/list')
    rows.value = Array.isArray(response?.data) ? response.data : []
  } catch (error: any) {
    rows.value = []
    loadError.value = t('瓦斯台账加载失败：', 'Failed to load records: ') + (error?.message || t('请稍后重试', 'Please try again later'))
  } finally {
    loading.value = false
  }
}

function validate(): boolean {
  if (!/^\d{4}-\d{2}$/.test(form.period) || !form.mineName.trim()) {
    ElMessage.warning(t('请填写矿井名称和有效的核算期（YYYY-MM）', 'Enter mine name and valid period (YYYY-MM)'))
    return false
  }
  const values = [
    form.drainageVolume, form.ch4Conc, form.pureFlow,
    form.utilizationVolume, form.destroyedVolume, form.vamVolume
  ]
  if (values.some((value) => value == null || value < 0)) {
    ElMessage.warning(t('请完整填写本期瓦斯数据，数值不能为空或小于 0', 'Complete all gas data fields; no blanks or negative values'))
    return false
  }
  return true
}

async function onSave() {
  if (saving.value) return
  if (!validate()) return
  saving.value = true
  result.value = null
  try {
    const response: any = await request.post('/v1/enterprise/vam/save', { ...form })
    if (!response?.data?.saved) throw new Error(t('后端未返回已保存的校验结果', 'Backend did not confirm save'))
    result.value = response.data
    if (result.value.complianceStatus === 'VIOLATION') ElMessage.error(t('触发 GB 21522 禁止排放条件，请立即整改', 'GB 21522 violation triggered! Rectify immediately'))
    else if (result.value.complianceStatus === 'WARNING') ElMessage.warning(t('已触发阈值，处于过渡期，请提前建设利用/销毁设施', 'Threshold reached during transition period. Build utilization/destruction facilities soon'))
    else ElMessage.success(t('台账已保存，合规校验通过', 'Saved. Compliance check passed'))
    await load()
  } catch (error: any) {
    ElMessage.error(t('保存失败：', 'Save failed: ') + (error?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    saving.value = false
  }
}

function statusText(status: string) {
  const map: Record<string, string> = {
    COMPLIANT: t('合规', 'Compliant'),
    WARNING: t('过渡期预警', 'Transition Warning'),
    VIOLATION: t('违规', 'Violation'),
    PENDING: t('待核', 'Pending')
  }
  return map[status] || status || '—'
}

function tagType(status: string) {
  return status === 'VIOLATION' ? 'danger' : status === 'WARNING' ? 'warning' : status === 'COMPLIANT' ? 'success' : 'info'
}

const resultType = computed(() => (
  result.value?.complianceStatus === 'VIOLATION' ? 'error' :
    result.value?.complianceStatus === 'WARNING' ? 'warning' : 'success'
))

onMounted(async () => {
  loadError.value = ''
  await Promise.all([load(), loadThresholds()])
})
</script>

<style scoped lang="scss">
.rule-tip { margin-bottom: 16px; }
.error-alert { margin-bottom: 16px; }
.grid { display: grid; grid-template-columns: 5fr 6fr; gap: 16px; align-items: start; }
.unit { margin-left: 10px; color: var(--qn-text-3); font-size: 12px; }
.result { margin-top: 8px; }
@media (max-width: 1100px) { .grid { grid-template-columns: 1fr; } }
</style>
