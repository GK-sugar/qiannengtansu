<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">证据链管理</div>
      <div class="sub">将发票 / 磅单 / 运单 / 化验单 / 现场照片 逐条挂到业务对象，全链路可追溯</div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>业务维度</h3>
        <el-button size="small" type="primary" plain @click="addVisible = true">+ 新增证据</el-button>
      </div>

      <el-tabs v-model="activeTab" @tab-change="onTabChange">
        <el-tab-pane label="核算报告" name="REPORT" />
        <el-tab-pane label="碳足迹护照" name="PASSPORT" />
        <el-tab-pane label="产品碳足迹/EPD声明" name="DECLARATION" />
        <el-tab-pane label="核算计算批次" name="CALC" />
      </el-tabs>

      <div v-if="activeTab === 'REPORT'" class="biz-select">
        <el-select v-model="selectedBizId" placeholder="选择核算报告" style="width:360px" clearable filterable>
          <el-option v-for="r in reports" :key="r.id" :label="`${r.report_no || r.id} · ${r.report_name || '报告'}`" :value="r.id" />
        </el-select>
      </div>
      <div v-else-if="activeTab === 'DECLARATION'" class="biz-select">
        <el-select v-model="selectedBizId" placeholder="选择产品碳足迹 / EPD 声明" style="width:420px" clearable filterable>
          <el-option v-for="f in footprints" :key="f.id" :label="`${f.product_name || '产品'} · ${f.period || ''}  ${f.epd_no || ''}`" :value="f.id" />
        </el-select>
      </div>
      <div v-else-if="activeTab === 'PASSPORT'" class="biz-select">
        <el-select v-model="selectedBizId" placeholder="选择碳足迹护照" style="width:420px" clearable filterable>
          <el-option v-for="p in passports.filter((x: any) => x.passportId)" :key="p.passportId"
                     :label="`${p.passportNo || p.no} · ${p.product || ''}`" :value="p.passportId" />
        </el-select>
        <span class="dim-note">仅已签发护照可挂证据</span>
      </div>
      <div v-else class="biz-select">
        <el-input v-model="selectedBizIdStr" placeholder="请手动输入业务主表 ID（该列表暂未实现）" style="width:320px" />
        <el-button size="small" type="primary" :disabled="!selectedBizIdStr" @click="applyCalcId">确定</el-button>
      </div>

      <el-divider />

      <el-table v-if="selectedBizId" :data="evidences" size="small" stripe v-loading="loading">
        <el-table-column label="#" width="60" type="index" :index="rowIndex" />
        <el-table-column prop="evidence_type" label="证据类型" width="140">
          <template #default="{ row }">
            <el-tag size="small" :type="evidenceTag(row.evidence_type)">
              {{ evidenceLabel(row.evidence_type) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="ticket_no" label="单号" width="180" show-overflow-tooltip />
        <el-table-column prop="material_name" label="物料/产品" min-width="150" show-overflow-tooltip />
        <el-table-column prop="amount" label="数量/金额" width="130">
          <template #default="{ row }">{{ row.amount != null ? Number(row.amount).toFixed(3) : '—' }}</template>
        </el-table-column>
        <el-table-column label="关联文件" min-width="200">
          <template #default="{ row }">
            <span v-if="row.file_id" class="file-link">
              📎 {{ row.file_name || 'sys_file#' + row.file_id }}
              <el-button link type="primary" size="small" @click="openFile(row)">下载</el-button>
            </span>
            <span v-else-if="row.lab_report_no" class="file-link">🧪 化验单 {{ row.lab_report_no }}</span>
            <span v-else style="color:#999">—</span>
          </template>
        </el-table-column>
        <el-table-column prop="remark" label="备注" min-width="160" show-overflow-tooltip />
        <el-table-column prop="create_time" label="创建时间" width="160" />
        <el-table-column label="操作" width="120" fixed="right">
          <template #default="{ row }">
            <el-button link type="danger" size="small" :loading="delId === row.id" @click="onDelete(row)">删除</el-button>
          </template>
        </el-table-column>
        <template #empty><el-empty description="还没有证据，点击右上角「新增证据」开始" :image-size="70" /></template>
      </el-table>
      <el-empty v-else description="请先选择业务主表" :image-size="70" />
    </div>

    <el-dialog v-model="addVisible" title="新增证据" width="560px" :close-on-click-modal="false">
      <el-form :model="form" label-width="110px">
        <el-form-item label="业务类型">
          <el-tag size="small">{{ activeTab }} · {{ evidenceBizLabel(activeTab) }}</el-tag>
        </el-form-item>
        <el-form-item label="证据类型">
          <el-select v-model="form.evidenceType" style="width:100%">
            <el-option label="发票" value="INVOICE" />
            <el-option label="磅单" value="WEIGHT_TICKET" />
            <el-option label="运单" value="TRANSPORT" />
            <el-option label="化验单" value="LAB_REPORT" />
            <el-option label="现场照片" value="REPORT_PHOTO" />
            <el-option label="其他" value="OTHER" />
          </el-select>
        </el-form-item>
        <el-form-item label="发票/磅单号">
          <el-input v-model="form.ticketNo" placeholder="可选：开票号 / 磅单号 / 运单号" />
        </el-form-item>
        <el-form-item label="物料/产品">
          <el-input v-model="form.materialName" placeholder="可选" />
        </el-form-item>
        <el-form-item label="数量/金额">
          <el-input-number v-model="form.amount" :precision="3" :min="0" :controls="false" style="width:100%" />
        </el-form-item>
        <el-form-item label="关联文件">
          <el-upload :show-file-list="false" :limit="1" :http-request="uploadFile">
            <el-button size="small">上传发票 / 磅单 / 运单 / 照片</el-button>
          </el-upload>
          <span v-if="form.fileId" class="uploaded">
            已上传：{{ uploadedName || ('fileId ' + form.fileId) }}
            <el-button link type="primary" size="small" @click="openUploaded">打开</el-button>
          </span>
        </el-form-item>
        <el-form-item label="备注">
          <el-input v-model="form.remark" type="textarea" :rows="2" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="form.sort" :min="0" :controls="false" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/utils/request'
import { downloadFileById } from '@/utils/file'

const activeTab = ref('REPORT')
const selectedBizId = ref<number | null>(null)
const selectedBizIdStr = ref('')
const loading = ref(false)
const saving = ref(false)
const delId = ref<number | null>(null)
const addVisible = ref(false)

const evidences = ref<any[]>([])
const reports = ref<any[]>([])
const footprints = ref<any[]>([])
const passports = ref<any[]>([])
const uploadedName = ref('')

function rowIndex(i: number) {
  return evidences.value[i]?.sort ?? i + 1
}

const form = reactive<any>({
  evidenceType: 'INVOICE',
  ticketNo: '',
  materialName: '',
  amount: null,
  fileId: null,
  remark: '',
  sort: 0
})

function evidenceBizLabel(tab: string) {
  return ({ REPORT: '核算报告', PASSPORT: '碳足迹护照', DECLARATION: '产品碳足迹', CALC: '核算批次' } as any)[tab] || tab
}
function evidenceLabel(t: string) {
  const m: Record<string, string> = { INVOICE: '发票', WEIGHT_TICKET: '磅单', TRANSPORT: '运单', LAB_REPORT: '化验单', REPORT_PHOTO: '现场照片', OTHER: '其他' }
  return m[t] || t || '—'
}
function evidenceTag(t: string) {
  const m: Record<string, string> = { INVOICE: 'primary', WEIGHT_TICKET: 'success', TRANSPORT: 'warning', LAB_REPORT: 'danger', REPORT_PHOTO: 'info', OTHER: '' }
  return m[t] || ''
}
function openFile(row: any) {
  if (row.file_id) downloadFileById(row.file_id, row.file_name || 'evidence')
}
function openUploaded() {
  if (form.fileId) downloadFileById(Number(form.fileId), uploadedName.value || 'evidence')
}

async function uploadFile(options: any) {
  const fd = new FormData()
  fd.append('file', options.file)
  fd.append('bizType', 'EVIDENCE')
  try {
    const r: any = await request.post('/v1/files/upload', fd, { headers: { 'Content-Type': 'multipart/form-data' } })
    if (r?.code !== 0 || !r.data?.fileId) throw new Error(r?.message || '上传失败')
    form.fileId = r.data.fileId
    uploadedName.value = r.data.name || options.file?.name || ''
    ElMessage.success('文件已上传')
  } catch (e: any) {
    ElMessage.error('上传失败：' + (e?.message || '请稍后重试'))
  }
}

async function loadReports() {
  try {
    const r: any = await request.get('/v1/enterprise/report/list')
    reports.value = Array.isArray(r?.data) ? r.data : []
  } catch { reports.value = [] }
}
async function loadFootprints() {
  try {
    const r: any = await request.get('/v1/enterprise/product-footprint/list')
    footprints.value = Array.isArray(r?.data) ? r.data : []
  } catch { footprints.value = [] }
}
async function loadPassports() {
  try {
    const r: any = await request.get('/v1/enterprise/passport/applications')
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
    ElMessage.warning('请输入正整数业务主表 ID')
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
    const r: any = await request.get('/v1/enterprise/evidence/preview-report/' + selectedBizId.value, {
      params: { type: activeTab.value }
    })
    evidences.value = Array.isArray(r?.data) ? r.data : []
  } catch (e: any) {
    // fallback
    try {
      const r2: any = await request.get('/v1/enterprise/evidence/by-biz', { params: { type: activeTab.value, id: selectedBizId.value } })
      evidences.value = Array.isArray(r2?.data) ? r2.data : []
    } catch { evidences.value = [] }
  } finally { loading.value = false }
}

async function save() {
  if (!selectedBizId.value) { ElMessage.warning('请先选择业务主表'); return }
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
    ElMessage.success('证据已添加')
    addVisible.value = false
    form.evidenceType = 'INVOICE'; form.ticketNo = ''; form.materialName = ''
    form.amount = null; form.fileId = null; form.remark = ''; form.sort = 0
    uploadedName.value = ''
    await loadEvidences()
  } catch (e: any) {
    ElMessage.error('保存失败：' + (e?.message || '请稍后重试'))
  } finally { saving.value = false }
}

async function onDelete(row: any) {
  await ElMessageBox.confirm('确认删除该条证据？', '提示', { type: 'warning' })
  delId.value = row.id
  try {
    await request.delete('/v1/enterprise/evidence/' + row.id)
    ElMessage.success('已删除')
    await loadEvidences()
  } catch (e: any) {
    ElMessage.error('删除失败：' + (e?.message || '请稍后重试'))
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
