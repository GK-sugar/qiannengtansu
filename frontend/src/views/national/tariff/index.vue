<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('国际关税预警', 'International Tariff Alert') }}</div>
      <div class="sub">{{ t('CBAM 规则库与影响测算均调用后端接口，不展示固定碳价或本地测算兜底', 'CBAM rule library and impact calculation both call backend APIs. No fixed carbon price or local calculation fallback.') }}</div>
      <div class="banner-actions">
        <el-button type="primary" :icon="Plus" @click="openRule">{{ t('新增关税规则', 'Add Tariff Rule') }}</el-button>
        <el-button :icon="Refresh" :loading="rulesLoading" @click="loadRules">{{ t('刷新规则', 'Refresh Rules') }}</el-button>
        <el-tag round effect="plain" type="info">{{ t('规则来源：国家级关税规则接口', 'Source: National-level tariff rule API') }}</el-tag>
      </div>
    </div>

    <div class="grid-2">
      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('CBAM 税率规则库', 'CBAM Tariff Rule Library') }}</h3></div>
        <el-table :data="rules" size="small" v-loading="rulesLoading" :empty-text="t('暂无关税规则，请通过后端接口录入', 'No tariff rules. Please add via backend API')">
          <el-table-column prop="industry" :label="t('行业', 'Industry')" width="90">
            <template #default="{ row }"><el-tag size="small" round type="info">{{ row.industry }}</el-tag></template>
          </el-table-column>
          <el-table-column prop="productScope" :label="t('产品范围', 'Product Scope')" min-width="150" />
          <el-table-column :label="t('税率', 'Tariff Rate')" width="110">
            <template #default="{ row }"><b class="green">{{ row.tariffRate }}</b><span class="dim"> €/t</span></template>
          </el-table-column>
          <el-table-column :label="t('免费配额', 'Free Quota')" width="130">
            <template #default="{ row }"><el-progress :percentage="row.freeAllowance" :stroke-width="8" :color="row.freeAllowance >= 95 ? '#00b581' : '#ffb020'" /></template>
          </el-table-column>
          <el-table-column :label="t('生效日期', 'Effective Date')" width="120"><template #default="{ row }">{{ row.effectiveFrom || '—' }}</template></el-table-column>
          <el-table-column prop="note" :label="t('口径说明', 'Notes')" min-width="140" show-overflow-tooltip />
        </el-table>
        <div class="note-row">
          <el-icon><InfoFilled /></el-icon>
          <span>{{ t('规则加载失败时保持空列表，不使用内置演示规则回退。', 'When rule loading fails, keep empty list. No built-in demo rule fallback.') }}</span>
        </div>
      </div>

      <div class="page-card calc-card">
        <div class="page-card-title"><h3>{{ t('关税影响测算器', 'Tariff Impact Calculator') }}</h3></div>
        <el-form label-width="130px" size="default">
          <el-form-item :label="t('目标行业', 'Target Industry')">
            <el-select v-model="calc.industry" style="width: 100%" :placeholder="t('请选择后端规则行业', 'Please select industry from backend rules')">
              <el-option v-for="rule in rules" :key="rule.industry" :label="rule.industry" :value="rule.industry" />
            </el-select>
          </el-form-item>
          <el-form-item :label="t('单位产品碳排放', 'Emissions per Unit Product')">
            <el-input-number v-model="calc.emissionPerTon" :min="0.01" :max="30" :step="0.1" :precision="2" style="width: 100%" />
            <span class="unit">tCO2e / {{ t('吨产品', 'ton product') }}</span>
          </el-form-item>
          <el-form-item :label="t('预计出口量', 'Estimated Export Volume')">
            <el-input-number v-model="calc.exportQty" :min="1" :max="100000000" :step="1000" style="width: 100%" />
            <span class="unit">{{ t('吨', 'tons') }}</span>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="calcLoading" style="width: 100%" @click="runImpact"><el-icon><Cpu /></el-icon>&nbsp;{{ t('开始测算', 'Start Calculation') }}</el-button>
          </el-form-item>
        </el-form>

        <div v-if="result" class="result-panel">
          <div class="r-head">
            <span>{{ t('测算结果', 'Calculation Result') }}</span>
            <el-tag :type="$tag('RISK_LEVEL', result.risk)" size="small" round effect="dark">{{ $dict('RISK_LEVEL', result.risk) }}</el-tag>
          </div>
          <div class="r-grid">
            <div class="r-item"><div class="r-label">{{ t('应税排放', 'Taxable Emissions') }}</div><div class="r-value">{{ result.taxableEmission }}<small> tCO2e</small></div></div>
            <div class="r-item"><div class="r-label">{{ t('碳关税（EUR）', 'Carbon Tariff (EUR)') }}</div><div class="r-value eur">€ {{ result.amountEur }}</div></div>
            <div class="r-item"><div class="r-label">{{ t('折合人民币', 'Equivalent CNY') }}</div><div class="r-value cny">¥ {{ result.amountCny }}</div></div>
            <div class="r-item"><div class="r-label">{{ t('每吨出口成本', 'Cost per Exported Ton') }}</div><div class="r-value">{{ result.perTonCny }}<small> {{ t('元/吨', 'CNY/ton') }}</small></div></div>
          </div>
          <div class="r-break"><span>{{ t('计算口径', 'Calculation Formula') }}</span><b>{{ result.totalEmission }} t × (1 − {{ result.freeAllowance }}%) × {{ result.tariffRate }} €/t</b></div>
          <div class="r-suggest"><el-icon><ChatDotRound /></el-icon><span>{{ result.suggest }}</span></div>
        </div>
        <el-empty v-else :description="t('填写参数并调用后端测算', 'Fill parameters and call backend to calculate')" :image-size="70" />
      </div>
    </div>

    <el-dialog v-model="ruleVisible" :title="t('新增 CBAM 关税规则', 'Add CBAM Tariff Rule')" width="560px">
      <el-form label-width="110px">
        <el-form-item :label="t('行业', 'Industry')"><el-input v-model="newRule.industry" :placeholder="t('如：钢铁 / 铝 / 水泥', 'e.g.: Steel / Aluminum / Cement')" /></el-form-item>
        <el-form-item :label="t('产品范围', 'Product Scope')"><el-input v-model="newRule.productScope" :placeholder="t('如：粗钢、钢材轧制产品（CN 72）', 'e.g.: Crude steel, rolled steel products (CN 72)')" /></el-form-item>
        <el-form-item label="EUR/t"><el-input-number v-model="newRule.tariffRate" :min="0" :precision="2" style="width: 100%" /></el-form-item>
        <el-form-item label="Free Quota %"><el-input-number v-model="newRule.freeAllowance" :min="0" :max="100" :precision="1" style="width: 100%" /></el-form-item>
        <el-form-item :label="t('生效日期', 'Effective Date')"><el-date-picker v-model="newRule.effectiveFrom" type="date" value-format="YYYY-MM-DD" style="width: 100%" /></el-form-item>
        <el-form-item :label="t('口径说明', 'Notes')"><el-input v-model="newRule.note" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ruleVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="ruleSaving" @click="saveRule">{{ t('保存规则', 'Save Rule') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { ChatDotRound, Cpu, InfoFilled, Plus, Refresh } from '@element-plus/icons-vue'
import request, { unwrapData } from '@/utils/request'
import { t } from '@/utils/i18n'

interface Rule {
  id?: number
  industry: string
  productScope: string
  tariffRate: number
  freeAllowance: number
  effectiveFrom?: string
  note: string
}

interface ImpactResult {
  taxableEmission: number
  amountEur: number
  amountCny: number
  perTonCny: number
  totalEmission: number
  freeAllowance: number
  tariffRate: number
  risk: string
  suggest: string
}

const rules = ref<Rule[]>([])
const rulesLoading = ref(false)
const calc = reactive({ industry: '', emissionPerTon: 1.8, exportQty: 10000 })
const calcLoading = ref(false)
const result = ref<ImpactResult | null>(null)
const ruleVisible = ref(false)
const ruleSaving = ref(false)
const newRule = reactive({ industry: '', productScope: '', tariffRate: 0, freeAllowance: 0, effectiveFrom: localDateString(), note: '' })

function localDateString() {
  const date = new Date()
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

async function loadRules() {
  rulesLoading.value = true
  try {
    const data = unwrapData<Rule[]>(await request.get('/v1/national/tariff/rules'))
    if (!Array.isArray(data)) throw new Error(t('关税规则响应格式不正确', 'Tariff rule response format is incorrect'))
    rules.value = data.map((rule) => ({
      id: rule.id,
      industry: rule.industry,
      productScope: rule.productScope || '',
      tariffRate: Number(rule.tariffRate),
      freeAllowance: Number(rule.freeAllowance),
      effectiveFrom: rule.effectiveFrom || '',
      note: rule.note || ''
    }))
    if (!calc.industry && rules.value.length) calc.industry = rules.value[0].industry
  } catch {
    rules.value = []
    calc.industry = ''
    ElMessage.error(t('关税规则加载失败，请稍后重试', 'Failed to load tariff rules, please try again later'))
  } finally {
    rulesLoading.value = false
  }
}

async function runImpact() {
  if (!calc.industry) {
    ElMessage.warning(t('请选择目标行业', 'Please select target industry'))
    return
  }
  if (!Number.isFinite(calc.emissionPerTon) || !Number.isFinite(calc.exportQty)) {
    ElMessage.warning(t('请填写有效的排放与出口量', 'Please fill in valid emissions and export volume'))
    return
  }
  calcLoading.value = true
  result.value = null
  try {
    const data = unwrapData<ImpactResult>(await request.post('/v1/national/tariff/impact', {
      industry: calc.industry,
      emissionPerTon: String(calc.emissionPerTon),
      exportQty: String(calc.exportQty)
    }))
    if (!data) throw new Error(t('影响测算响应为空', 'Impact calculation response is empty'))
    result.value = data
  } catch (error: any) {
    ElMessage.error(t('影响测算失败', 'Impact calculation failed') + '：' + (error?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    calcLoading.value = false
  }
}

function openRule() {
  Object.assign(newRule, { industry: '', productScope: '', tariffRate: 0, freeAllowance: 0, effectiveFrom: localDateString(), note: '' })
  ruleVisible.value = true
}

async function saveRule() {
  if (!newRule.industry.trim() || !newRule.effectiveFrom) {
    ElMessage.warning(t('请填写行业与生效日期', 'Please fill in industry and effective date'))
    return
  }
  if (!Number.isFinite(newRule.tariffRate) || !Number.isFinite(newRule.freeAllowance)) {
    ElMessage.warning(t('请填写有效的税率与免费配额', 'Please fill in valid tariff rate and free quota'))
    return
  }
  ruleSaving.value = true
  try {
    const data = unwrapData<{ saved?: boolean }>(await request.post('/v1/national/tariff/rules', {
      industry: newRule.industry.trim(),
      productScope: newRule.productScope.trim(),
      tariffRate: newRule.tariffRate,
      freeAllowance: newRule.freeAllowance,
      effectiveFrom: newRule.effectiveFrom,
      note: newRule.note.trim()
    }))
    if (data?.saved !== true) throw new Error(t('后端未确认规则保存成功', 'Backend did not confirm rule saved'))
    ruleVisible.value = false
    ElMessage.success(t('规则已由后端保存', 'Rule saved by backend'))
    await loadRules()
  } catch (error: any) {
    ElMessage.error(t('保存失败', 'Save failed') + '：' + (error?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    ruleSaving.value = false
  }
}

onMounted(loadRules)
</script>

<style scoped lang="scss">
.banner-actions { margin-top: 16px; display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.grid-2 { display: grid; grid-template-columns: 3fr 2fr; gap: 16px; }
.calc-card { padding: 22px 24px; }
.unit { margin-left: 10px; font-size: 12px; color: var(--qn-text-3); white-space: nowrap; }
.green { color: var(--qn-primary); }
.dim { color: var(--qn-text-3); font-size: 12px; }
.note-row { margin-top: 14px; display: flex; gap: 8px; align-items: flex-start; font-size: 12.5px; color: var(--qn-text-3); line-height: 1.6; }
.result-panel { margin-top: 6px; border-radius: 14px; overflow: hidden; border: 1px solid rgba(0, 209, 255, 0.25); background: linear-gradient(160deg, rgba(0, 209, 255, 0.06), rgba(0, 181, 129, 0.05));
  .r-head { display: flex; justify-content: space-between; align-items: center; padding: 12px 16px; font-weight: 600; }
  .r-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; padding: 0 16px 14px; }
  .r-item { padding: 12px; border-radius: 10px; background: rgba(255, 255, 255, 0.7); border: 1px solid var(--qn-border); }
  .r-label { font-size: 11.5px; color: var(--qn-text-3); margin-bottom: 5px; }
  .r-value { font-size: 20px; font-weight: 700; color: var(--qn-text); font-variant-numeric: tabular-nums;
    small { font-size: 11px; font-weight: 400; color: var(--qn-text-3); }
    &.eur { color: #00b581; } &.cny { color: #ff5f56; } }
  .r-break { margin: 0 16px 12px; padding: 10px 12px; border-radius: 8px; font-size: 12px; background: rgba(255, 255, 255, 0.8); color: var(--qn-text-2);
    b { font-family: Consolas, monospace; color: var(--qn-text); margin-left: 6px; } }
  .r-suggest { display: flex; gap: 8px; align-items: flex-start; padding: 12px 16px; font-size: 12.5px; color: #0b6e50; background: rgba(0, 181, 129, 0.1); border-top: 1px dashed rgba(0, 181, 129, 0.35); line-height: 1.6; } }
@media (max-width: 1100px) { .grid-2 { grid-template-columns: 1fr; } }
</style>
