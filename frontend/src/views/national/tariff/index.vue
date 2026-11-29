<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">国际关税预警</div>
      <div class="sub">欧盟 CBAM 碳边境调节机制规则库与影响测算：输入出口产品碳排放即可推演碳关税成本（内置规则推演，无需外部 API）</div>
      <div class="banner-actions">
        <el-button type="primary" :icon="Plus" @click="ruleVisible = true">新增关税规则</el-button>
        <el-tag round effect="plain" type="success">EUA 参考价 87.27 €/tCO2e · 2026-11-19 · CBAM 因子 97.5%</el-tag>
      </div>
    </div>

    <div class="grid-2">
      <!-- ============ 规则库 ============ -->
      <div class="page-card">
        <div class="page-card-title"><h3>CBAM 税率规则库</h3></div>
        <el-table :data="rules" size="small" v-loading="rulesLoading" empty-text="暂无关税规则，请新增或在数据库录入">
          <el-table-column prop="industry" label="行业" width="90">
            <template #default="{ row }"><el-tag size="small" round type="info">{{ row.industry }}</el-tag></template>
          </el-table-column>
          <el-table-column prop="productScope" label="产品范围" min-width="150" />
          <el-table-column label="税率" width="110">
            <template #default="{ row }"><b class="green">{{ row.tariffRate }}</b><span class="dim"> €/t</span></template>
          </el-table-column>
          <el-table-column label="免费配额" width="130">
            <template #default="{ row }">
              <el-progress :percentage="Number(row.freeAllowance)" :stroke-width="8" :color="row.freeAllowance >= 95 ? '#00b581' : '#ffb020'" />
            </template>
          </el-table-column>
          <el-table-column prop="note" label="口径说明" min-width="140" show-overflow-tooltip />
        </el-table>
        <div class="note-row">
          <el-icon><InfoFilled /></el-icon>
          <span>免费配额逐年退坡，2034 年归零后将对出口成本形成完整冲击。规则由国家级管理员维护，全国省/市/企业可见。</span>
        </div>
      </div>

      <!-- ============ 影响测算器 ============ -->
      <div class="page-card calc-card">
        <div class="page-card-title"><h3>关税影响测算器</h3></div>
        <el-form label-width="130px" size="default">
          <el-form-item label="目标行业">
            <el-select v-model="calc.industry" style="width: 100%" placeholder="选择行业">
              <el-option v-for="r in rules" :key="r.industry" :label="r.industry" :value="String(r.industry)" />
            </el-select>
          </el-form-item>
          <el-form-item label="单位产品碳排放">
            <el-input-number v-model="calc.emissionPerTon" :min="0.01" :max="30" :step="0.1" :precision="2" style="width: 100%" />
            <span class="unit">tCO2e / 吨产品</span>
          </el-form-item>
          <el-form-item label="预计出口量">
            <el-input-number v-model="calc.exportQty" :min="1" :max="100000000" :step="1000" style="width: 100%" />
            <span class="unit">吨</span>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="calcLoading" style="width: 100%" @click="runImpact">
              <el-icon><Cpu /></el-icon>&nbsp;开始测算
            </el-button>
          </el-form-item>
        </el-form>

        <div v-if="result" class="result-panel">
          <div class="r-head">
            <span>测算结果</span>
            <el-tag :type="tagType(result.risk)" size="small" round effect="dark">{{ riskText(result.risk) }}</el-tag>
          </div>
          <div class="r-grid">
            <div class="r-item">
              <div class="r-label">应税排放</div>
              <div class="r-value">{{ result.taxableEmission }}<small> tCO2e</small></div>
            </div>
            <div class="r-item">
              <div class="r-label">碳关税（EUR）</div>
              <div class="r-value eur">€ {{ result.amountEur }}</div>
            </div>
            <div class="r-item">
              <div class="r-label">折合人民币</div>
              <div class="r-value cny">¥ {{ result.amountCny }}</div>
            </div>
            <div class="r-item">
              <div class="r-label">每吨出口成本</div>
              <div class="r-value">{{ result.perTonCny }}<small> 元/吨</small></div>
            </div>
          </div>
          <div class="r-break">
            <span>计算口径</span>
            <b>{{ result.totalEmission }} t × (1 − {{ result.freeAllowance }}%) × {{ result.tariffRate }} €/t</b>
          </div>
          <div class="r-suggest">
            <el-icon><ChatDotRound /></el-icon>
            <span>{{ result.suggest }}</span>
          </div>
        </div>
      </div>
    </div>

    <!-- 新增规则 -->
    <el-dialog v-model="ruleVisible" title="新增 / 更新 CBAM 关税规则" width="560px">
      <el-form label-width="110px">
        <el-form-item label="行业"><el-input v-model="newRule.industry" placeholder="如：钢铁 / 铝 / 水泥" /></el-form-item>
        <el-form-item label="产品范围"><el-input v-model="newRule.productScope" placeholder="如：粗钢、钢材轧制产品（CN 72）" /></el-form-item>
        <el-form-item label="税率 EUR/t"><el-input-number v-model="newRule.tariffRate" :min="0" :precision="2" style="width: 100%" /></el-form-item>
        <el-form-item label="免费配额 %"><el-input-number v-model="newRule.freeAllowance" :min="0" :max="100" :precision="1" style="width: 100%" /></el-form-item>
        <el-form-item label="口径说明"><el-input v-model="newRule.note" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="ruleVisible = false">取消</el-button>
        <el-button type="primary" @click="saveRule">保存规则</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import request from '@/utils/request'

interface Rule { id?: number; industry: string; productScope: string; tariffRate: number; freeAllowance: number; note: string }

const rules = ref<Rule[]>([])
const rulesLoading = ref(false)

const calc = reactive({ industry: '钢铁', emissionPerTon: 1.8, exportQty: 10000 })
const calcLoading = ref(false)
const result = ref<any>(null)
const ruleVisible = ref(false)
const newRule = reactive({ industry: '', productScope: '', tariffRate: 87.27, freeAllowance: 97.5, note: '' })

function tagType(risk: string) { return risk === 'HIGH' ? 'danger' : risk === 'MEDIUM' ? 'warning' : 'success' }
function riskText(risk: string) { return risk === 'HIGH' ? '高风险' : risk === 'MEDIUM' ? '中风险' : '低风险' }

/** 规则全部来自数据库 nat_tariff_rule */
async function loadRules() {
  rulesLoading.value = true
  try {
    const r: any = await request.get('/v1/national/tariff/rules')
    rules.value = (Array.isArray(r?.data) ? r.data : []).map((x: any) => ({
      id: x.id,
      industry: x.industry,
      productScope: x.productScope || x.product_scope || '',
      tariffRate: Number(x.tariffRate ?? x.tariff_rate ?? 0),
      freeAllowance: Number(x.freeAllowance ?? x.free_allowance ?? 0),
      note: x.note || ''
    }))
  } catch (e: any) {
    ElMessage.error('关税规则加载失败：' + (e?.message || '请稍后重试'))
    rules.value = []
  } finally { rulesLoading.value = false }
}

async function runImpact() {
  calcLoading.value = true
  try {
    const res: any = await request.post('/v1/national/tariff/impact', {
      industry: calc.industry, emissionPerTon: String(calc.emissionPerTon), exportQty: String(calc.exportQty)
    })
    result.value = res?.data ?? null
  } catch (e: any) {
    ElMessage.error('影响测算失败：' + (e?.message || '请稍后重试'))
  } finally { calcLoading.value = false }
}

async function saveRule() {
  if (!newRule.industry) { ElMessage.warning('请填写行业名称'); return }
  try {
    await request.post('/v1/national/tariff/rules', {
      industry: newRule.industry, productScope: newRule.productScope,
      tariffRate: newRule.tariffRate, freeAllowance: newRule.freeAllowance,
      note: newRule.note, effectiveFrom: '2026-11-26', status: 'ACTIVE'
    })
    ElMessage.success('规则已保存：' + newRule.industry)
    ruleVisible.value = false
    await loadRules()
  } catch (e: any) {
    ElMessage.error('保存失败：' + (e?.message || '请稍后重试'))
  }
}

onMounted(loadRules)
</script>

<style scoped lang="scss">
.banner-actions { margin-top: 16px; display: flex; align-items: center; gap: 12px; }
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
</style>