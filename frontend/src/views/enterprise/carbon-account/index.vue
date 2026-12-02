<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">企业碳账户与履约</div>
      <div class="sub">年度配额 · 实际排放 · CCER 抵消 · 结余与履约状态；全国碳市场扩围（钢铁/水泥/铝冶炼）</div>
    </div>

    <div class="head-row">
      <el-select v-model="year" style="width: 120px" @change="load">
        <el-option v-for="y in years" :key="y" :label="y + ' 年'" :value="y" />
      </el-select>
      <el-tag :type="statusType" round effect="dark">{{ statusText }}</el-tag>
      <span class="note">{{ summary.note }}</span>
    </div>

    <div class="stat-grid">
      <div class="mini-card"><div class="k">年度配额</div><div class="v">{{ fmt(summary.quota) }}<i> tCO₂e</i></div></div>
      <div class="mini-card"><div class="k">实际排放</div><div class="v">{{ fmt(summary.actualEmission) }}<i> tCO₂e</i></div></div>
      <div class="mini-card"><div class="k">CCER 抵消</div><div class="v">{{ fmt(summary.ccerOffset) }}<i> tCO₂e</i></div></div>
      <div class="mini-card" :class="statusType"><div class="k">账户结余</div><div class="v">{{ fmt(summary.balance) }}<i> tCO₂e</i></div></div>
    </div>

    <div class="grid">
      <div class="page-card">
        <div class="page-card-title"><h3>履约登记</h3></div>
        <el-form label-width="120px" label-position="left">
          <el-form-item label="年度配额"><el-input-number v-model="form.quota" :min="0" :step="1000" style="width:70%" /><span class="unit">tCO₂e</span></el-form-item>
          <el-form-item label="CCER 抵消"><el-input-number v-model="form.ccerOffset" :min="0" :step="100" style="width:70%" /><span class="unit">tCO₂e</span></el-form-item>
          <el-alert type="info" :closable="false" :title="`CCER 抵消上限为实际排放 5%：${maxCcer} tCO₂e`" class="hint" />
          <el-form-item>
            <el-button type="primary" :loading="saving" @click="save">保存履约登记</el-button>
          </el-form-item>
        </el-form>
      </div>

      <div class="page-card">
        <div class="page-card-title"><h3>月度排放</h3></div>
        <el-table :data="summary.monthly" size="small" stripe max-height="340">
          <el-table-column prop="period" label="月份" width="110" />
          <el-table-column prop="emission" label="排放(tCO₂e)" />
          <el-table-column label="累计占比" width="140">
            <template #default="{ row }">
              <el-progress :percentage="pct(row.emission)" :stroke-width="8" />
            </template>
          </el-table-column>
        </el-table>
        <el-empty v-if="!summary.monthly?.length" description="本年度暂无活动数据" :image-size="70" />
      </div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>履约对账与建议</h3>
        <div class="recon-tools">
          <span class="unit">参考价（元/tCO₂e，留空用系统默认）</span>
          <el-input-number v-model="reconPrice" :min="0" :step="5" size="small" style="width: 130px" />
          <el-button type="primary" size="small" :loading="reconLoading" @click="loadReconcile">生成对账</el-button>
        </div>
      </div>
      <el-empty v-if="!reconLoaded" description="点击「生成对账」，按当前履约登记与活动数据测算缺口、CCER 抵扣与购入成本" :image-size="70" />
      <template v-else>
        <div class="recon-grid">
          <div class="mini-card" :class="recon.netGap > 0 ? 'danger' : 'success'">
            <div class="k">履约缺口（抵扣后）</div>
            <div class="v">{{ fmt(Math.max(recon.netGap, 0)) }}<i> tCO₂e</i></div>
          </div>
          <div class="mini-card"><div class="k">CCER 可抵扣</div><div class="v">{{ fmt(recon.usableCcer) }}<i> / {{ fmt(recon.ccerCap) }} t</i></div></div>
          <div class="mini-card"><div class="k">参考单价</div><div class="v">￥{{ fmt(recon.unitPrice) }}<i> /t</i></div></div>
          <div class="mini-card"><div class="k">预计购入成本</div><div class="v">￥{{ fmt(Math.max(recon.estimatedCost, 0)) }}</div></div>
        </div>
        <el-alert v-if="recon.deadline?.daysLeft != null" class="hint"
          :type="recon.deadline.daysLeft <= 30 ? 'warning' : 'info'" :closable="false"
          :title="`${recon.deadline.title}：截止 ${String(recon.deadline.deadline).slice(0, 10)}，还有 ${recon.deadline.daysLeft} 天`" />
        <div class="sugg-list">
          <div v-for="(s, i) in recon.suggestions" :key="i" class="sugg-item">
            <el-icon class="s-dot" :size="16"><Checked /></el-icon><span>{{ s }}</span>
          </div>
        </div>
        <div class="dim recon-note">{{ recon.note }}</div>
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Checked } from '@element-plus/icons-vue'
import request from '@/utils/request'

const years = [2026, 2025, 2024]
const year = ref(2026)
const summary = reactive<any>({ quota: 0, actualEmission: 0, ccerOffset: 0, balance: 0, complianceStatus: 'PENDING', monthly: [], note: '' })
const form = reactive({ quota: 0, ccerOffset: 0 })
const saving = ref(false)
const reconLoading = ref(false)
const reconLoaded = ref(false)
const reconPrice = ref<number | undefined>(undefined)
const recon = reactive<any>({})

const maxCcer = computed(() => Math.floor((Number(summary.actualEmission) || 0) * 0.05))
const statusType = computed(() => (summary.complianceStatus === 'DEFICIT' ? 'danger' : summary.complianceStatus === 'SURPLUS' ? 'success' : 'info'))
const statusText = computed(() => ({ SURPLUS: '盈余', DEFICIT: '缺口', BALANCED: '平衡', PENDING: '待登记' } as Record<string, string>)[summary.complianceStatus] || summary.complianceStatus)
const totalMonth = computed(() => (summary.monthly || []).reduce((s: number, m: any) => s + Number(m.emission || 0), 0))

function fmt(v: any) { return Number(v || 0).toLocaleString(undefined, { maximumFractionDigits: 1 }) }
function pct(v: any) { return totalMonth.value ? Math.round((Number(v) / totalMonth.value) * 100) : 0 }

async function load() {
  try {
    const r: any = await request.get('/v1/enterprise/carbon-account/summary', { params: { year: year.value } })
    Object.assign(summary, r?.data ?? {})
    form.quota = Number(summary.quota) || 0
    form.ccerOffset = Number(summary.ccerOffset) || 0
  } catch (e: any) {
    ElMessage.error('碳账户加载失败：' + (e?.message || '请稍后重试'))
  }
}

async function save() {
  if (form.ccerOffset > maxCcer.value) {
    ElMessage.warning('CCER 抵消不得超过实际排放 5%（' + maxCcer.value + ' tCO₂e）')
    return
  }
  saving.value = true
  try {
    await request.post('/v1/enterprise/carbon-account/save', { year: year.value, ...form })
    ElMessage.success('履约登记已保存')
    await load()
  } catch (e: any) {
    ElMessage.error('保存失败：' + (e?.message || '请稍后重试'))
  } finally { saving.value = false }
}

async function loadReconcile() {
  reconLoading.value = true
  try {
    const params: Record<string, unknown> = { year: year.value }
    if (reconPrice.value && reconPrice.value > 0) params.price = reconPrice.value
    const r: any = await request.get('/v1/enterprise/carbon-account/reconcile', { params })
    Object.assign(recon, r?.data ?? {})
    reconLoaded.value = true
  } catch (e: any) {
    ElMessage.error('履约对账失败：' + (e?.message || '请稍后重试'))
  } finally { reconLoading.value = false }
}
onMounted(load)
</script>

<style scoped lang="scss">
.head-row { display: flex; align-items: center; gap: 12px; margin-bottom: 16px; }
.note { font-size: 12px; color: var(--qn-text-3); }
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; margin-bottom: 16px; }
.mini-card { background: var(--qn-card); border: 1px solid var(--qn-border); border-radius: var(--qn-radius); padding: 16px 18px; box-shadow: var(--qn-shadow);
  .k { font-size: 12.5px; color: var(--qn-text-3); margin-bottom: 6px; }
  .v { font-size: 22px; font-weight: 700; color: var(--qn-text); i { font-style: normal; font-size: 11px; color: var(--qn-text-3); margin-left: 4px; } }
  &.danger .v { color: #e34d59; } &.success .v { color: #00a97e; } }
.grid { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; align-items: start; margin-bottom: 16px; }
.unit { margin-left: 10px; color: var(--qn-text-3); font-size: 12px; }
.hint { margin-bottom: 14px; }
.recon-tools { display: flex; align-items: center; gap: 10px; .unit { margin: 0; } }
.recon-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; margin-bottom: 14px; }
.sugg-list { display: flex; flex-direction: column; gap: 10px; margin-bottom: 10px; }
.sugg-item { display: flex; align-items: flex-start; gap: 8px; font-size: 13.5px; color: var(--qn-text); line-height: 1.7;
  .s-dot { color: #00b581; margin-top: 4px; } }
.recon-note { font-size: 11.5px; }
@media (max-width: 1100px) { .stat-grid { grid-template-columns: 1fr 1fr; } .grid { grid-template-columns: 1fr; } .recon-grid { grid-template-columns: 1fr 1fr; } }
</style>
