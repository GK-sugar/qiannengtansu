<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('CBAM 正式期申报', 'CBAM Reporting (Official Phase)') }}</div>
      <div class="sub">{{ t('安装设施注册 · 年度申报 · 应购证书测算，规则参数由后端按年度返回', 'Installation registration · Annual declaration · Certificate cost calculation; rules returned by backend per year') }}</div>
    </div>

    <div class="top-row">
      <el-card class="rule-card" shadow="never">
        <div class="rule-line">
          <span>{{ t('申报年度', 'Report Year') }}</span>
          <el-select v-model="year" style="width: 110px" @change="loadRule(); loadDeclarations()">
            <el-option v-for="y in years" :key="y" :label="y + t(' 年', '')" :value="y" />
          </el-select>
          <template v-if="rule">
            <el-tag type="success" round>{{ t('免费配额 ', 'Free Allocation ') }}{{ rule.freeAllowancePct }}%</el-tag>
            <el-tag type="warning">EUA {{ rule.euaPrice }} €/t</el-tag>
            <el-tag type="info" round>{{ t('豁免线 ', 'Exemption ') }}{{ rule.exemptThreshold }} t</el-tag>
          </template>
          <span v-else class="rule-empty">{{ t('暂无申报规则', 'No rule available') }}</span>
        </div>
        <el-alert v-if="ruleError" type="error" :closable="false" show-icon :title="ruleError" class="rule-error" />
      </el-card>
      <el-alert type="info" :closable="false" show-icon class="xborder"
        :title="t('跨境合规：正式申报前需按欧盟要求做字段最小化、标识脱敏与第三方核查；本页数据仅用于测算与内部留档', 'Cross-border compliance: EU-level minimization, desensitization and third-party verification required before official submission; data on this page is for calculation and internal record only')" />
    </div>

    <div class="grid">
      <div class="page-card">
        <div class="page-card-title">
          <h3>{{ t('安装设施', 'Installations') }}</h3>
          <el-button size="small" type="primary" plain @click="instVisible = true">{{ t('注册设施', 'Register') }}</el-button>
        </div>
        <el-alert v-if="instError" type="error" :closable="false" show-icon :title="instError" class="list-error" />
        <el-table :data="installations" size="small" stripe v-loading="loadingInst" max-height="300" :empty-text="t('暂无安装设施', 'No installations')">
          <el-table-column prop="installation_code" :label="t('设施编号', 'Installation Code')" width="150" />
          <el-table-column prop="name" :label="t('名称', 'Name')" min-width="140" />
          <el-table-column prop="cn_code" label="CN Code" width="100" />
          <el-table-column prop="capacity" :label="t('产能(t/a)', 'Capacity (t/a)')" width="110" />
          <el-table-column prop="status" :label="t('状态', 'Status')" width="100" />
        </el-table>
      </div>

      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('年度申报测算', 'Annual Declaration Calculation') }}</h3></div>
        <el-form label-width="110px" label-position="left">
          <el-form-item :label="t('产品名称', 'Product Name')"><el-input v-model="decl.productName" /></el-form-item>
          <el-form-item :label="t('CN 编码', 'CN Code')"><el-input v-model="decl.cnCode" :placeholder="t('如 7207 10 00', 'e.g. 7207 10 00')" /></el-form-item>
          <el-form-item :label="t('出口量', 'Export Qty')"><el-input-number v-model="decl.exportQty" :min="0" :step="10" style="width:55%" /><span class="unit">t</span></el-form-item>
          <el-form-item :label="t('直接排放', 'Direct Emission')"><el-input-number v-model="decl.directEmission" :min="0" :step="10" style="width:55%" /><span class="unit">tCO₂e</span></el-form-item>
          <el-form-item :label="t('间接排放', 'Indirect Emission')"><el-input-number v-model="decl.indirectEmission" :min="0" :step="10" style="width:55%" /><span class="unit">tCO₂e</span></el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="computing" @click="compute">{{ t('测算并保存申报', 'Calculate & Save') }}</el-button>
          </el-form-item>
        </el-form>
        <el-descriptions v-if="declResult" :column="2" border size="small" class="result">
          <el-descriptions-item :label="t('隐含排放', 'Embedded Emission')">{{ declResult.embeddedEmission }} tCO₂e</el-descriptions-item>
          <el-descriptions-item :label="t('CBAM 因子', 'CBAM Factor')">{{ declResult.freeAllowancePct }}%</el-descriptions-item>
          <el-descriptions-item :label="t('年度累计出口', 'Annual Export')">{{ declResult.annualExportQty }} t</el-descriptions-item>
          <el-descriptions-item :label="t('50t 豁免', '50t Exemption')">{{ declResult.exempt ? t('是（免购证书）', 'Yes (exempt)') : t('否', 'No') }}</el-descriptions-item>
          <el-descriptions-item :label="t('间接排放计入', 'Indirect Included')">{{ declResult.indirectIncluded ? t('是', 'Yes') : t('否（钢铁/铝仅直接）', 'No (steel/aluminum: direct only)') }}</el-descriptions-item>
          <el-descriptions-item :label="t('应购证书成本', 'Certificate Cost')">{{ declResult.certificateCost }} €</el-descriptions-item>
        </el-descriptions>
      </div>
    </div>

    <div class="page-card decl-list">
      <div class="page-card-title"><h3>{{ t('申报记录', 'Declaration Records') }}</h3><el-button size="small" @click="loadDeclarations">{{ t('刷新', 'Refresh') }}</el-button></div>
      <el-alert v-if="declError" type="error" :closable="false" show-icon :title="declError" class="list-error" />
      <el-table :data="declarations" size="small" stripe max-height="320" :empty-text="t('暂无申报记录', 'No declarations')">
        <el-table-column prop="period_year" :label="t('年度', 'Year')" width="80" />
        <el-table-column prop="product_name" :label="t('产品', 'Product')" min-width="140" />
        <el-table-column prop="export_qty" :label="t('出口量(t)', 'Export (t)')" width="110" />
        <el-table-column prop="embedded_emission" :label="t('隐含排放(tCO₂e)', 'Embedded (tCO₂e)')" width="140" />
        <el-table-column prop="certificate_cost" :label="t('证书成本(€)', 'Cost (€)')" width="130" />
        <el-table-column prop="exempt" :label="t('豁免', 'Exempt')" width="80">
          <template #default="{ row }">{{ row.exempt ? t('是', 'Yes') : t('否', 'No') }}</template>
        </el-table-column>
        <el-table-column prop="status" :label="t('状态', 'Status')" width="110">
          <template #default="{ row }">
            <el-tooltip v-if="row.review_comment" :content="row.review_comment" placement="top">
              <el-tag :type="statusTagType('CBAM_DECL_STATUS', row.status)" size="small">{{ dictLabel('CBAM_DECL_STATUS', row.status) }}</el-tag>
            </el-tooltip>
            <el-tag v-else :type="statusTagType('CBAM_DECL_STATUS', row.status)" size="small">{{ dictLabel('CBAM_DECL_STATUS', row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('报送/回执', 'Submission / Receipt')" width="170">
          <template #default="{ row }">
            <el-button v-if="row.status === 'DRAFT'" link type="primary" size="small" :loading="submitting === row.id" @click="submitDeclaration(row)">{{ t('提交报送', 'Submit') }}</el-button>
            <el-button v-if="row.receipt_file_id" link type="success" size="small" @click="downloadReceipt(row)">{{ t('下载受理回执', 'Download receipt') }}</el-button>
            <span v-if="row.status === 'SUBMITTED'" class="muted">{{ t('待国家审核', 'Pending review') }}</span>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="instVisible" :title="t('注册 CBAM 安装设施', 'Register CBAM Installation')" width="520px">
      <el-form label-width="100px">
        <el-form-item :label="t('设施编号', 'Code')"><el-input v-model="inst.installationCode" :placeholder="t('留空自动生成', 'Auto-generate if empty')" /></el-form-item>
        <el-form-item :label="t('名称', 'Name')"><el-input v-model="inst.name" /></el-form-item>
        <el-form-item label="CN Code"><el-input v-model="inst.cnCode" /></el-form-item>
        <el-form-item :label="t('所在地区', 'Region')"><el-input v-model="inst.countryRegion" /></el-form-item>
        <el-form-item :label="t('年产能', 'Annual Capacity')"><el-input-number v-model="inst.capacity" :min="0" style="width:60%" /><span class="unit">t/a</span></el-form-item>
        <el-form-item :label="t('工艺路线', 'Process Route')"><el-input v-model="inst.processRoute" /></el-form-item>
        <el-form-item :label="t('母公司', 'Parent Company')"><el-input v-model="inst.parentCompany" /></el-form-item>
        <el-form-item :label="t('核查机构', 'Verifier')"><el-input v-model="inst.verifier" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="instVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="savingInst" @click="saveInstallation">{{ t('保存', 'Save') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import { t } from '@/utils/i18n'
import { dictLabel, statusTagType } from '@/utils/statusDict'
import { downloadFileById } from '@/utils/file'
import { errorMessage } from '@/types/api'

const years = [2026, 2027, 2028, 2029, 2030, 2031, 2032, 2033, 2034]
const year = ref(2026)
const rule = ref<Record<string, any> | null>(null)
const ruleError = ref('')
const installations = ref<any[]>([])
const declarations = ref<any[]>([])
const instError = ref('')
const declError = ref('')
const loadingInst = ref(false)
const computing = ref(false)
const savingInst = ref(false)
const instVisible = ref(false)
const declResult = ref<any>(null)
const submitting = ref<number | null>(null)

const decl = reactive({ productName: '', cnCode: '', exportQty: 0, directEmission: 0, indirectEmission: 0 })
const inst = reactive({ installationCode: '', name: '', cnCode: '', countryRegion: '', capacity: 0, processRoute: '', parentCompany: '', verifier: '' })

async function loadRule() {
  ruleError.value = ''
  try {
    const r: any = await request.get('/v1/enterprise/cbam/rule', { params: { year: year.value } })
    rule.value = r?.data ?? null
    if (!rule.value || rule.value.freeAllowancePct == null || rule.value.euaPrice == null || rule.value.exemptThreshold == null) {
      rule.value = null
      ruleError.value = t('后端未返回完整申报规则', 'Backend did not return complete rules')
    }
  } catch (e: any) {
    rule.value = null
    ruleError.value = t('申报规则加载失败：', 'Failed to load rules: ') + (e?.message || t('请稍后重试', 'Please try again later'))
  }
}
async function loadInstallations() {
  loadingInst.value = true
  instError.value = ''
  try {
    const r: any = await request.get('/v1/enterprise/cbam/installations')
    installations.value = Array.isArray(r?.data) ? r.data : []
  } catch (e: any) {
    installations.value = []
    instError.value = t('安装设施加载失败：', 'Failed to load installations: ') + (e?.message || t('请稍后重试', 'Please try again later'))
  } finally { loadingInst.value = false }
}
async function loadDeclarations() {
  declError.value = ''
  try {
    const r: any = await request.get('/v1/enterprise/cbam/declarations', { params: { year: year.value } })
    declarations.value = Array.isArray(r?.data) ? r.data : []
  } catch (e: any) {
    declarations.value = []
    declError.value = t('申报记录加载失败：', 'Failed to load declarations: ') + (e?.message || t('请稍后重试', 'Please try again later'))
  }
}
async function saveInstallation() {
  if (!inst.name.trim() || !inst.cnCode.trim()) {
    ElMessage.warning(t('请填写设施名称与 CN 编码', 'Please enter facility name and CN code'))
    return
  }
  savingInst.value = true
  try {
    const res: any = await request.post('/v1/enterprise/cbam/installations', { ...inst })
    if (res?.code !== 0 || !res?.data?.saved) throw new Error(res?.message || t('后端未确认设施注册结果', 'Backend did not confirm registration'))
    ElMessage.success(t('安装设施已注册', 'Installation registered'))
    instVisible.value = false
    await loadInstallations()
  } catch (e: any) {
    ElMessage.error(t('注册失败：', 'Registration failed: ') + (e?.message || t('请稍后重试', 'Please try again later')))
  } finally { savingInst.value = false }
}
async function compute() {
  if (!decl.productName.trim() || !decl.cnCode.trim()) {
    ElMessage.warning(t('请填写产品名称与 CN 编码', 'Please enter product name and CN code'))
    return
  }
  computing.value = true
  declResult.value = null
  try {
    const r: any = await request.post('/v1/enterprise/cbam/declarations', { ...decl, periodYear: year.value })
    if (r?.code !== 0 || !r?.data?.saved) throw new Error(r?.message || t('后端未确认申报保存结果', 'Backend did not confirm save'))
    declResult.value = r?.data ?? null
    ElMessage.success(t('申报已保存', 'Declaration saved'))
    await loadDeclarations()
  } catch (e: any) {
    ElMessage.error(t('申报失败：', 'Declaration failed: ') + (e?.message || t('请稍后重试', 'Please try again later')))
  } finally { computing.value = false }
}
async function submitDeclaration(row: { id: number }) {
  submitting.value = row.id
  try {
    const r = await request.post(`/v1/enterprise/cbam/declarations/${row.id}/submit`) as {
      code?: number; msg?: string; data?: { submitted?: boolean; already?: boolean }
    }
    if (r?.code !== 0 || !r?.data?.submitted) throw new Error(r?.msg || t('后端未确认报送结果', 'Backend did not confirm submission'))
    ElMessage.success(r?.data?.already ? t('该申报已处于报送状态', 'Already submitted') : t('申报已报送国家审核', 'Submitted for national review'))
    await loadDeclarations()
  } catch (e) {
    ElMessage.error(t('报送失败：', 'Submit failed: ') + errorMessage(e, t('请稍后重试', 'Please try again later')))
  } finally { submitting.value = null }
}
async function downloadReceipt(row: { declaration_no?: string; receipt_file_id?: number | null }) {
  if (!row.receipt_file_id) return
  try {
    const name = `${row.declaration_no || 'CBAM-DECL'}_受理回执.html`
    await downloadFileById(row.receipt_file_id, name)
  } catch (e) {
    ElMessage.error(t('回执下载失败：', 'Receipt download failed: ') + errorMessage(e, t('请稍后重试', 'Please try again later')))
  }
}
onMounted(() => { loadRule(); loadInstallations(); loadDeclarations() })
</script>

<style scoped lang="scss">
.top-row { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 16px; margin-bottom: 16px; align-items: stretch; }
.rule-card { min-width: 0; :deep(.el-card__body) { padding: 14px 18px; } }
.rule-line { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.rule-empty { color: var(--qn-text-3); font-size: 12px; }
.rule-error, .list-error { margin-top: 10px; }
.xborder { height: 100%; }
.grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 16px; align-items: start; }
.page-card { min-width: 0; overflow: hidden; }
.decl-list { margin-top: 16px; }
.unit { margin-left: 10px; color: var(--qn-text-3); font-size: 12px; }
.muted { color: var(--qn-text-3); font-size: 12px; }
.result { margin-top: 10px; }
@media (max-width: 1200px) { .top-row, .grid { grid-template-columns: 1fr; } }
</style>
