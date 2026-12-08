<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('核查工作台', 'Verification Workbench') }}</div>
      <div class="sub">{{ t('抽样计划 → 核查发现 → 整改（CAP）→ 核查声明，发现项闭环全程留痕', 'Sampling → Finding → CAP → Statement, closed-loop trace') }}</div>
    </div>

    <div class="stat-grid">
      <div class="mini-card"><div class="k">{{ t('核查任务', 'Tasks') }}</div><div class="v">{{ summary.task_total || 0 }}</div></div>
      <div class="mini-card"><div class="k">{{ t('进行中', 'In Progress') }}</div><div class="v">{{ summary.task_doing || 0 }}</div></div>
      <div class="mini-card warn"><div class="k">{{ t('未闭环发现', 'Open Findings') }}</div><div class="v">{{ summary.open_count || 0 }}</div></div>
      <div class="mini-card ok"><div class="k">{{ t('已闭环', 'Closed') }}</div><div class="v">{{ summary.closed_count || 0 }}</div></div>
    </div>

    <el-tabs v-model="mainTab">
      <el-tab-pane :label="t('常规核查任务', 'Regular Tasks')" name="tasks">
        <div class="page-card">
          <div class="page-card-title">
            <h3>{{ t('核查任务', 'Verification Tasks') }}</h3>
            <div class="filters">
              <el-button size="small" @click="loadAll">{{ t('刷新', 'Refresh') }}</el-button>
            </div>
          </div>
          <el-table :data="tasks" size="small" stripe v-loading="loading" max-height="460">
            <el-table-column prop="task_no" :label="t('任务编号', 'Task No.')" width="150" />
            <el-table-column prop="title" :label="t('任务标题', 'Task Title')" min-width="200" />
            <el-table-column prop="type" :label="t('类型', 'Type')" width="100" />
            <el-table-column prop="status" :label="t('状态', 'Status')" width="100">
              <template #default="{ row }">
                <el-tag size="small" round :type="$tag('TASK_STATUS', row.status)">
                  {{ $dict('TASK_STATUS', row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="open_count" :label="t('未闭环', 'Open')" width="90" />
            <el-table-column :label="t('操作', 'Actions')" width="160" fixed="right">
              <template #default="{ row }">
                <el-button size="small" link type="primary" @click="openFindings(row)">{{ t('发现项', 'Findings') }}</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination v-if="taskTotal > taskSize" class="pagination" layout="total, prev, pager, next"
                         :total="taskTotal" :current-page="taskPage" :page-size="taskSize"
                         @current-change="onTaskPage" />
        </div>
      </el-tab-pane>

      <el-tab-pane :label="t('EPD 核查', 'EPD Verification')" name="epd">
        <div class="page-card">
          <div class="page-card-title">
            <h3>{{ t('EPD 声明核查', 'EPD Declaration Verification') }}</h3>
            <div class="filters">
              <el-select v-model="epdFilter" size="small" :placeholder="t('状态筛选', 'Filter by status')" clearable style="width:140px" @change="onEpdFilterChange">
                <el-option :label="t('待核查 DECLARED', 'Pending DECLARED')" value="DECLARED" />
                <el-option :label="t('已核验 VERIFIED', 'Verified')" value="VERIFIED" />
                <el-option :label="t('已驳回 REJECTED', 'Rejected')" value="REJECTED" />
              </el-select>
              <el-button size="small" @click="loadEpd">{{ t('刷新', 'Refresh') }}</el-button>
            </div>
          </div>
          <el-table :data="epdList" size="small" stripe v-loading="epdLoading">
            <el-table-column prop="epd_no" :label="t('EPD 声明编号', 'EPD No.')" width="180" />
            <el-table-column prop="org_name" :label="t('企业', 'Enterprise')" min-width="180" show-overflow-tooltip />
            <el-table-column prop="product_name" :label="t('产品', 'Product')" min-width="160" show-overflow-tooltip />
            <el-table-column prop="period" :label="t('核算期', 'Period')" width="110" />
            <el-table-column :label="t('单位碳足迹', 'Unit Carbon Footprint')" width="130" align="right">
              <template #default="{ row }">{{ row.per_unit != null ? Number(row.per_unit).toFixed(4) + ' kgCO2e' : '—' }}</template>
            </el-table-column>
            <el-table-column prop="epd_status" :label="t('状态', 'Status')" width="120">
              <template #default="{ row }">
                <el-tag size="small" round :type="epdTag(row.epd_status)">{{ epdStatusLabel(row.epd_status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column :label="t('操作', 'Actions')" width="220" fixed="right">
              <template #default="{ row }">
                <el-button v-if="row.epd_status === 'DECLARED'" link type="success" size="small" :loading="epdApproveLoading === row.id" @click="onEpdApprove(row)">{{ t('通过', 'Approve') }}</el-button>
                <el-button v-if="row.epd_status === 'DECLARED'" link type="danger" size="small" :loading="epdRejectLoading === row.id" @click="onEpdReject(row)">{{ t('驳回', 'Reject') }}</el-button>
                <el-button v-if="row.epd_status === 'VERIFIED' && !row.epd_file_id" link type="primary" size="small" :loading="epdIssueLoading === row.id" @click="issueEpdCertificate(row)">{{ t('签发证书', 'Issue Certificate') }}</el-button>
                <el-button v-if="row.epd_file_id" link type="success" size="small" @click="downloadEpdCertificate(row)">{{ t('下载证书', 'Download Certificate') }}</el-button>
                <el-button link type="info" size="small" @click="showEpdDetail(row)">{{ t('详情', 'Detail') }}</el-button>
              </template>
            </el-table-column>
            <template #empty><el-empty :description="t('暂无 EPD 声明', 'No EPD declarations')" :image-size="70" /></template>
          </el-table>
          <el-pagination v-if="epdTotal > epdSize" class="pagination" layout="total, prev, pager, next"
                         :total="epdTotal" :current-page="epdPage" :page-size="epdSize"
                         @current-change="onEpdPage" />
        </div>
      </el-tab-pane>

      <el-tab-pane :label="t('整改闭环', 'Rectification Closure')" name="rectify">
        <div class="page-card">
          <div class="page-card-title">
            <h3>{{ t('企业整改事项', 'Enterprise Rectifications') }}</h3>
            <div class="filters">
              <el-select v-model="rectifyFilter" size="small" :placeholder="t('状态筛选', 'Filter by status')" clearable style="width:140px" @change="onRectifyFilter">
                <el-option :label="t('待整改', 'Pending')" value="PENDING" />
                <el-option :label="t('整改中', 'Rectifying')" value="RECTIFYING" />
                <el-option :label="t('已闭环', 'Closed')" value="CLOSED" />
              </el-select>
              <el-button size="small" :loading="rectifyLoading" @click="loadRectify">{{ t('刷新', 'Refresh') }}</el-button>
            </div>
          </div>
          <el-table :data="rectifyList" size="small" stripe v-loading="rectifyLoading">
            <el-table-column prop="issue_no" :label="t('整改编号', 'Issue No.')" width="150">
              <template #default="{ row }"><b class="mono">{{ row.issue_no }}</b></template>
            </el-table-column>
            <el-table-column prop="org_name" :label="t('企业', 'Enterprise')" min-width="160">
              <template #default="{ row }">{{ row.org_name }}<span class="dim">{{ row.city ? ' · ' + row.city : '' }}</span></template>
            </el-table-column>
            <el-table-column prop="source_type" :label="t('来源', 'Source')" width="100" />
            <el-table-column prop="topic" :label="t('整改事项', 'Topic')" min-width="220" show-overflow-tooltip />
            <el-table-column :label="t('风险', 'Risk')" width="70">
              <template #default="{ row }">{{ riskText(row.risk_level) }}</template>
            </el-table-column>
            <el-table-column :label="t('状态', 'Status')" width="90">
              <template #default="{ row }">
                <el-tag size="small" :type="rectifyTag(row.status)" round>{{ rectifyStatusText(row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column :label="t('提交时间', 'Submitted At')" width="160">
              <template #default="{ row }">{{ row.submit_time ? String(row.submit_time).replace('T', ' ').slice(0, 19) : '—' }}</template>
            </el-table-column>
            <el-table-column :label="t('操作', 'Actions')" width="130" fixed="right">
              <template #default="{ row }">
                <el-button v-if="isRectifying(row.status)" link type="success" size="small" @click="openClose(row)">{{ t('确认闭环', 'Close') }}</el-button>
                <span v-else-if="isClosed(row.status)" class="dim">{{ row.close_time ? String(row.close_time).replace('T', ' ').slice(0, 10) : t('已闭环', 'Closed') }}</span>
              </template>
            </el-table-column>
            <template #empty><el-empty :description="t('暂无整改事项', 'No rectifications')" :image-size="70" /></template>
          </el-table>
          <el-pagination v-if="rectifyTotal > rectifySize" class="pagination" layout="total, prev, pager, next"
                         :total="rectifyTotal" :current-page="rectifyPage" :page-size="rectifySize"
                         @current-change="onRectifyPage" />
        </div>
      </el-tab-pane>
    </el-tabs>

    <el-drawer v-model="drawer" :title="t('发现项', 'Findings') + ` · ${current?.task_no || ''}`" size="560px">
      <div class="drawer-head">
        <el-button size="small" type="primary" plain @click="addVisible = true">{{ t('新增发现项', 'Add Finding') }}</el-button>
      </div>
      <el-table :data="findings" size="small" stripe max-height="380">
        <el-table-column prop="category" :label="t('类别', 'Category')" width="90" />
        <el-table-column prop="content" :label="t('内容', 'Content')" min-width="180" show-overflow-tooltip />
        <el-table-column :label="t('风险', 'Risk')" width="70">
          <template #default="{ row }">{{ riskText(row.risk) }}</template>
        </el-table-column>
        <el-table-column prop="status" :label="t('状态', 'Status')" width="85">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'CLOSED' ? 'success' : 'warning'">{{ row.status === 'CLOSED' ? t('已闭环', 'Closed') : t('待整改', 'Pending Rectification') }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column width="80" align="center">
          <template #default="{ row }">
            <el-button v-if="row.status !== 'CLOSED'" link type="primary" size="small" @click="closeFinding(row.id)">{{ t('闭环', 'Close') }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="findingTotal > findingSize" class="pagination" layout="total, prev, pager, next"
                     :total="findingTotal" :current-page="findingPage" :page-size="findingSize"
                     @current-change="onFindingPage" />
      <el-empty v-if="!findings.length" :description="t('暂无发现项', 'No findings')" :image-size="70" />

      <el-dialog v-model="addVisible" :title="t('新增发现项', 'Add Finding')" width="480px" append-to-body>
        <el-form label-width="90px">
          <el-form-item :label="t('类别', 'Category')">
            <el-select v-model="finding.category" style="width:60%">
              <el-option :label="t('抽样计划', 'Sampling Plan')" value="SAMPLING" />
              <el-option :label="t('核查发现', 'Finding')" value="FINDING" />
              <el-option :label="t('整改要求', 'CAP')" value="CAP" />
              <el-option :label="t('核查声明', 'Statement')" value="STATEMENT" />
              <el-option :label="t('EPD 整改', 'EPD Rectification')" value="EPD_ISSUANCE" />
            </el-select>
          </el-form-item>
          <el-form-item :label="t('内容', 'Content')"><el-input v-model="finding.content" type="textarea" :rows="3" /></el-form-item>
          <el-form-item :label="t('风险', 'Risk')">
            <el-select v-model="finding.risk" style="width:40%">
              <el-option :label="t('高', 'High')" value="高" /><el-option :label="t('中', 'Medium')" value="中" /><el-option :label="t('低', 'Low')" value="低" />
            </el-select>
          </el-form-item>
          <el-form-item :label="t('责任人', 'Owner')"><el-input v-model="finding.owner" /></el-form-item>
          <el-form-item :label="t('整改期限', 'Rectify Deadline')"><el-date-picker v-model="finding.deadline" type="date" value-format="YYYY-MM-DD" style="width:60%" /></el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="addVisible = false">{{ t('取消', 'Cancel') }}</el-button>
          <el-button type="primary" :loading="saving" @click="saveFinding">{{ t('保存', 'Save') }}</el-button>
        </template>
      </el-dialog>
    </el-drawer>

    <el-dialog v-model="epdDetailVisible" :title="t('EPD 声明详情', 'EPD Detail')" width="560px">
      <el-descriptions v-if="epdCurrent" :column="1" border>
        <el-descriptions-item :label="t('声明编号', 'Declaration No.')">{{ epdCurrent.epd_no }}</el-descriptions-item>
        <el-descriptions-item :label="t('企业', 'Enterprise')">{{ epdCurrent.org_name }}</el-descriptions-item>
        <el-descriptions-item :label="t('产品', 'Product')">{{ epdCurrent.product_name }}</el-descriptions-item>
        <el-descriptions-item :label="t('功能单位', 'Functional Unit')">{{ epdCurrent.functional_unit }}</el-descriptions-item>
        <el-descriptions-item :label="t('核算期', 'Period')">{{ epdCurrent.period }}</el-descriptions-item>
        <el-descriptions-item :label="t('标准', 'Standard')">{{ epdCurrent.standard }}</el-descriptions-item>
        <el-descriptions-item :label="t('边界', 'Boundary')">{{ epdCurrent.boundary }}</el-descriptions-item>
        <el-descriptions-item :label="t('总排放 kgCO2e', 'Total Emission')">{{ epdCurrent.total_co2e }}</el-descriptions-item>
        <el-descriptions-item :label="t('单位足迹 kgCO2e/单位', 'Unit Footprint')">{{ epdCurrent.per_unit }}</el-descriptions-item>
        <el-descriptions-item :label="t('状态', 'Status')">{{ epdStatusLabel(epdCurrent.epd_status) }}</el-descriptions-item>
        <el-descriptions-item v-if="epdCurrent.epd_verify_hash" :label="t('证书 SHA-256', 'Certificate SHA-256')">
          <span class="mono">{{ epdCurrent.epd_verify_hash }}</span>
        </el-descriptions-item>
        <el-descriptions-item v-if="epdCurrent.epd_issue_time" :label="t('签发时间', 'Issue Time')">{{ epdCurrent.epd_issue_time }}</el-descriptions-item>
      </el-descriptions>
    </el-dialog>

    <el-dialog v-model="epdApproveVisible" :title="t('EPD 审核通过', 'EPD Approve')" width="480px">
      <el-form label-width="90px">
        <el-form-item :label="t('审核意见', 'Review Comment')">
          <el-input v-model="epdApproveComment" type="textarea" :rows="3" :placeholder="t('可选，留空将使用默认文案', 'Optional, default text if empty')" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="epdApproveVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="success" :loading="epdApproveLoading != null" @click="doEpdApprove">{{ t('确认通过', 'Confirm Approve') }}</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="epdRejectVisible" :title="t('EPD 审核驳回', 'EPD Reject')" width="480px">
      <el-form label-width="90px">
        <el-form-item :label="t('驳回原因', 'Reject Reason')">
          <el-input v-model="epdRejectReason" type="textarea" :rows="3" :placeholder="t('请填写整改要求，将生成一条 EPD_ISSUANCE 类型的整改发现项', 'Rectification requirements')" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="epdRejectVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="danger" :loading="epdRejectLoading != null" @click="doEpdReject">{{ t('确认驳回', 'Confirm Reject') }}</el-button>
      </template>
    </el-dialog>
    <el-dialog v-model="rectifyCloseVisible" :title="t('确认整改闭环', 'Confirm Rectification Closure')" width="480px">
      <el-descriptions :column="1" border size="small" v-if="rectifyCurrent">
        <el-descriptions-item :label="t('整改编号', 'Issue No.')">{{ rectifyCurrent.issue_no }}</el-descriptions-item>
        <el-descriptions-item :label="t('企业', 'Enterprise')">{{ rectifyCurrent.org_name }}</el-descriptions-item>
        <el-descriptions-item :label="t('整改事项', 'Topic')">{{ rectifyCurrent.topic }}</el-descriptions-item>
      </el-descriptions>
      <el-input v-model="rectifyCloseComment" type="textarea" :rows="3" class="mt12"
                :placeholder="t('请填写闭环意见（将写入哈希链）', 'Closure comment (written to hash chain)')" />
      <template #footer>
        <el-button @click="rectifyCloseVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="success" :loading="rectifyClosing" @click="submitRectifyClose">{{ t('确认闭环', 'Confirm') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import { t } from '@/utils/i18n'
import { downloadFileById } from '@/utils/file'
import type { ApiResult } from '@/types/api'
import { errorMessage } from '@/types/api'

interface VerificationTask {
  id: number
  task_no: string
  title?: string
  type?: string
  status?: string
  open_count?: number
  finding_count?: number
}
interface FindingRow {
  id?: number
  category?: string
  content?: string
  risk?: string
  status?: string
}
interface EpdRow {
  id: number
  epd_no?: string
  org_name?: string
  product_name?: string
  functional_unit?: string
  period?: string
  output_qty?: number | string
  total_co2e?: number | string
  per_unit?: number | string
  standard?: string
  boundary?: string
  epd_status?: string
  city?: string
  create_time?: string
  epd_file_id?: number | null
  epd_verify_hash?: string
  epd_issue_time?: string
}
interface VerificationSummary {
  task_total: number
  task_doing: number
  open_count: number
  closed_count: number
}
interface FindingForm {
  category: string
  content: string
  risk: string
  owner: string
  deadline: string
}

// ========== 任务 Tabs ==========
const mainTab = ref('tasks')

// ========== 常规核查任务（原有逻辑） ==========
const tasks = ref<VerificationTask[]>([])
const findings = ref<FindingRow[]>([])
const taskPage = ref(1)
const taskSize = ref(20)
const taskTotal = ref(0)
const findingPage = ref(1)
const findingSize = ref(20)
const findingTotal = ref(0)
const summary = reactive<VerificationSummary>({ task_total: 0, task_doing: 0, open_count: 0, closed_count: 0 })
const loading = ref(false)
const saving = ref(false)
const drawer = ref(false)
const addVisible = ref(false)
const current = ref<VerificationTask | null>(null)
const finding = reactive<FindingForm>({ category: 'FINDING', content: '', risk: '中', owner: '', deadline: '' })

function riskText(risk: unknown) {
  const value = String(risk ?? '')
  const map: Record<string, string> = {
    '高': t('高', 'High'), '中': t('中', 'Medium'), '低': t('低', 'Low'),
    HIGH: t('高', 'High'), MEDIUM: t('中', 'Medium'), LOW: t('低', 'Low')
  }
  return map[value] || value || '—'
}

async function loadAll() {
  loading.value = true
  try {
    const [taskRes, summaryRes] = await Promise.all([
      request.get('/v1/gov/verification/tasks', { params: { page: taskPage.value, size: taskSize.value } }) as Promise<ApiResult<VerificationTask[]>>,
      request.get('/v1/gov/verification/summary') as Promise<ApiResult<VerificationSummary>>
    ])
    const rows = Array.isArray(taskRes?.data) ? taskRes.data : []
    tasks.value = rows
    taskTotal.value = Number(taskRes?.total ?? rows.length)
    Object.assign(summary, summaryRes?.data ?? {})
  } catch (e) {
    ElMessage.error(t('核查工作台加载失败', 'Failed to load verification') + '：' + errorMessage(e, t('请稍后重试', 'Retry later')))
  } finally { loading.value = false }
}
function onTaskPage(next: number) {
  taskPage.value = next
  void loadAll()
}
async function openFindings(row: VerificationTask) {
  current.value = row
  findingPage.value = 1
  drawer.value = true
  await loadFindings()
}
async function loadFindings() {
  try {
    const r = await request.get('/v1/gov/verification/findings', {
      params: { taskId: current.value?.id, page: findingPage.value, size: findingSize.value }
    }) as ApiResult<FindingRow[]>
    const rows = Array.isArray(r?.data) ? r.data : []
    findings.value = rows
    findingTotal.value = Number(r?.total ?? rows.length)
  } catch (e) {
    findings.value = []
    findingTotal.value = 0
    ElMessage.error(t('核查发现项加载失败', 'Failed to load findings') + '：' + errorMessage(e, t('请稍后重试', 'Retry later')))
  }
}
function onFindingPage(next: number) {
  findingPage.value = next
  void loadFindings()
}
async function saveFinding() {
  if (!finding.content.trim()) { ElMessage.warning(t('请填写内容', 'Enter content')); return }
  saving.value = true
  try {
    await request.post('/v1/gov/verification/findings', {
      ...finding,
      owner: finding.owner.trim() || null,
      deadline: finding.deadline || null,
      taskId: current.value?.id,
      taskNo: current.value?.task_no
    })
    ElMessage.success(t('发现项已记录', 'Finding recorded'))
    addVisible.value = false
    finding.content = ''
    await Promise.all([loadFindings(), loadAll()])
  } catch (e) {
    ElMessage.error(t('保存失败', 'Save failed') + '：' + errorMessage(e, t('请稍后重试', 'Retry later')))
  } finally { saving.value = false }
}
async function closeFinding(id: number) {
  try {
    await request.post(`/v1/gov/verification/findings/${id}/close`)
    ElMessage.success(t('已闭环', 'Closed'))
    await Promise.all([loadFindings(), loadAll()])
  } catch (e) {
    ElMessage.error(t('闭环失败', 'Close failed') + '：' + errorMessage(e, t('请稍后重试', 'Retry later')))
  }
}

// ========== EPD 核查（新增 Tab） ==========
const epdList = ref<EpdRow[]>([])
const epdLoading = ref(false)
const epdFilter = ref('')
const epdPage = ref(1)
const epdSize = ref(20)
const epdTotal = ref(0)
const epdDetailVisible = ref(false)
const epdCurrent = ref<EpdRow | null>(null)
const epdApproveVisible = ref(false)
const epdRejectVisible = ref(false)
const epdApproveComment = ref('')
const epdRejectReason = ref('')
const epdApproveLoading = ref<number | null>(null)
const epdRejectLoading = ref<number | null>(null)
const epdIssueLoading = ref<number | null>(null)
let _pendingEpdId: number | null = null

function epdStatusLabel(s?: string) {
  const m: Record<string, string> = {
    DRAFT: t('草稿', 'Draft'), NONE: t('未发起', 'None'), DECLARED: t('待核查', 'Declared'),
    VERIFIED: t('已核验', 'Verified'), REJECTED: t('已驳回', 'Rejected'), ISSUED: t('已签发', 'Issued')
  }
  return m[s || ''] || s || '—'
}
function epdTag(s?: string): 'success' | 'warning' | 'danger' | 'info' | 'primary' {
  const m: Record<string, 'success' | 'warning' | 'danger' | 'info' | 'primary'> = { DRAFT: 'info', NONE: 'info', DECLARED: 'warning', VERIFIED: 'success', REJECTED: 'danger', ISSUED: 'primary' }
  return m[s || ''] || 'info'
}
async function loadEpd() {
  epdLoading.value = true
  try {
    const r = await request.get('/v1/gov/verification/epd-list', {
      params: { status: epdFilter.value || undefined, page: epdPage.value, size: epdSize.value }
    }) as ApiResult<EpdRow[]>
    const rows = Array.isArray(r?.data) ? r.data : []
    epdList.value = rows
    epdTotal.value = Number(r?.total ?? rows.length)
  } catch (e) {
    epdList.value = []
    epdTotal.value = 0
    ElMessage.error(t('EPD 核查列表加载失败', 'Failed to load EPD list') + '：' + errorMessage(e, t('请稍后重试', 'Retry later')))
  } finally { epdLoading.value = false }
}
function onEpdFilterChange() {
  epdPage.value = 1
  void loadEpd()
}
function onEpdPage(next: number) {
  epdPage.value = next
  void loadEpd()
}
function showEpdDetail(row: EpdRow) { epdCurrent.value = row; epdDetailVisible.value = true }
function onEpdApprove(row: EpdRow) {
  _pendingEpdId = row.id
  epdApproveComment.value = ''
  epdApproveVisible.value = true
}
function onEpdReject(row: EpdRow) {
  _pendingEpdId = row.id
  epdRejectReason.value = ''
  epdRejectVisible.value = true
}
async function doEpdApprove() {
  if (_pendingEpdId == null) return
  epdApproveLoading.value = _pendingEpdId
  try {
    await request.post('/v1/gov/verification/epd-approve', { id: _pendingEpdId, comment: epdApproveComment.value || undefined })
    ElMessage.success(t('EPD 审核通过，状态置为 VERIFIED', 'EPD approved, status VERIFIED'))
    epdApproveVisible.value = false
    await loadEpd()
  } catch (e) {
    ElMessage.error(t('审核失败', 'Approve failed') + '：' + errorMessage(e, t('请稍后重试', 'Retry later')))
  } finally { epdApproveLoading.value = null; _pendingEpdId = null }
}
async function doEpdReject() {
  if (_pendingEpdId == null) return
  if (!epdRejectReason.value.trim()) { ElMessage.warning(t('请填写驳回原因', 'Enter reject reason')); return }
  epdRejectLoading.value = _pendingEpdId
  try {
    await request.post('/v1/gov/verification/epd-reject', { id: _pendingEpdId, reason: epdRejectReason.value })
    ElMessage.success(t('已驳回，并生成 EPD_ISSUANCE 类型整改发现项', 'Rejected, CAP finding created'))
    epdRejectVisible.value = false
    await Promise.all([loadEpd(), loadAll()])
  } catch (e) {
    ElMessage.error(t('驳回失败', 'Reject failed') + '：' + errorMessage(e, t('请稍后重试', 'Retry later')))
  } finally { epdRejectLoading.value = null; _pendingEpdId = null }
}

async function issueEpdCertificate(row: EpdRow) {
  epdIssueLoading.value = row.id
  try {
    const r = await request.post(`/v1/gov/verification/epd/${row.id}/issue`) as ApiResult<Record<string, any>>
    if (r?.code !== 0 || !r?.data?.fileId) throw new Error(r?.msg || t('后端未返回证书文件', 'Backend did not return certificate file'))
    ElMessage.success(t('EPD 证书已签发并写入哈希链（区块 #{seq}）', 'EPD certificate issued and written to hash chain (block #{seq})').replace('{seq}', String(r.data.blockSeq ?? '—')))
    await loadEpd()
    await downloadFileById(r.data.fileId, r.data.fileName || `${row.epd_no || 'EPD'}_EPD环境声明.html`)
  } catch (e) {
    ElMessage.error(t('证书签发失败', 'Certificate issuance failed') + '：' + errorMessage(e, t('请稍后重试', 'Retry later')))
  } finally { epdIssueLoading.value = null }
}

async function downloadEpdCertificate(row: EpdRow) {
  if (!row.epd_file_id) return
  try {
    await downloadFileById(row.epd_file_id, `${row.epd_no || 'EPD'}_EPD环境声明.html`)
  } catch (e) {
    ElMessage.error(t('证书下载失败', 'Certificate download failed') + '：' + errorMessage(e, t('请稍后重试', 'Retry later')))
  }
}

// ========== 整改闭环 ==========
interface RectifyRow {
  id: number
  issue_no: string
  org_name: string
  city?: string
  source_type?: string
  topic: string
  risk_level?: string
  status: string
  submit_time?: string
  close_time?: string
  close_comment?: string
}
const rectifyList = ref<RectifyRow[]>([])
const rectifyLoading = ref(false)
const rectifyFilter = ref('')
const rectifyPage = ref(1)
const rectifySize = ref(20)
const rectifyTotal = ref(0)
const rectifyCloseVisible = ref(false)
const rectifyClosing = ref(false)
const rectifyCurrent = ref<RectifyRow | null>(null)
const rectifyCloseComment = ref('')

function rectifyStatusText(s?: string) {
  const map: Record<string, string> = {
    PENDING: t('待整改', 'Pending'), '待整改': t('待整改', 'Pending'),
    RECTIFYING: t('整改中', 'Rectifying'), '整改中': t('整改中', 'Rectifying'),
    CLOSED: t('已闭环', 'Closed'), '已闭环': t('已闭环', 'Closed')
  }
  return map[s || ''] || s || '—'
}
function rectifyTag(s?: string): 'success' | 'warning' | 'info' {
  if (s === 'CLOSED' || s === '已闭环') return 'success'
  if (s === 'RECTIFYING' || s === '整改中') return 'warning'
  return 'info'
}
function isRectifying(s?: string) {
  return s === 'RECTIFYING' || s === '整改中'
}
function isClosed(s?: string) {
  return s === 'CLOSED' || s === '已闭环'
}

async function loadRectify() {
  rectifyLoading.value = true
  try {
    const r = await request.get('/v1/gov/rectify/issues', {
      params: { status: rectifyFilter.value || undefined, page: rectifyPage.value, size: rectifySize.value }
    }) as ApiResult<RectifyRow[]>
    const rows = Array.isArray(r?.data) ? r.data : []
    rectifyList.value = rows
    rectifyTotal.value = Number(r?.total ?? rows.length)
  } catch (e) {
    rectifyList.value = []
    rectifyTotal.value = 0
    ElMessage.error(t('整改事项加载失败', 'Failed to load rectifications') + '：' + errorMessage(e, t('请稍后重试', 'Retry later')))
  } finally { rectifyLoading.value = false }
}
function onRectifyFilter() {
  rectifyPage.value = 1
  void loadRectify()
}
function onRectifyPage(next: number) {
  rectifyPage.value = next
  void loadRectify()
}
function openClose(row: RectifyRow) {
  rectifyCurrent.value = row
  rectifyCloseComment.value = ''
  rectifyCloseVisible.value = true
}
async function submitRectifyClose() {
  if (!rectifyCurrent.value) return
  rectifyClosing.value = true
  try {
    const r = await request.post(`/v1/gov/rectify/${encodeURIComponent(rectifyCurrent.value.issue_no)}/close`, {
      comment: rectifyCloseComment.value || undefined
    }) as ApiResult<{ closed?: boolean; already?: boolean; blockSeq?: number }>
    if (r?.code !== 0 || !r?.data?.closed) throw new Error(r?.msg || t('后端未确认闭环结果', 'Backend did not confirm closure'))
    ElMessage.success(t('整改已闭环并写入哈希链（区块 #{seq}）', 'Rectification closed and chained (block #{seq})')
      .replace('{seq}', String(r.data.blockSeq ?? '—')))
    rectifyCloseVisible.value = false
    await loadRectify()
  } catch (e) {
    ElMessage.error(t('闭环失败', 'Closure failed') + '：' + errorMessage(e, t('请稍后重试', 'Retry later')))
  } finally { rectifyClosing.value = false }
}

watch(mainTab, (v) => {
  if (v === 'epd') loadEpd()
  if (v === 'rectify') loadRectify()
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
.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12px; word-break: break-all; }
.filters { display: flex; gap: 10px; align-items: center; }
.pagination { margin-top: 14px; justify-content: flex-end; }
@media (max-width: 1100px) { .stat-grid { grid-template-columns: 1fr 1fr; } }
</style>
