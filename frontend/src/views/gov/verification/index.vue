<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">核查工作台</div>
      <div class="sub">抽样计划 → 核查发现 → 整改（CAP）→ 核查声明，发现项闭环全程留痕</div>
    </div>

    <div class="stat-grid">
      <div class="mini-card"><div class="k">核查任务</div><div class="v">{{ summary.task_total || 0 }}</div></div>
      <div class="mini-card"><div class="k">进行中</div><div class="v">{{ summary.task_doing || 0 }}</div></div>
      <div class="mini-card warn"><div class="k">未闭环发现</div><div class="v">{{ summary.open_count || 0 }}</div></div>
      <div class="mini-card ok"><div class="k">已闭环</div><div class="v">{{ summary.closed_count || 0 }}</div></div>
    </div>

    <el-tabs v-model="mainTab">
      <el-tab-pane label="常规核查任务" name="tasks">
        <div class="page-card">
          <div class="page-card-title">
            <h3>核查任务</h3>
            <div class="filters">
              <el-button size="small" @click="loadAll">刷新</el-button>
            </div>
          </div>
          <el-table :data="tasks" size="small" stripe v-loading="loading" max-height="460">
            <el-table-column prop="task_no" label="任务编号" width="150" />
            <el-table-column prop="title" label="任务标题" min-width="200" />
            <el-table-column prop="type" label="类型" width="100" />
            <el-table-column prop="status" label="状态" width="100">
              <template #default="{ row }">
                <el-tag size="small" round :type="$tag('TASK_STATUS', row.status)">
                  {{ $dict('TASK_STATUS', row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="open_count" label="未闭环" width="90" />
            <el-table-column label="操作" width="160" fixed="right">
              <template #default="{ row }">
                <el-button size="small" link type="primary" @click="openFindings(row)">发现项</el-button>
              </template>
            </el-table-column>
          </el-table>
        </div>
      </el-tab-pane>

      <el-tab-pane label="EPD 核查" name="epd">
        <div class="page-card">
          <div class="page-card-title">
            <h3>EPD 声明核查</h3>
            <div class="filters">
              <el-select v-model="epdFilter" size="small" placeholder="状态筛选" clearable style="width:140px">
                <el-option label="待核查 DECLARED" value="DECLARED" />
                <el-option label="已通过 VERIFIED" value="VERIFIED" />
                <el-option label="已驳回 REJECTED" value="REJECTED" />
                <el-option label="已签发 ISSUED" value="ISSUED" />
              </el-select>
              <el-button size="small" @click="loadEpd">刷新</el-button>
            </div>
          </div>
          <el-table :data="epdList" size="small" stripe v-loading="epdLoading">
            <el-table-column prop="epd_no" label="EPD 声明编号" width="180" />
            <el-table-column prop="org_name" label="企业" min-width="180" show-overflow-tooltip />
            <el-table-column prop="product_name" label="产品" min-width="160" show-overflow-tooltip />
            <el-table-column prop="period" label="核算期" width="110" />
            <el-table-column label="单位碳足迹" width="130" align="right">
              <template #default="{ row }">{{ row.per_unit != null ? Number(row.per_unit).toFixed(4) + ' kgCO2e' : '—' }}</template>
            </el-table-column>
            <el-table-column prop="epd_status" label="状态" width="120">
              <template #default="{ row }">
                <el-tag size="small" round :type="epdTag(row.epd_status)">{{ epdStatusLabel(row.epd_status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column label="操作" width="220" fixed="right">
              <template #default="{ row }">
                <el-button v-if="row.epd_status === 'DECLARED'" link type="success" size="small" :loading="epdApproveLoading === row.id" @click="onEpdApprove(row)">通过</el-button>
                <el-button v-if="row.epd_status === 'DECLARED'" link type="danger" size="small" :loading="epdRejectLoading === row.id" @click="onEpdReject(row)">驳回</el-button>
                <el-button v-if="row.epd_status === 'VERIFIED'" link type="primary" size="small">签发</el-button>
                <el-button link type="info" size="small" @click="showEpdDetail(row)">详情</el-button>
              </template>
            </el-table-column>
            <template #empty><el-empty description="暂无 EPD 声明" :image-size="70" /></template>
          </el-table>
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-drawer v-model="drawer" :title="`发现项 · ${current?.task_no || ''}`" size="560px">
      <div class="drawer-head">
        <el-button size="small" type="primary" plain @click="addVisible = true">新增发现项</el-button>
      </div>
      <el-table :data="findings" size="small" stripe max-height="380">
        <el-table-column prop="category" label="类别" width="90" />
        <el-table-column prop="content" label="内容" min-width="180" show-overflow-tooltip />
        <el-table-column prop="risk" label="风险" width="70" />
        <el-table-column prop="status" label="状态" width="85">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'CLOSED' ? 'success' : 'warning'">{{ row.status === 'CLOSED' ? '已闭环' : '待整改' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column width="80" align="center">
          <template #default="{ row }">
            <el-button v-if="row.status !== 'CLOSED'" link type="primary" size="small" @click="closeFinding(row.id)">闭环</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!findings.length" description="暂无发现项" :image-size="70" />

      <el-dialog v-model="addVisible" title="新增发现项" width="480px" append-to-body>
        <el-form label-width="90px">
          <el-form-item label="类别">
            <el-select v-model="finding.category" style="width:60%">
              <el-option label="抽样计划" value="SAMPLING" />
              <el-option label="核查发现" value="FINDING" />
              <el-option label="整改要求" value="CAP" />
              <el-option label="核查声明" value="STATEMENT" />
              <el-option label="EPD 整改" value="EPD_ISSUANCE" />
            </el-select>
          </el-form-item>
          <el-form-item label="内容"><el-input v-model="finding.content" type="textarea" :rows="3" /></el-form-item>
          <el-form-item label="风险">
            <el-select v-model="finding.risk" style="width:40%">
              <el-option label="高" value="高" /><el-option label="中" value="中" /><el-option label="低" value="低" />
            </el-select>
          </el-form-item>
          <el-form-item label="责任人"><el-input v-model="finding.owner" /></el-form-item>
          <el-form-item label="整改期限"><el-date-picker v-model="finding.deadline" type="date" value-format="YYYY-MM-DD" style="width:60%" /></el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="addVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="saveFinding">保存</el-button>
        </template>
      </el-dialog>
    </el-drawer>

    <el-dialog v-model="epdDetailVisible" title="EPD 声明详情" width="560px">
      <el-descriptions v-if="epdCurrent" :column="1" border>
        <el-descriptions-item label="声明编号">{{ epdCurrent.epd_no }}</el-descriptions-item>
        <el-descriptions-item label="企业">{{ epdCurrent.org_name }}</el-descriptions-item>
        <el-descriptions-item label="产品">{{ epdCurrent.product_name }}</el-descriptions-item>
        <el-descriptions-item label="功能单位">{{ epdCurrent.functional_unit }}</el-descriptions-item>
        <el-descriptions-item label="核算期">{{ epdCurrent.period }}</el-descriptions-item>
        <el-descriptions-item label="标准">{{ epdCurrent.standard }}</el-descriptions-item>
        <el-descriptions-item label="边界">{{ epdCurrent.boundary }}</el-descriptions-item>
        <el-descriptions-item label="总排放 kgCO2e">{{ epdCurrent.total_co2e }}</el-descriptions-item>
        <el-descriptions-item label="单位足迹 kgCO2e/单位">{{ epdCurrent.per_unit }}</el-descriptions-item>
        <el-descriptions-item label="状态">{{ epdStatusLabel(epdCurrent.epd_status) }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>

    <el-dialog v-model="epdApproveVisible" title="EPD 审核通过" width="480px">
      <el-form label-width="90px">
        <el-form-item label="审核意见">
          <el-input v-model="epdApproveComment" type="textarea" :rows="3" placeholder="可选，留空将使用默认文案" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="epdApproveVisible = false">取消</el-button>
        <el-button type="success" :loading="epdApproveLoading != null" @click="doEpdApprove">确认通过</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="epdRejectVisible" title="EPD 审核驳回" width="480px">
      <el-form label-width="90px">
        <el-form-item label="驳回原因">
          <el-input v-model="epdRejectReason" type="textarea" :rows="3" placeholder="请填写整改要求，将生成一条 EPD_ISSUANCE 类型的整改发现项" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="epdRejectVisible = false">取消</el-button>
        <el-button type="danger" :loading="epdRejectLoading != null" @click="doEpdReject">确认驳回</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'

// ========== 任务 Tabs ==========
const mainTab = ref('tasks')

// ========== 常规核查任务（原有逻辑） ==========
const tasks = ref<any[]>([])
const findings = ref<any[]>([])
const summary = reactive<any>({ task_total: 0, task_doing: 0, open_count: 0, closed_count: 0 })
const loading = ref(false)
const saving = ref(false)
const drawer = ref(false)
const addVisible = ref(false)
const current = ref<any>(null)
const finding = reactive<any>({ category: 'FINDING', content: '', risk: '中', owner: '', deadline: '' })

async function loadAll() {
  loading.value = true
  try {
    const [t, s] = await Promise.all([
      request.get('/v1/gov/verification/tasks'),
      request.get('/v1/gov/verification/summary')
    ])
    tasks.value = Array.isArray((t as any)?.data) ? (t as any).data : []
    Object.assign(summary, (s as any)?.data ?? {})
  } catch (e: any) {
    ElMessage.error('核查工作台加载失败：' + (e?.message || '请稍后重试'))
  } finally { loading.value = false }
}
async function openFindings(row: any) {
  current.value = row
  drawer.value = true
  await loadFindings()
}
async function loadFindings() {
  try {
    const r: any = await request.get('/v1/gov/verification/findings', { params: { taskId: current.value?.id } })
    findings.value = Array.isArray(r?.data) ? r.data : []
  } catch { findings.value = [] }
}
async function saveFinding() {
  if (!finding.content.trim()) { ElMessage.warning('请填写内容'); return }
  saving.value = true
  try {
    await request.post('/v1/gov/verification/findings', {
      ...finding,
      taskId: current.value?.id,
      taskNo: current.value?.task_no
    })
    ElMessage.success('发现项已记录')
    addVisible.value = false
    finding.content = ''
    await Promise.all([loadFindings(), loadAll()])
  } catch (e: any) {
    ElMessage.error('保存失败：' + (e?.message || '请稍后重试'))
  } finally { saving.value = false }
}
async function closeFinding(id: number) {
  try {
    await request.post(`/v1/gov/verification/findings/${id}/close`)
    ElMessage.success('已闭环')
    await Promise.all([loadFindings(), loadAll()])
  } catch (e: any) {
    ElMessage.error('闭环失败：' + (e?.message || '请稍后重试'))
  }
}

// ========== EPD 核查（新增 Tab） ==========
const epdList = ref<any[]>([])
const epdLoading = ref(false)
const epdFilter = ref('')
const epdDetailVisible = ref(false)
const epdCurrent = ref<any>(null)
const epdApproveVisible = ref(false)
const epdRejectVisible = ref(false)
const epdApproveComment = ref('')
const epdRejectReason = ref('')
const epdApproveLoading = ref<number | null>(null)
const epdRejectLoading = ref<number | null>(null)
let _pendingEpdId: number | null = null

function epdStatusLabel(s: string) {
  const m: Record<string, string> = { DRAFT: '草稿', NONE: '未发起', DECLARED: '待核查', VERIFIED: '已通过', REJECTED: '已驳回', ISSUED: '已签发' }
  return m[s] || s || '—'
}
function epdTag(s: string): any {
  const m: Record<string, string> = { DRAFT: 'info', NONE: 'info', DECLARED: 'warning', VERIFIED: 'success', REJECTED: 'danger', ISSUED: 'primary' }
  return m[s] || 'info'
}
async function loadEpd() {
  epdLoading.value = true
  try {
    const r: any = await request.get('/v1/gov/verification/epd-list', { params: { status: epdFilter.value || undefined } })
    epdList.value = Array.isArray(r?.data) ? r.data : []
  } catch { epdList.value = [] }
  finally { epdLoading.value = false }
}
function showEpdDetail(row: any) { epdCurrent.value = row; epdDetailVisible.value = true }
function onEpdApprove(row: any) {
  _pendingEpdId = row.id
  epdApproveComment.value = ''
  epdApproveVisible.value = true
}
function onEpdReject(row: any) {
  _pendingEpdId = row.id
  epdRejectReason.value = ''
  epdRejectVisible.value = true
}
async function doEpdApprove() {
  if (_pendingEpdId == null) return
  epdApproveLoading.value = _pendingEpdId
  try {
    await request.post('/v1/gov/verification/epd-approve', { id: _pendingEpdId, comment: epdApproveComment.value || undefined })
    ElMessage.success('EPD 审核通过，状态置为 VERIFIED')
    epdApproveVisible.value = false
    await loadEpd()
  } catch (e: any) {
    ElMessage.error('审核失败：' + (e?.message || '请稍后重试'))
  } finally { epdApproveLoading.value = null; _pendingEpdId = null }
}
async function doEpdReject() {
  if (_pendingEpdId == null) return
  if (!epdRejectReason.value.trim()) { ElMessage.warning('请填写驳回原因'); return }
  epdRejectLoading.value = _pendingEpdId
  try {
    await request.post('/v1/gov/verification/epd-reject', { id: _pendingEpdId, reason: epdRejectReason.value })
    ElMessage.success('已驳回，并生成 EPD_ISSUANCE 类型整改发现项')
    epdRejectVisible.value = false
    await Promise.all([loadEpd(), loadAll()])
  } catch (e: any) {
    ElMessage.error('驳回失败：' + (e?.message || '请稍后重试'))
  } finally { epdRejectLoading.value = null; _pendingEpdId = null }
}

watch(mainTab, (v) => {
  if (v === 'epd') loadEpd()
})

onMounted(loadAll)
</script>

<style scoped lang="scss">
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; margin-bottom: 16px; }
.mini-card { background: var(--qn-card); border: 1px solid var(--qn-border); border-radius: var(--qn-radius); padding: 16px 18px; box-shadow: var(--qn-shadow);
  .k { font-size: 12.5px; color: var(--qn-text-3); margin-bottom: 6px; }
  .v { font-size: 24px; font-weight: 700; }
  &.warn .v { color: #e6a23c; } &.ok .v { color: #00a97e; } }
.drawer-head { margin-bottom: 12px; }
.filters { display: flex; gap: 10px; align-items: center; }
@media (max-width: 1100px) { .stat-grid { grid-template-columns: 1fr 1fr; } }
</style>
