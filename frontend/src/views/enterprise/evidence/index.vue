<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('证据链管理', 'Evidence Chain') }}</div>
      <div class="sub">{{ t('将发票 / 磅单 / 运单 / 化验单 / 现场照片 逐条挂到业务对象，全链路可追溯', 'Attach invoices, weight tickets, waybills, lab reports and photos to business objects for full traceability') }}</div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('业务维度', 'By Business') }}</h3>
        <el-button size="small" type="primary" plain @click="addVisible = true">+ {{ t('新增证据', 'Add Evidence') }}</el-button>
      </div>

      <el-tabs v-model="activeTab" @tab-change="onTabChange">
        <el-tab-pane :label="t('核算报告', 'Accounting Report')" name="REPORT" />
        <el-tab-pane :label="t('碳足迹护照', 'Passport')" name="PASSPORT" />
        <el-tab-pane :label="t('产品碳足迹/EPD声明', 'Product Footprint/EPD')" name="DECLARATION" />
        <el-tab-pane :label="t('核算计算批次', 'Calc Batch')" name="CALC" />
      </el-tabs>

      <div v-if="activeTab === 'REPORT'" class="biz-select">
        <el-select v-model="selectedBizId" :placeholder="t('选择核算报告', 'Select report')" style="width:360px" clearable filterable>
          <el-option v-for="r in reports" :key="r.id" :label="`${r.report_no || r.id} · ${r.report_name || t('报告', 'Report')}`" :value="r.id" />
        </el-select>
      </div>
      <div v-else-if="activeTab === 'DECLARATION'" class="biz-select">
        <el-select v-model="selectedBizId" :placeholder="t('选择产品碳足迹 / EPD 声明', 'Select footprint / EPD')" style="width:420px" clearable filterable>
          <el-option v-for="f in footprints" :key="f.id" :label="`${f.product_name || t('产品', 'Product')} · ${f.period || ''}  ${f.epd_no || ''}`" :value="f.id" />
        </el-select>
      </div>
      <div v-else-if="activeTab === 'PASSPORT'" class="biz-select">
        <el-select v-model="selectedBizId" :placeholder="t('选择碳足迹护照', 'Select passport')" style="width:420px" clearable filterable>
          <el-option v-for="p in passports.filter((x) => x.passportId)" :key="p.passportId"
                     :label="`${p.passportNo || p.no} · ${p.product || ''}`" :value="p.passportId" />
        </el-select>
        <span class="dim-note">{{ t('仅已签发护照可挂证据', 'Only issued passports can attach evidence') }}</span>
      </div>
      <div v-else class="biz-select">
        <el-input v-model="selectedBizIdStr" :placeholder="t('请手动输入业务主表 ID（该列表暂未实现）', 'Enter business ID (list not implemented)')" style="width:320px" />
        <el-button size="small" type="primary" :disabled="!selectedBizIdStr" @click="applyCalcId">{{ t('确定', 'OK') }}</el-button>
      </div>

      <el-divider />

      <el-table v-if="selectedBizId" :data="evidences" size="small" stripe v-loading="loading">
        <el-table-column label="#" width="60" type="index" :index="rowIndex" />
        <el-table-column prop="evidence_type" :label="t('证据类型', 'Type')" width="140">
          <template #default="{ row }">
            <el-tag size="small" :type="evidenceTag(row.evidence_type)">
              {{ evidenceLabel(row.evidence_type) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="ticket_no" :label="t('单号', 'Ticket No.')" width="180" show-overflow-tooltip />
        <el-table-column prop="material_name" :label="t('物料/产品', 'Material/Product')" min-width="150" show-overflow-tooltip />
        <el-table-column prop="amount" :label="t('数量/金额', 'Qty/Amount')" width="130">
          <template #default="{ row }">{{ row.amount != null ? Number(row.amount).toFixed(3) : '—' }}</template>
        </el-table-column>
        <el-table-column :label="t('关联文件', 'Attached File')" min-width="200">
          <template #default="{ row }">
            <span v-if="row.file_id" class="file-link">
              📎 {{ row.file_name || 'sys_file#' + row.file_id }}
              <el-button link type="primary" size="small" @click="openFile(row)">{{ t('下载', 'Download') }}</el-button>
            </span>
            <span v-else-if="row.lab_report_no" class="file-link">🧪 {{ t('化验单', 'Lab Report') }} {{ row.lab_report_no }}</span>
            <span v-else style="color:#999">—</span>
          </template>
        </el-table-column>
        <el-table-column prop="remark" :label="t('备注', 'Remark')" min-width="160" show-overflow-tooltip />
        <el-table-column prop="create_time" :label="t('创建时间', 'Created At')" width="160" />
        <el-table-column :label="t('操作', 'Action')" width="120" fixed="right">
          <template #default="{ row }">
            <el-button link type="danger" size="small" :loading="delId === row.id" @click="onDelete(row)">{{ t('删除', 'Delete') }}</el-button>
          </template>
        </el-table-column>
        <template #empty><el-empty :description="t('还没有证据，点击右上角「新增证据」开始', 'No evidence yet. Click Add Evidence')" :image-size="70" /></template>
      </el-table>
      <el-empty v-else :description="t('请先选择业务主表', 'Select a business object first')" :image-size="70" />
    </div>

    <el-dialog v-model="addVisible" :title="t('新增证据', 'Add Evidence')" width="560px" :close-on-click-modal="false">
      <el-form :model="form" label-width="110px">
        <el-form-item :label="t('业务类型', 'Business Type')">
          <el-tag size="small">{{ activeTab }} · {{ evidenceBizLabel(activeTab) }}</el-tag>
        </el-form-item>
        <el-form-item :label="t('证据类型', 'Evidence Type')">
          <el-select v-model="form.evidenceType" style="width:100%">
            <el-option :label="t('发票', 'Invoice')" value="INVOICE" />
            <el-option :label="t('磅单', 'Weight Ticket')" value="WEIGHT_TICKET" />
            <el-option :label="t('运单', 'Waybill')" value="TRANSPORT" />
            <el-option :label="t('化验单', 'Lab Report')" value="LAB_REPORT" />
            <el-option :label="t('现场照片', 'Site Photo')" value="REPORT_PHOTO" />
            <el-option :label="t('其他', 'Other')" value="OTHER" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('发票/磅单号', 'Ticket No.')">
          <el-input v-model="form.ticketNo" :placeholder="t('可选：开票号 / 磅单号 / 运单号', 'Optional: invoice / weight / waybill no.')" />
        </el-form-item>
        <el-form-item :label="t('物料/产品', 'Material/Product')">
          <el-input v-model="form.materialName" :placeholder="t('可选', 'Optional')" />
        </el-form-item>
        <el-form-item :label="t('数量/金额', 'Qty/Amount')">
          <el-input-number v-model="form.amount" :precision="3" :min="0" :controls="false" style="width:100%" />
        </el-form-item>
        <el-form-item :label="t('关联文件', 'Attach File')">
          <el-upload :show-file-list="false" :limit="1" :http-request="uploadFile">
            <el-button size="small">{{ t('上传发票 / 磅单 / 运单 / 照片', 'Upload invoice / ticket / waybill / photo') }}</el-button>
          </el-upload>
          <span v-if="form.fileId" class="uploaded">
            {{ t('已上传：', 'Uploaded: ') }}{{ uploadedName || ('fileId ' + form.fileId) }}
            <el-button link type="primary" size="small" @click="openUploaded">{{ t('打开', 'Open') }}</el-button>
          </span>
        </el-form-item>
        <el-form-item :label="t('备注', 'Remark')">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
        <el-form-item :label="t('排序', 'Sort')">
          <el-input-number v-model="form.sort" :min="0" :controls="false" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="saving" @click="save">{{ t('保存', 'Save') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import request from '@/utils/request'
import { downloadFileById } from '@/utils/file'
import { t } from '@/utils/i18n'
import type { ApiResult } from '@/types/api'
import { errorMessage } from '@/types/api'

interface EvidenceRow {
  id: number
  evidence_type?: string
  ticket_no?: string
  material_name?: string
  amount?: number | string | null
  file_id?: number
  file_name?: string
  lab_report_no?: string
  remark?: string
  sort?: number
  create_time?: string
}
interface ReportOption { id: number; report_no?: string; report_name?: string }
interface FootprintOption { id: number; product_name?: string; period?: string; epd_no?: string }
interface PassportOption { passportId?: number; passportNo?: string; no?: string; product?: string }
interface EvidenceForm {
  evidenceType: string
  ticketNo: string
  materialName: string
  amount: number | null
  fileId: number | null
  remark: string
  sort: number
}

const activeTab = ref('REPORT')
const selectedBizId = ref<number | null>(null)
const selectedBizIdStr = ref('')
const loading = ref(false)
const saving = ref(false)
const delId = ref<number | null>(null)
const addVisible = ref(false)

const evidences = ref<EvidenceRow[]>([])
const reports = ref<ReportOption[]>([])
const footprints = ref<FootprintOption[]>([])
const passports = ref<PassportOption[]>([])
const uploadedName = ref('')

function rowIndex(i: number) {
  return evidences.value[i]?.sort ?? i + 1
}

const form = reactive<EvidenceForm>({
  evidenceType: 'INVOICE',
  ticketNo: '',
  materialName: '',
  amount: null,
  fileId: null,
  remark: '',
  sort: 0
})

function evidenceBizLabel(tab: string) {
  const map: Record<string, string> = {
    REPORT: t('核算报告', 'Accounting Report'),
    PASSPORT: t('碳足迹护照', 'Passport'),
    DECLARATION: t('产品碳足迹', 'Product Footprint'),
    CALC: t('核算批次', 'Calc Batch')
  }
  return map[tab] || tab
}
function evidenceLabel(type: string) {
  const m: Record<string, string> = {
    INVOICE: t('发票', 'Invoice'),
    WEIGHT_TICKET: t('磅单', 'Weight Ticket'),
    TRANSPORT: t('运单', 'Waybill'),
    LAB_REPORT: t('化验单', 'Lab Report'),
    REPORT_PHOTO: t('现场照片', 'Site Photo'),
    OTHER: t('其他', 'Other')
  }
  return m[type] || type || '—'
}
function evidenceTag(t: string) {
  const m: Record<string, string> = { INVOICE: 'primary', WEIGHT_TICKET: 'success', TRANSPORT: 'warning', LAB_REPORT: 'danger', REPORT_PHOTO: 'info', OTHER: '' }
  return m[t] || ''
}
function openFile(row: EvidenceRow) {
  if (row.file_id) downloadFileById(row.file_id, row.file_name || 'evidence')
}
function openUploaded() {
  if (form.fileId) downloadFileById(Number(form.fileId), uploadedName.value || 'evidence')
}

async function uploadFile(options: UploadRequestOptions) {
  const fd = new FormData()
  fd.append('file', options.file)
  fd.append('bizType', 'EVIDENCE')
  try {
    const r = await request.post('/v1/files/upload', fd, { headers: { 'Content-Type': 'multipart/form-data' } }) as ApiResult<{ fileId: number; name?: string }>
    if (r?.code !== 0 || !r.data?.fileId) throw new Error(r?.msg || t('上传失败', 'Upload failed'))
    form.fileId = r.data.fileId
    uploadedName.value = r.data.name || options.file?.name || ''
    ElMessage.success(t('文件已上传', 'File uploaded'))
  } catch (e) {
    ElMessage.error(t('上传失败：', 'Upload failed: ') + errorMessage(e, t('请稍后重试', 'Please try again later')))
  }
}

async function loadReports() {
  try {
    const r = await request.get('/v1/enterprise/report/list') as ApiResult<ReportOption[]>
    reports.value = Array.isArray(r?.data) ? r.data : []
  } catch { reports.value = [] }
}
async function loadFootprints() {
  try {
    const r = await request.get('/v1/enterprise/product-footprint/list') as ApiResult<FootprintOption[]>
    footprints.value = Array.isArray(r?.data) ? r.data : []
  } catch { footprints.value = [] }
}
async function loadPassports() {
  try {
    const r = await request.get('/v1/enterprise/passport/applications') as ApiResult<PassportOption[]>
    passports.value = Array.isArray(r?.data) ? r.data : []
  } catch { passports.value = [] }
}
async function onTabChange() {
  selectedBizId.value = null
  evidences.value = []
  if (activeTab.value === 'REPORT') loadReports()
  if (activeTab.value === 'DECLARATION') loadFootprints()
  if (activeTab.value === 'PASSPORT') loadPassports()
}

/** CALC 批次暂无列表，手工输入只接受正整数业务主表 ID */
function applyCalcId() {
  const id = Number(selectedBizIdStr.value)
  if (!Number.isSafeInteger(id) || id <= 0) {
    ElMessage.warning(t('请输入正整数业务主表 ID', 'Enter a positive integer business ID'))
    return
  }
  selectedBizId.value = id
}

watch(selectedBizId, async () => {
  if (selectedBizId.value) await loadEvidences()
})

async function loadEvidences() {
  if (!selectedBizId.value) return
  loading.value = true
  try {
    const r = await request.get('/v1/enterprise/evidence/preview-report/' + selectedBizId.value, {
      params: { type: activeTab.value }
    }) as ApiResult<EvidenceRow[]>
    evidences.value = Array.isArray(r?.data) ? r.data : []
  } catch {
    try {
      const r2 = await request.get('/v1/enterprise/evidence/by-biz', {
        params: { type: activeTab.value, id: selectedBizId.value }
      }) as ApiResult<EvidenceRow[]>
      evidences.value = Array.isArray(r2?.data) ? r2.data : []
    } catch { evidences.value = [] }
  } finally { loading.value = false }
}

async function save() {
  if (!selectedBizId.value) { ElMessage.warning(t('请先选择业务主表', 'Select a business object first')); return }
  saving.value = true
  try {
    await request.post('/v1/enterprise/evidence/add', {
      bizType: activeTab.value,
      bizId: selectedBizId.value,
      evidenceType: form.evidenceType,
      ticketNo: form.ticketNo,
      materialName: form.materialName,
      amount: form.amount,
      fileId: form.fileId,
      remark: form.remark,
      sort: form.sort
    })
    ElMessage.success(t('证据已添加', 'Evidence added'))
    addVisible.value = false
    form.evidenceType = 'INVOICE'; form.ticketNo = ''; form.materialName = ''
    form.amount = null; form.fileId = null; form.remark = ''; form.sort = 0
    uploadedName.value = ''
    await loadEvidences()
  } catch (e) {
    ElMessage.error(t('保存失败：', 'Save failed: ') + errorMessage(e, t('请稍后重试', 'Please try again later')))
  } finally { saving.value = false }
}

async function onDelete(row: EvidenceRow) {
  try {
    await ElMessageBox.confirm(t('确认删除该条证据？', 'Confirm deletion of this evidence?'), t('提示', 'Confirm'), { type: 'warning' })
  } catch {
    return
  }
  delId.value = row.id
  try {
    await request.delete('/v1/enterprise/evidence/' + row.id)
    ElMessage.success(t('已删除', 'Deleted'))
    await loadEvidences()
  } catch (e) {
    ElMessage.error(t('删除失败：', 'Delete failed: ') + errorMessage(e, t('请稍后重试', 'Please try again later')))
  } finally { delId.value = null }
}

onMounted(async () => {
  await loadReports()
})
</script>

<style scoped lang="scss">
.biz-select { display: flex; gap: 10px; margin-top: 8px; align-items: center; }
.file-link { color: var(--qn-text-2); font-size: 12.5px; }
.uploaded { margin-left: 12px; font-size: 12px; color: var(--qn-text-2); }
.dim-note { font-size: 11.5px; color: var(--qn-text-3); }
</style>
