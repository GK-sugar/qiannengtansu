<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">整改计划生成与预算预估</div>
      <div class="sub">整改事项、AI 措施与预算均来自后端接口；生成或提交失败时显示错误，不启用本地模板兜底</div>
    </div>

    <div class="top-grid">
      <div class="page-card">
        <div class="page-card-title">
          <h3>整改事项清单</h3>
          <el-tag size="small" round type="danger">{{ items.filter(i => i.status === '待整改').length }} 项待整改</el-tag>
        </div>
        <el-alert v-if="issuesError" type="error" :closable="false" show-icon :title="issuesError" class="list-error" />
        <el-table :data="items" size="small" highlight-current-row v-loading="issuesLoading" empty-text="暂无整改事项" @current-change="onSelect">
          <el-table-column prop="no" label="事项编号" width="128">
            <template #default="{ row }"><span class="mono">{{ row.no }}</span></template>
          </el-table-column>
          <el-table-column prop="source" label="来源" width="94">
            <template #default="{ row }"><el-tag size="small" :type="row.source === '初审退回' ? 'warning' : 'danger'" round>{{ row.source }}</el-tag></template>
          </el-table-column>
          <el-table-column prop="topic" label="事项" min-width="180" show-overflow-tooltip />
          <el-table-column label="风险" width="70">
            <template #default="{ row }"><span :class="'risk risk-' + row.risk">{{ row.risk }}</span></template>
          </el-table-column>
          <el-table-column label="状态" width="84">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === '已闭环' ? 'success' : row.status === '整改中' ? 'primary' : 'danger'" round>{{ row.status }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="100">
            <template #default="{ row }">
              <el-button v-if="row.status === '待整改'" link type="primary" size="small" @click="openGenerate(row)">生成计划</el-button>
              <el-button v-else link type="info" size="small" @click="onSelect(row)">查看事项</el-button>
            </template>
          </el-table-column>
        </el-table>
        <div class="dim-note"><el-icon><InfoFilled /></el-icon>事项来自后端整改台账；计划提交后由后端写入存证流程</div>
      </div>

      <div class="page-card">
        <div class="page-card-title">
          <h3>整改计划 · {{ current?.no || '未选择' }}</h3>
          <div class="title-actions">
            <el-button size="small" plain :disabled="!current || current.status !== '待整改'" :loading="genLoading" @click="openGenerate(current)">AI 生成计划</el-button>
            <el-button size="small" type="primary" :disabled="!currentPlan.length || current?.status === '已闭环'" :loading="saving" @click="savePlan">提交计划与预算</el-button>
          </div>
        </div>
        <el-alert v-if="planError" type="error" :closable="false" show-icon :title="planError" class="list-error" />
        <div v-if="!currentPlan.length" class="plan-empty">
          <div class="pe-icon"><el-icon :size="30"><MagicStick /></el-icon></div>
          <div>{{ current ? '该事项暂无后端整改计划' : '选择左侧事项后点击「生成计划」' }}</div>
          <div class="pe-sub">仅展示 /rectify/generate 实际返回的措施、责任部门、时限与优先级</div>
        </div>
        <div v-else class="plan-list">
          <div v-for="(p, i) in currentPlan" :key="i" class="plan-item" :style="{ '--d': i }">
            <div class="pi-seq">{{ i + 1 }}</div>
            <div class="pi-body">
              <div class="pi-text">{{ p.measure }}</div>
              <div class="pi-meta">
                <span class="meta-tag"><el-icon><User /></el-icon>{{ p.dept }}</span>
                <span class="meta-tag"><el-icon><Calendar /></el-icon>{{ p.deadline }}</span>
                <span :class="['pri', 'pri-' + p.pri]">{{ '优先级 ' + p.pri }}</span>
              </div>
            </div>
            <el-switch v-model="p.done" :disabled="current?.status === '已闭环'" />
          </div>
          <div class="plan-sum">
            <span>总工期：<b>{{ totalDays }} 天</b></span>
            <span>责任部门：<b>{{ deptCount }} 个</b></span>
            <el-progress :percentage="donePct" :stroke-width="8" style="flex:1" />
            <span>{{ donePct }}% 完成</span>
          </div>
        </div>
      </div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>整改预算预估</h3>
        <div class="title-actions">
          <el-tag size="small" round type="info">后端预算估算 + 10% 预备费</el-tag>
          <el-button size="small" type="primary" plain :disabled="!currentBudget.length" :loading="estimating" @click="estimateBudget">按当前分项估算</el-button>
        </div>
      </div>
      <el-alert v-if="budgetError" type="error" :closable="false" show-icon :title="budgetError" class="list-error" />
      <el-table :data="currentBudget" size="small" show-summary :summary-method="summaryRow" empty-text="暂无预算数据">
        <el-table-column prop="cat" label="预算科目" min-width="160" />
        <el-table-column prop="basis" label="工程量说明" min-width="220" show-overflow-tooltip />
        <el-table-column label="工程量" width="130">
          <template #default="{ row }"><el-input-number v-model="row.qty" :min="0" size="small" controls-position="right" style="width: 106px" /></template>
        </el-table-column>
        <el-table-column label="参考单价（元）" width="150">
          <template #default="{ row }"><el-input-number v-model="row.price" :min="0" :step="1000" size="small" controls-position="right" style="width: 126px" /></template>
        </el-table-column>
        <el-table-column label="金额（万元）" width="122" align="right">
          <template #default="{ row }"><b class="money">{{ ((row.qty * row.price) / 10000).toFixed(2) }}</b></template>
        </el-table-column>
      </el-table>
      <div class="budget-foot">
        <div class="bf-item"><span>分项小计</span><b>{{ money(estimateResult?.subtotal) }} 元</b></div>
        <el-icon class="bf-plus"><Plus /></el-icon>
        <div class="bf-item"><span>不可预见费（10%）</span><b>{{ money(estimateResult?.reserve) }} 元</b></div>
        <el-icon class="bf-plus"><Plus /></el-icon>
        <div class="bf-item total"><span>整改预算总额</span><b>{{ money(estimateResult?.total) }} 元</b></div>
      </div>
      <div class="dim-note"><el-icon><InfoFilled /></el-icon>预算分项来自后端生成结果，人工调整后需重新估算并提交</div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { InfoFilled, MagicStick, User, Calendar, Plus } from '@element-plus/icons-vue'
import request from '@/utils/request'

interface Issue { no: string; source: string; topic: string; risk: string; status: string }
interface PlanItem { measure: string; dept: string; deadline: string; pri: string; done: boolean }
interface BudgetRow { cat: string; basis: string; qty: number; price: number; unit?: string }
interface EstimateResult { subtotal?: number; reserve?: number; total?: number; [key: string]: unknown }

const items = ref<Issue[]>([])
const current = ref<Issue | null>(null)
const issuesLoading = ref(false)
const issuesError = ref('')
const plans = ref<Record<string, PlanItem[]>>({})
const budgets = ref<Record<string, BudgetRow[]>>({})
const planError = ref('')
const budgetError = ref('')
const genLoading = ref(false)
const estimating = ref(false)
const saving = ref(false)
const estimateResult = ref<EstimateResult | null>(null)

const currentPlan = computed(() => (current.value ? plans.value[current.value.no] ?? [] : []))
const currentBudget = computed(() => (current.value ? budgets.value[current.value.no] ?? [] : []))
const totalDays = computed(() => currentPlan.value.reduce((sum, p) => sum + parseInt(p.deadline || '0', 10) * (p.pri === '高' ? 1 : 0.3), 0).toFixed(0))
const deptCount = computed(() => new Set(currentPlan.value.map(p => p.dept)).size)
const donePct = computed(() => (currentPlan.value.length ? Math.round((currentPlan.value.filter(p => p.done).length / currentPlan.value.length) * 100) : 0))
const money = (value?: number) => value == null ? '—' : Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 2 })

async function loadIssues() {
  issuesLoading.value = true
  issuesError.value = ''
  try {
    const res: any = await request.get('/v1/enterprise/rectify/issues')
    const rows = Array.isArray(res?.data) ? res.data : []
    items.value = rows.map((row: any) => ({
      no: String(row.issueNo ?? row.no ?? ''),
      source: String(row.source ?? ''),
      topic: String(row.topic ?? ''),
      risk: String(row.risk ?? ''),
      status: String(row.status ?? '')
    })).filter((row: Issue) => row.no)
    current.value = items.value[0] ?? null
  } catch (e: any) {
    items.value = []
    current.value = null
    issuesError.value = '整改事项加载失败：' + (e?.message || '请稍后重试')
  } finally {
    issuesLoading.value = false
  }
}

function onSelect(row: Issue | null) {
  current.value = row
  planError.value = ''
  budgetError.value = ''
  estimateResult.value = null
}

async function openGenerate(row: Issue | null) {
  if (!row || row.status !== '待整改') return
  current.value = row
  genLoading.value = true
  planError.value = ''
  budgetError.value = ''
  estimateResult.value = null
  delete plans.value[row.no]
  delete budgets.value[row.no]
  try {
    const res: any = await request.post('/v1/enterprise/rectify/generate', {
      issueNo: row.no,
      topic: row.topic,
      risk: row.risk,
      source: row.source
    })
    const plan = Array.isArray(res?.data?.plan) ? res.data.plan : []
    const budget = Array.isArray(res?.data?.budget) ? res.data.budget : []
    if (!plan.length) throw new Error('后端未返回整改措施')
    plans.value[row.no] = plan.map((item: any) => ({
      measure: String(item.measure ?? ''),
      dept: String(item.dept ?? ''),
      deadline: String(item.deadline ?? ''),
      pri: String(item.pri ?? ''),
      done: false
    }))
    budgets.value[row.no] = budget.map((item: any) => ({
      cat: String(item.cat ?? ''),
      basis: String(item.basis ?? ''),
      qty: Number(item.qty ?? 0),
      price: Number(item.price ?? 0),
      unit: item.unit ? String(item.unit) : undefined
    }))
    await estimateBudget()
  } catch (e: any) {
    planError.value = '整改计划生成失败：' + (e?.message || '请稍后重试')
  } finally {
    genLoading.value = false
  }
}

async function estimateBudget() {
  if (!current.value || !currentBudget.value.length) return
  estimating.value = true
  budgetError.value = ''
  try {
    const res: any = await request.post('/v1/enterprise/rectify/budget/estimate', { rows: currentBudget.value })
    estimateResult.value = res?.data ?? null
    if (!estimateResult.value) throw new Error('后端未返回预算估算结果')
  } catch (e: any) {
    estimateResult.value = null
    budgetError.value = '预算估算失败：' + (e?.message || '请稍后重试')
  } finally {
    estimating.value = false
  }
}

async function savePlan() {
  if (!current.value || !currentPlan.value.length) return
  if (current.value.status === '已闭环') return
  saving.value = true
  planError.value = ''
  try {
    const issue = current.value
    const res: any = await request.post('/v1/enterprise/rectify/submit', {
      issueNo: issue.no,
      source: issue.source,
      topic: issue.topic,
      risk: issue.risk,
      plan: currentPlan.value,
      budget: currentBudget.value
    })
    if (res?.code !== 0 || !res?.data?.submitted) throw new Error(res?.message || '后端未确认整改提交结果')
    issue.status = '整改中'
    const block = res.data?.blockSeq ? '，存证区块 #' + res.data.blockSeq : ''
    ElMessage.success('整改计划与预算已提交' + block)
  } catch (e: any) {
    planError.value = '整改计划提交失败：' + (e?.message || '请稍后重试')
  } finally {
    saving.value = false
  }
}

function summaryRow({ columns, data }: { columns: { property?: string }[]; data: BudgetRow[] }) {
  const idx = columns.findIndex(c => c.property === 'cat')
  const amount = data.reduce((sum, row) => sum + row.qty * row.price, 0)
  return columns.map((_, i) => (i === idx ? '分项小计（不含预备费）' : i === idx + 4 ? (amount / 10000).toFixed(2) + ' 万元' : ''))
}

onMounted(loadIssues)
</script>

<style scoped lang="scss">
.top-grid { display: grid; grid-template-columns: 1.15fr 1fr; gap: 16px; align-items: start; }
.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12px; color: #4d6c89; }
.risk { font-weight: 700; &.risk-高 { color: #e04635; } &.risk-中 { color: #e69b2e; } }
.title-actions { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.dim-note { margin-top: 12px; font-size: 11px; color: var(--qn-text-3); display: flex; align-items: center; gap: 5px; }
.list-error { margin-bottom: 12px; }
.plan-empty { text-align: center; padding: 46px 0; color: var(--qn-text-2); font-size: 13px;
  .pe-icon { width: 58px; height: 58px; margin: 0 auto 14px; border-radius: 16px; display: grid; place-items: center; color: var(--qn-primary); background: rgba(0,181,129,0.1); }
  .pe-sub { margin-top: 6px; font-size: 11.5px; color: var(--qn-text-3); } }
.plan-list { display: flex; flex-direction: column; gap: 10px; }
.plan-item { display: flex; gap: 12px; align-items: center; padding: 12px 14px; border: 1px solid var(--qn-border); border-radius: 12px; background: #fbfcfe;
  animation: item-in .45s calc(var(--d) * 90ms) ease both; transition: box-shadow .2s;
  &:hover { box-shadow: var(--qn-shadow); } }
@keyframes item-in { from { opacity: 0; transform: translateX(14px); } to { opacity: 1; transform: none; } }
.pi-seq { width: 26px; height: 26px; border-radius: 8px; flex-shrink: 0; display: grid; place-items: center; font-size: 12.5px; font-weight: 700; color: #fff; background: linear-gradient(135deg, #00b581, #00d1ff); }
.pi-body { flex: 1; min-width: 0; }
.pi-text { font-size: 13px; color: var(--qn-text); line-height: 1.5; }
.pi-meta { margin-top: 6px; display: flex; gap: 8px; align-items: center; flex-wrap: wrap;
  .meta-tag { font-size: 11px; color: var(--qn-text-2); display: inline-flex; align-items: center; gap: 4px; }
  .pri { font-size: 10.5px; padding: 1px 8px; border-radius: 10px;
    &.pri-高 { color: #e04635; background: #fff1f0; }
    &.pri-中 { color: #e69b2e; background: #fff7e8; }
    &.pri-低 { color: #4b8bbd; background: #eef6fc; } } }
.plan-sum { display: flex; align-items: center; gap: 14px; padding: 12px 8px 2px; font-size: 12px; color: var(--qn-text-2);
  b { color: var(--qn-primary); font-size: 14px; letter-spacing: 0.5px; } }
.money { color: var(--qn-primary); font-variant-numeric: tabular-nums; }
.budget-foot { margin-top: 16px; display: flex; align-items: center; gap: 14px; flex-wrap: wrap; padding: 14px 18px; border-radius: 12px; background: #f6faf8; border: 1px solid #e2f0ea; }
.bf-item { min-width: 150px; span { display: block; font-size: 11.5px; color: var(--qn-text-3); } b { font-size: 18px; color: var(--qn-text); font-variant-numeric: tabular-nums; }
  &.total { min-width: 190px; b { color: var(--qn-primary); font-size: 21px; } } }
.bf-plus { color: #9ec8bb; }
@media (max-width: 1150px) { .top-grid { grid-template-columns: 1fr; } }
</style>
