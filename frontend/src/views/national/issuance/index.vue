<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">终审与发证中心</div>
      <div class="sub">终审决定与签发结果均由后端返回；接口失败时不生成护照号、防伪令牌或哈希</div>
    </div>

    <el-alert v-if="pendingError" class="error-alert" title="待终审清单加载失败" type="error" show-icon :closable="false" />
    <el-alert v-if="issuedError" class="error-alert" title="已签发护照加载失败" type="error" show-icon :closable="false" />
    <el-alert v-if="certError" class="error-alert" title="CBAM 证书加载失败" type="error" show-icon :closable="false" />

    <div class="stat-grid">
      <StatCard label="待终审申请" :value="pending.length" icon="DocumentChecked" tint="#ff5f56" suffix=" 件" :animated="false" />
      <StatCard label="今日已签发" :value="todayIssued" icon="Medal" tint="#00b581" suffix=" 本" extra="按后端签发时间统计" :animated="false" />
      <StatCard v-if="maxChainSeq !== null" label="当前列表最大存证区块" :value="maxChainSeq ?? 0" icon="Link" tint="#00d1ff" extra="来自已签发记录" :animated="false" />
      <StatCard label="累计签发护照" :value="issuedList.length" icon="Stamp" tint="#ffb020" suffix=" 本" extra="当前签发接口返回值" :animated="false" />
    </div>

    <div class="page-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="待终审清单" name="pending">
          <el-table :data="pending" size="small" v-loading="loading" empty-text="暂无待终审申请">
            <el-table-column prop="applicationNo" label="申请单号" width="160">
              <template #default="{ row }"><b class="mono">{{ row.applicationNo }}</b></template>
            </el-table-column>
            <el-table-column prop="entName" label="申请企业" min-width="180" />
            <el-table-column prop="productName" label="产品 / 声明单位" min-width="140" />
            <el-table-column prop="period" label="核算期" width="110" />
            <el-table-column label="碳足迹" width="130">
              <template #default="{ row }"><b class="green">{{ row.totalCo2e || '—' }}</b><span class="dim"> tCO2e</span></template>
            </el-table-column>
            <el-table-column label="复核结论" width="110">
              <template #default="{ row }">
                <el-tag :type="row.agencyConclusion === 'PASSED' ? 'success' : row.agencyConclusion === 'REJECTED' ? 'danger' : 'info'" size="small" round>
                  {{ row.agencyConclusion === 'PASSED' ? '复核通过' : row.agencyConclusion === 'REJECTED' ? '复核退回' : '暂无结论' }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="终审操作" width="220" fixed="right">
              <template #default="{ row }">
                <el-button link type="success" size="small" @click="openDecide(row, true)">通过并签发</el-button>
                <el-button link type="danger" size="small" @click="openDecide(row, false)">驳回</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="note-row">
            <el-icon><InfoFilled /></el-icon>
            <span>签发编号、防伪令牌与哈希链信息仅展示后端 /api/v1/national/issuance/decide 的真实返回结果。</span>
          </div>
        </el-tab-pane>

        <el-tab-pane label="已签发护照" name="issued">
          <el-table :data="issuedList" size="small" v-loading="loading" empty-text="暂无已签发护照">
            <el-table-column prop="applicationNo" label="申请单号" width="160">
              <template #default="{ row }"><b class="mono">{{ row.applicationNo }}</b></template>
            </el-table-column>
            <el-table-column prop="passportNo" label="护照编号" width="170">
              <template #default="{ row }"><el-tag type="success" size="small" effect="plain" round>{{ row.passportNo || '—' }}</el-tag></template>
            </el-table-column>
            <el-table-column prop="entName" label="持证企业" min-width="180" />
            <el-table-column prop="productName" label="产品" min-width="130" />
            <el-table-column label="存证区块" width="120">
              <template #default="{ row }"><span class="mono">{{ row.chainSeq == null ? '—' : '#' + row.chainSeq }}</span></template>
            </el-table-column>
            <el-table-column label="签发时间" width="160"><template #default="{ row }">{{ fmt(row.issueTime) }}</template></el-table-column>
            <el-table-column label="验真" width="110" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" :disabled="!row.verifyToken" @click="openVerify(row.verifyToken)">扫码验真</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="CBAM 证书" name="cbamCert">
          <div class="cert-toolbar">
            <span class="note-row plain">流程：登记核查报告 → 签发证书（自动渲染文件并上链）→ 下载 / 公开验真。验真码仅在签发时与证书文件中可见。</span>
            <div class="cert-actions">
              <el-button size="small" type="primary" plain @click="openReport">登记核查报告</el-button>
              <el-button size="small" :loading="certLoading || cbamPendingLoading" @click="reloadCbam">刷新</el-button>
            </div>
          </div>

          <div class="sub-title">待签发核查报告（{{ pendingReports.length }}）</div>
          <el-table :data="pendingReports" size="small" v-loading="cbamPendingLoading" empty-text="暂无待签发报告，请先登记核查报告">
            <el-table-column prop="report_no" label="报告编号" width="170">
              <template #default="{ row }"><b class="mono">{{ row.report_no }}</b></template>
            </el-table-column>
            <el-table-column prop="org_name" label="企业" min-width="160" />
            <el-table-column prop="period_year" label="年度" width="80" />
            <el-table-column label="核查排放(kg)" width="130">
              <template #default="{ row }">{{ Number(row.verified_co2e || 0).toLocaleString() }}</template>
            </el-table-column>
            <el-table-column label="应购量(t)" width="110">
              <template #default="{ row }"><b class="green">{{ fmtVolume(row.purchased_co2e) }}</b></template>
            </el-table-column>
            <el-table-column prop="eua_price_eur" label="EUA(€/t)" width="100" />
            <el-table-column label="操作" width="110" fixed="right">
              <template #default="{ row }">
                <el-button link type="success" size="small" @click="openIssue(row)">签发证书</el-button>
              </template>
            </el-table-column>
          </el-table>

          <div class="sub-title">已签发证书（{{ certs.length }}）</div>
          <el-table :data="certs" size="small" v-loading="certLoading" empty-text="暂无 CBAM 证书">
            <el-table-column prop="cert_no" label="证书编号" width="200">
              <template #default="{ row }"><b class="mono">{{ row.cert_no }}</b></template>
            </el-table-column>
            <el-table-column prop="org_name" label="履约企业" min-width="170" />
            <el-table-column prop="period_year" label="覆盖年度" width="90" />
            <el-table-column label="产品 / CN 编码" min-width="150">
              <template #default="{ row }">{{ row.product_name || '—' }}<span class="dim mono">{{ row.cn_code ? ' · ' + row.cn_code : '' }}</span></template>
            </el-table-column>
            <el-table-column label="可抵销量" width="110">
              <template #default="{ row }"><b class="green">{{ fmtVolume(row.volume_co2e) }}</b><span class="dim"> tCO₂e</span></template>
            </el-table-column>
            <el-table-column label="状态" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ISSUED' ? 'success' : row.status === 'REVOKED' ? 'danger' : 'info'" size="small" round>
                  {{ certStatusText(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column label="签发时间" width="160"><template #default="{ row }">{{ fmt(row.issue_time) }}</template></el-table-column>
            <el-table-column label="操作" width="220" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" :loading="downloadingId === row.id" @click="downloadCert(row)">下载证书</el-button>
                <el-button link type="primary" size="small" @click="openCertVerify(row)">验真页</el-button>
                <el-button v-if="row.status === 'ISSUED'" link type="danger" size="small" @click="openRevoke(row)">吊销</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>
      </el-tabs>
    </div>

    <!-- 登记核查报告 -->
    <el-dialog v-model="reportVisible" title="登记 CBAM 核查报告（国家端演示）" width="560px">
      <el-form label-width="130px" label-position="left">
        <el-form-item label="企业">
          <el-select v-model="reportForm.orgId" filterable placeholder="选择企业" style="width: 100%">
            <el-option v-for="o in orgs" :key="o.id" :label="`${o.name}（${o.city || '—'}）`" :value="o.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="覆盖年度"><el-input-number v-model="reportForm.periodYear" :min="2024" :max="2040" /></el-form-item>
        <el-form-item label="核查排放(kg)"><el-input-number v-model="reportForm.verifiedCo2e" :min="0" :step="1000" style="width: 90%" /></el-form-item>
        <el-form-item label="行业基准(kg)"><el-input-number v-model="reportForm.benchmarkCo2e" :min="0" :step="1000" style="width: 90%" /></el-form-item>
        <el-form-item label="免费配额比例"><el-input-number v-model="reportForm.freeQuotaPct" :min="0" :max="1" :step="0.005" :precision="3" /></el-form-item>
        <el-form-item label="EUA(€/t)"><el-input-number v-model="reportForm.euaPriceEur" :min="0" :step="1" :precision="2" /></el-form-item>
        <el-form-item label="产品名称"><el-input v-model="reportForm.productName" placeholder="如：钢坯/粗钢" /></el-form-item>
        <el-form-item label="CN 编码"><el-input v-model="reportForm.cnCode" placeholder="如：7206900000" /></el-form-item>
      </el-form>
      <div class="issue-tip"><el-icon><InfoFilled /></el-icon><span>应购量 = max(核查排放 − 行业基准, 0) × (1 − 免费配额比例)，登记后进入待签发列表。</span></div>
      <template #footer>
        <el-button @click="reportVisible = false">取消</el-button>
        <el-button type="primary" :loading="reportSubmitting" @click="submitReport">登记</el-button>
      </template>
    </el-dialog>

    <!-- 签发证书 -->
    <el-dialog v-model="issueVisible" title="签发 CBAM 应购证书" width="520px">
      <el-descriptions :column="2" border size="small" v-if="issueRow">
        <el-descriptions-item label="报告编号">{{ issueRow.report_no }}</el-descriptions-item>
        <el-descriptions-item label="企业">{{ issueRow.org_name }}</el-descriptions-item>
        <el-descriptions-item label="年度">{{ issueRow.period_year }}</el-descriptions-item>
        <el-descriptions-item label="应购量">{{ fmtVolume(issueRow.purchased_co2e) }} t</el-descriptions-item>
      </el-descriptions>
      <el-form label-width="90px" label-position="left" class="mt12">
        <el-form-item label="产品名称"><el-input v-model="issueForm.productName" placeholder="证书上展示的产品名" /></el-form-item>
        <el-form-item label="CN 编码"><el-input v-model="issueForm.cnCode" placeholder="海关 CN 编码（可选）" /></el-form-item>
      </el-form>
      <div class="issue-tip">
        <el-icon><Medal /></el-icon>
        <span>签发后自动生成证书编号、6 位验真码与 verify_hash，渲染证书文件并写入哈希链。</span>
      </div>
      <template #footer>
        <el-button @click="issueVisible = false">取消</el-button>
        <el-button type="primary" :loading="issueSubmitting" @click="submitIssue">确认签发</el-button>
      </template>
    </el-dialog>

    <!-- 吊销证书 -->
    <el-dialog v-model="revokeVisible" title="吊销 CBAM 证书" width="480px">
      <el-descriptions :column="1" border size="small" v-if="revokeRow">
        <el-descriptions-item label="证书编号">{{ revokeRow.cert_no }}</el-descriptions-item>
        <el-descriptions-item label="企业">{{ revokeRow.org_name }}</el-descriptions-item>
      </el-descriptions>
      <el-input v-model="revokeReason" type="textarea" :rows="3" class="mt12" placeholder="请填写吊销原因（将随证书状态留痕）" />
      <template #footer>
        <el-button @click="revokeVisible = false">取消</el-button>
        <el-button type="danger" :loading="revokeSubmitting" @click="submitRevoke">确认吊销</el-button>
      </template>
    </el-dialog>

    <!-- 终审决定 -->
    <el-dialog v-model="decideVisible" :title="decideApprove ? '终审通过与签发确认' : '终审驳回'" width="560px">
      <el-descriptions :column="2" border size="small" v-if="current">
        <el-descriptions-item label="申请单号">{{ current.applicationNo }}</el-descriptions-item>
        <el-descriptions-item label="核算期">{{ current.period || '—' }}</el-descriptions-item>
        <el-descriptions-item label="申请企业" :span="2">{{ current.entName }}</el-descriptions-item>
        <el-descriptions-item label="产品">{{ current.productName }}</el-descriptions-item>
        <el-descriptions-item label="碳足迹">{{ current.totalCo2e || '—' }} tCO2e</el-descriptions-item>
      </el-descriptions>
      <div v-if="!decideApprove" class="reject-box">
        <el-input v-model="rejectReason" type="textarea" :rows="3" placeholder="请填写驳回原因（将退回核查机构并同步企业）" />
      </div>
      <div v-else class="issue-tip">
        <el-icon><Medal /></el-icon>
        <span>确认后由后端完成护照编号生成、哈希链存证、防伪令牌与签发记录保存。</span>
      </div>
      <template #footer>
        <el-button @click="decideVisible = false">取消</el-button>
        <el-button :type="decideApprove ? 'primary' : 'danger'" :loading="deciding" @click="doDecide">
          {{ decideApprove ? '确认签发' : '确认驳回' }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 护照预览：仅使用后端签发响应 -->
    <el-dialog v-model="ppVisible" width="820px" class="pp-dialog" title="碳足迹护照 · 已签发">
      <div class="passport" :key="ppNonce">
        <div class="pp-left">
          <div class="pp-kicker">CARBON FOOTPRINT PASSPORT</div>
          <div class="pp-title">碳足迹护照</div>
          <div class="pp-sub">中国国家级终审签发 · 欧盟/国际互认</div>
          <div class="pp-field"><label>护照编号</label><b>{{ pp.passportNo }}</b></div>
          <div class="pp-field"><label>持证企业</label><b>{{ pp.entName }}</b></div>
          <div class="pp-field"><label>产品 / 声明单位</label><b>{{ pp.productName }} · 1t</b></div>
          <div class="pp-field"><label>签发日期</label><b>{{ fmt(pp.issuedAt) }}</b></div>
          <div class="pp-field"><label>有效期至</label><b>{{ fmt(pp.validTo) }}</b></div>
          <div class="pp-field"><label>存证区块</label><b class="big">{{ pp.chainSeq == null ? '—' : '#' + pp.chainSeq }}</b></div>
        </div>
        <div class="pp-right">
          <div class="qr-wrap">
            <qrcode-vue :value="verifyUrl" :size="180" level="M" render-as="svg" :margin="1" class="qr-svg" />
            <div class="qr-tip">扫码验真 · 防伪令牌 {{ shortToken }}</div>
          </div>
          <div class="pp-meta">
            <div class="pm-row"><span>存证哈希</span><b class="mono">{{ pp.hashValue || '—' }}</b></div>
            <div class="pm-row"><span>签发信息</span><b>{{ pp.signer || '—' }}</b></div>
          </div>
          <img src="@/assets/seal/gov-seal.svg" class="pp-seal" alt="" />
        </div>
      </div>
      <template #footer>
        <el-button @click="ppVisible = false">关闭</el-button>
        <el-button type="primary" plain :disabled="!pp.verifyToken" @click="openVerify(pp.verifyToken)">打开公开验真页</el-button>
      </template>
    </el-dialog>

    <!-- 扫码验真 -->
    <el-dialog v-model="verifyVisible" title="扫码验真 · 公开验真页" width="440px">
      <div class="verify-box" v-if="verifyToken">
        <qrcode-vue :value="verifyUrlFor" :size="190" level="M" render-as="svg" :margin="1" class="qr-svg" />
        <div class="verify-line">防伪令牌：<b class="mono">{{ verifyToken }}</b></div>
        <div class="verify-line dim">验真地址：{{ verifyUrlFor }}</div>
        <div class="verify-note">使用微信 / 浏览器扫码即可打开公开验真页，核验护照哈希与签发记录。</div>
        <div v-if="isLocalOrigin" class="verify-note lan-tip">手机需与电脑连接同一 Wi-Fi；若扫码打不开，请配置可访问的公网或局域网地址。</div>
      </div>
      <template #footer>
        <el-button @click="verifyVisible = false">关闭</el-button>
        <el-button type="primary" :disabled="!verifyToken" @click="goPublicVerify">打开公开验真页</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { InfoFilled, Medal } from '@element-plus/icons-vue'
import QrcodeVue from 'qrcode.vue'
import request, { unwrapData } from '@/utils/request'
import StatCard from '@/components/StatCard.vue'
import { downloadFileById } from '@/utils/file'
import { isLocalOrigin, publicOrigin } from '@/utils/publicUrl'

interface Row {
  id?: number
  applicationNo: string
  entName: string
  period: string
  productName: string
  totalCo2e: string | number
  intensity: string | number
  agencyConclusion: string
  status?: string
  passportNo?: string | null
  chainSeq?: number | null
  verifyToken?: string | null
  hashValue?: string
  signerName?: string
  issueTime?: string
  createTime?: string
}

interface Decision {
  applicationNo?: string
  approval?: boolean
  status?: string
  passportNo?: string
  verifyToken?: string
  hashChainSeq?: number | null
  hashValue?: string
  signer?: string
  issuedAt?: string
  validFrom?: string
  validTo?: string
  rejectReason?: string
}

const tab = ref('pending')
const pendingLoading = ref(false)
const issuedLoading = ref(false)
const loading = computed(() => pendingLoading.value || issuedLoading.value)
const pending = ref<Row[]>([])
const issuedList = ref<Row[]>([])
const pendingError = ref(false)
const issuedError = ref(false)

interface CertRow {
  id: number
  cert_no: string
  org_name: string
  period_year: number
  cn_code?: string
  product_name?: string
  volume_co2e: number
  status: string
  issue_time?: string
}
const certs = ref<CertRow[]>([])
const certLoading = ref(false)
const certError = ref(false)
const downloadingId = ref<number | null>(null)

interface PendingReport {
  id: number
  report_no: string
  org_name: string
  period_year: number
  verified_co2e: number
  benchmark_co2e: number
  purchased_co2e: number
  eua_price_eur?: number
  conclusion?: string
}
const pendingReports = ref<PendingReport[]>([])
const cbamPendingLoading = ref(false)
const orgs = ref<{ id: number; name: string; city?: string }[]>([])
const reportVisible = ref(false)
const reportSubmitting = ref(false)
const reportForm = reactive({
  orgId: null as number | null,
  periodYear: 2026,
  verifiedCo2e: 980000,
  benchmarkCo2e: 800000,
  freeQuotaPct: 0.975,
  euaPriceEur: 87.27,
  productName: '',
  cnCode: ''
})
const issueVisible = ref(false)
const issueSubmitting = ref(false)
const issueRow = ref<PendingReport | null>(null)
const issueForm = reactive({ productName: '', cnCode: '' })
const revokeVisible = ref(false)
const revokeSubmitting = ref(false)
const revokeRow = ref<CertRow | null>(null)
const revokeReason = ref('')

const decideVisible = ref(false)
const deciding = ref(false)
const decideApprove = ref(true)
const rejectReason = ref('')
const current = ref<Row | null>(null)

const ppVisible = ref(false)
const ppNonce = ref(0)
const pp = reactive({
  passportNo: '',
  verifyToken: '',
  chainSeq: null as number | null,
  hashValue: '',
  entName: '',
  productName: '',
  issuedAt: '',
  validTo: '',
  signer: ''
})

const publicBase = ref(location.origin)
const verifyVisible = ref(false)
const verifyToken = ref('')
const verifyUrl = computed(() => pp.verifyToken ? `${publicBase.value}/verify/${encodeURIComponent(pp.verifyToken)}` : '')
const verifyUrlFor = computed(() => verifyToken.value ? `${publicBase.value}/verify/${encodeURIComponent(verifyToken.value)}` : '')
const shortToken = computed(() => (pp.verifyToken || '').slice(0, 12))

const todayIssued = computed(() => {
  const today = localDateString(new Date())
  return issuedList.value.filter((row) => String(row.issueTime || '').slice(0, 10) === today).length
})
const maxChainSeq = computed(() => {
  const values = issuedList.value.map((row) => row.chainSeq).filter((value): value is number => typeof value === 'number')
  return values.length ? Math.max(...values) : null
})

function fmt(value?: string | null) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '—'
}

function localDateString(date: Date) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function normalizeRow(value: Partial<Row> & { hashChainSeq?: number | null }): Row {
  return {
    id: value.id,
    applicationNo: value.applicationNo || '',
    entName: value.entName || '',
    period: value.period || '',
    productName: value.productName || '',
    totalCo2e: value.totalCo2e ?? '',
    intensity: value.intensity ?? '',
    agencyConclusion: value.agencyConclusion || '',
    status: value.status,
    passportNo: value.passportNo,
    chainSeq: value.hashChainSeq ?? value.chainSeq ?? null,
    verifyToken: value.verifyToken,
    hashValue: value.hashValue,
    signerName: value.signerName,
    issueTime: value.issueTime,
    createTime: value.createTime
  }
}

async function loadPending() {
  pendingLoading.value = true
  pendingError.value = false
  try {
    const data = unwrapData<Row[]>(await request.get('/v1/national/issuance/pending'))
    if (!Array.isArray(data)) throw new Error('待终审响应格式不正确')
    pending.value = data.map((row) => normalizeRow(row))
  } catch {
    pending.value = []
    pendingError.value = true
  } finally {
    pendingLoading.value = false
  }
}

async function loadIssued() {
  issuedLoading.value = true
  issuedError.value = false
  try {
    const data = unwrapData<Row[]>(await request.get('/v1/national/issuance/issued'))
    if (!Array.isArray(data)) throw new Error('已签发响应格式不正确')
    issuedList.value = data.map((row) => normalizeRow(row))
  } catch {
    issuedList.value = []
    issuedError.value = true
  } finally {
    issuedLoading.value = false
  }
}

function openDecide(row: Row, approve: boolean) {
  current.value = row
  decideApprove.value = approve
  rejectReason.value = ''
  decideVisible.value = true
}

async function doDecide() {
  if (!current.value) return
  if (!decideApprove.value && !rejectReason.value.trim()) {
    ElMessage.warning('请填写驳回原因')
    return
  }

  deciding.value = true
  const application = current.value
  const approve = decideApprove.value
  const reason = rejectReason.value.trim()
  try {
    const data = unwrapData<Decision>(await request.post('/v1/national/issuance/decide', {
      applicationNo: application.applicationNo,
      approval: String(approve),
      entName: application.entName,
      period: application.period,
      productName: application.productName,
      totalCo2e: String(application.totalCo2e).replace(/,/g, ''),
      intensity: String(application.intensity),
      rejectReason: approve ? undefined : reason
    }))
    if (!data) throw new Error('终审接口未返回结果')

    if (approve) {
      if (data.status !== 'APPROVED' || !data.passportNo || !data.verifyToken) {
        throw new Error('后端未返回完整签发结果')
      }
      Object.assign(pp, {
        passportNo: data.passportNo,
        verifyToken: data.verifyToken,
        chainSeq: data.hashChainSeq ?? null,
        hashValue: data.hashValue || '',
        entName: application.entName,
        productName: application.productName,
        issuedAt: data.issuedAt || '',
        validTo: data.validTo || '',
        signer: data.signer || ''
      })
      decideVisible.value = false
      ppNonce.value += 1
      ppVisible.value = true
      ElMessage.success('国家终审通过，后端已签发护照并写入哈希链存证')
    } else {
      if (data.status !== 'REJECTED') throw new Error('后端未确认驳回结果')
      decideVisible.value = false
      ElMessage.warning('已驳回：' + (data.rejectReason || reason))
    }

    await Promise.all([loadPending(), loadIssued()])
  } catch (error: any) {
    ElMessage.error('终审操作失败：' + (error?.message || '请稍后重试'))
  } finally {
    deciding.value = false
  }
}

function openVerify(token?: string | null) {
  if (!token) {
    ElMessage.info('该记录暂无后端签发的防伪令牌')
    return
  }
  verifyToken.value = token
  verifyVisible.value = true
}

function certStatusText(status?: string) {
  return ({ ISSUED: '已签发', REVOKED: '已吊销', PENDING: '待签发', EXPIRED: '已过期' } as Record<string, string>)[status || ''] || status || '—'
}

function fmtVolume(kg?: number | string) {
  const n = Number(kg || 0) / 1000
  return n.toLocaleString(undefined, { maximumFractionDigits: 2 })
}

async function loadCerts() {
  certLoading.value = true
  certError.value = false
  try {
    const data = unwrapData<CertRow[]>(await request.get('/v1/national/cbam/cert/list'))
    if (!Array.isArray(data)) throw new Error('证书响应格式不正确')
    certs.value = data
  } catch {
    certs.value = []
    certError.value = true
  } finally {
    certLoading.value = false
  }
}

async function loadPendingReports() {
  cbamPendingLoading.value = true
  try {
    const data = unwrapData<PendingReport[]>(await request.get('/v1/national/cbam/cert/pending'))
    if (!Array.isArray(data)) throw new Error('待签发响应格式不正确')
    pendingReports.value = data
  } catch {
    pendingReports.value = []
  } finally {
    cbamPendingLoading.value = false
  }
}

async function loadOrgs() {
  try {
    const data = unwrapData<{ id: number; name: string; city?: string }[]>(await request.get('/v1/national/cbam/cert/orgs'))
    orgs.value = Array.isArray(data) ? data : []
  } catch {
    orgs.value = []
  }
}

async function reloadCbam() {
  await Promise.all([loadPendingReports(), loadCerts()])
}

function openReport() {
  reportVisible.value = true
  if (!orgs.value.length) void loadOrgs()
}

async function submitReport() {
  if (!reportForm.orgId) { ElMessage.warning('请选择企业'); return }
  if (!reportForm.periodYear) { ElMessage.warning('请填写覆盖年度'); return }
  reportSubmitting.value = true
  try {
    const res: any = await request.post('/v1/national/cbam/cert/reports', { ...reportForm })
    if (res?.code !== 0) throw new Error(res?.message || '登记失败')
    ElMessage.success(`核查报告 ${res.data?.reportNo || ''} 已登记，可签发证书`)
    reportVisible.value = false
    await loadPendingReports()
  } catch (e: any) {
    ElMessage.error('登记失败：' + (e?.message || '请稍后重试'))
  } finally {
    reportSubmitting.value = false
  }
}

function openIssue(row: PendingReport) {
  issueRow.value = row
  issueForm.productName = ''
  issueForm.cnCode = ''
  issueVisible.value = true
}

async function submitIssue() {
  if (!issueRow.value) return
  issueSubmitting.value = true
  try {
    const res: any = await request.post('/v1/national/cbam/cert/issue', {
      reportId: issueRow.value.id,
      productName: issueForm.productName || undefined,
      cnCode: issueForm.cnCode || undefined
    })
    if (res?.code !== 0) throw new Error(res?.message || '签发失败')
    issueVisible.value = false
    ElMessage.success(`证书 ${res.data?.certNo} 已签发；验真码 ${res.data?.verifyCode}（仅本次显示，证书文件中可见）`)
    await reloadCbam()
  } catch (e: any) {
    ElMessage.error('签发失败：' + (e?.message || '请稍后重试'))
  } finally {
    issueSubmitting.value = false
  }
}

function openRevoke(row: CertRow) {
  revokeRow.value = row
  revokeReason.value = ''
  revokeVisible.value = true
}

async function submitRevoke() {
  if (!revokeRow.value) return
  if (!revokeReason.value.trim()) { ElMessage.warning('请填写吊销原因'); return }
  revokeSubmitting.value = true
  try {
    const res: any = await request.post(`/v1/national/cbam/cert/${revokeRow.value.id}/revoke`, { reason: revokeReason.value.trim() })
    if (res?.code !== 0) throw new Error(res?.message || '吊销失败')
    revokeVisible.value = false
    ElMessage.success('证书已吊销')
    await loadCerts()
  } catch (e: any) {
    ElMessage.error('吊销失败：' + (e?.message || '请稍后重试'))
  } finally {
    revokeSubmitting.value = false
  }
}

function openCertVerify(row: CertRow) {
  window.open(`/verify-cert?certNo=${encodeURIComponent(row.cert_no)}`, '_blank')
}

async function downloadCert(row: CertRow) {
  downloadingId.value = row.id
  try {
    const res: any = await request.post(`/v1/national/cbam/cert/${row.id}/document`)
    if (res?.code !== 0 || !res.data?.fileId) throw new Error(res?.message || '后端未返回证书文件')
    await downloadFileById(res.data.fileId, res.data.fileName || row.cert_no + '_CBAM应购证书.html')
    ElMessage.success('证书文件已下载，可用浏览器「打印 → 另存为 PDF」归档')
    await loadCerts()
  } catch (e: any) {
    ElMessage.error('证书文件获取失败：' + (e?.message || '请稍后重试'))
  } finally {
    downloadingId.value = null
  }
}

function goPublicVerify() {
  if (!verifyToken.value) return
  window.open(verifyUrlFor.value, '_blank')
  verifyVisible.value = false
}

onMounted(async () => {
  publicBase.value = await publicOrigin()
  await Promise.all([loadPending(), loadIssued(), loadCerts(), loadPendingReports()])
})
</script>

<style scoped lang="scss">
.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12.5px; }
.green { color: var(--qn-primary); }
.dim { color: var(--qn-text-3); font-size: 12px; }
.note-row { margin-top: 14px; display: flex; align-items: center; gap: 8px; font-size: 12.5px; color: var(--qn-text-3); }
.note-row.plain { margin: 0; }
.cert-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 10px; }
.cert-actions { display: flex; gap: 8px; }
.sub-title { margin: 14px 0 8px; font-size: 13px; font-weight: 700; color: var(--qn-text-2); }
.mt12 { margin-top: 12px; }
.reject-box { margin-top: 6px; }
.issue-tip { display: flex; align-items: center; gap: 10px; margin-top: 10px; padding: 12px 14px; border-radius: 10px; font-size: 13px; color: #0d7a5f; background: rgba(0, 181, 129, 0.08); border: 1px solid rgba(0, 181, 129, 0.2); }
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; margin-bottom: 16px; }
.error-alert { margin-bottom: 14px; }

.passport {
  display: grid;
  grid-template-columns: 7fr 5fr;
  border-radius: 18px;
  overflow: hidden;
  box-shadow: 0 24px 60px rgba(8, 34, 60, 0.22);
  min-height: 430px;
  animation: pp-in 0.8s cubic-bezier(0.22, 1, 0.36, 1) both;
}
@keyframes pp-in { from { opacity: 0; transform: translateY(18px) rotateX(8deg); } to { opacity: 1; transform: none; } }
.pp-left {
  padding: 34px;
  color: #eaf6f2;
  background:
    radial-gradient(360px 220px at 110% -10%, rgba(0, 209, 255, 0.4), transparent 60%),
    linear-gradient(150deg, #052e26 0%, #064a3d 48%, #073d33 100%);
  position: relative;
  &::before { content: ''; position: absolute; inset: 0; background-image: repeating-linear-gradient(108deg, transparent 0 18px, rgba(255,255,255,0.012) 18px 19px); }
}
.pp-kicker { font-size: 10px; letter-spacing: 4px; color: #70dfc0; }
.pp-title { font-size: 34px; font-weight: 800; letter-spacing: 10px; margin: 9px 0 4px; }
.pp-sub { font-size: 12px; color: #9ac8b8; letter-spacing: 2px; margin-bottom: 22px; }
.pp-field { display: flex; justify-content: space-between; align-items: baseline; gap: 12px; padding: 9px 0; border-bottom: 1px dashed rgba(120, 220, 190, 0.25); font-size: 13px;
  label { color: #86c5b1; white-space: nowrap; }
  b { color: #fff; font-variant-numeric: tabular-nums; text-align: right; &.big { color: #4ce6b8; font-size: 19px; } } }
.pp-right { background: #fdfefe; padding: 34px 28px; display: flex; flex-direction: column; align-items: center; gap: 14px; position: relative; }
.qr-wrap { text-align: center;
  .qr-svg { border-radius: 10px; box-shadow: 0 10px 26px rgba(8, 34, 60, 0.14); background: #fff; }
  .qr-tip { margin-top: 10px; font-size: 11.5px; color: var(--qn-text-3); letter-spacing: 1px; } }
.pp-meta { width: 100%; font-size: 12px; color: var(--qn-text-2);
  .pm-row { display: flex; justify-content: space-between; gap: 10px; padding: 7px 0; border-bottom: 1px dashed #e3ebf2;
    b { color: var(--qn-text); text-align: right; } .mono { font-size: 11px; } } }
.pp-seal { width: 106px; height: 106px; position: absolute; right: 22px; bottom: 18px; opacity: 0.9; transform: rotate(-8deg); }
@media (max-width: 700px) {
  .passport { grid-template-columns: 1fr; min-height: 0; }
  .pp-left, .pp-right { padding: 22px 18px; }
  .pp-right { align-items: flex-start; }
  .pp-title { font-size: 24px; letter-spacing: 4px; }
  .pp-seal { position: static; align-self: flex-end; margin-top: 6px; }
}

.verify-box { display: flex; flex-direction: column; align-items: center; gap: 10px; padding: 8px 0 4px; text-align: center;
  .qr-svg { border-radius: 10px; box-shadow: 0 8px 22px rgba(8, 34, 60, 0.14); background: #fff; padding: 6px; } }
.verify-line { font-size: 12.5px; color: var(--qn-text); &.dim { color: var(--qn-text-3); font-size: 11.5px; word-break: break-all; } }
.verify-note { margin-top: 4px; font-size: 11.5px; color: var(--qn-text-3); line-height: 1.7; }
.lan-tip { color: #64748b; padding-top: 4px; border-top: 1px dashed var(--qn-border); }
@media (max-width: 1100px) { .stat-grid { grid-template-columns: 1fr 1fr; } }
</style>
