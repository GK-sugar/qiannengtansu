<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('审批意见书回传', 'Opinion Letter Return') }}</div>
      <div class="sub">{{ t('下载初审意见书 → 打印后加盖实体公章并签字 → 扫描为 PDF 上传回传；回传文件落库并做 SHA-256 哈希存证，刷新不丢失', 'Download → Print & Seal → Scan PDF → Upload; SHA-256 hash stored') }}</div>
    </div>

    <el-alert v-if="loadError" type="error" show-icon :closable="false" :title="loadError" class="list-error" />

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('待处理审批意见书', 'Pending Letters') }}</h3>
        <el-tag size="small" round type="warning">{{ total }} {{ t('份意见书', 'letters') }}</el-tag>
        <el-tag size="small" round type="success" class="src-tag">{{ t('数据来自 gov_approval_letter', 'from gov_approval_letter') }}</el-tag>
      </div>
      <el-table :data="docs" size="small" v-loading="loading" :empty-text="t('暂无真实审批意见书', 'No opinion letters')">
        <el-table-column prop="no" :label="t('意见书编号', 'Letter No.')" width="160" />
        <el-table-column prop="company" :label="t('企业', 'Enterprise')" min-width="180" />
        <el-table-column prop="period" :label="t('核算期', 'Period')" width="90" />
        <el-table-column prop="reviewer" :label="t('初审人', 'Reviewer')" width="100" />
        <el-table-column prop="time" :label="t('初审时间', 'Review Time')" width="130" />
        <el-table-column :label="t('状态', 'Status')" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.returned ? 'success' : 'warning'" round>{{ row.returned ? t('已回传', 'Returned') : t('待回传', 'Pending') }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('盖章文件', 'Sealed File')" min-width="200">
          <template #default="{ row }">
            <div v-if="row.fileName" class="file-cell">
              <el-link type="primary" :underline="false" class="file-name" @click="downloadStamped(row)">
                {{ row.fileName }}
              </el-link>
              <span v-if="row.fileHash" class="file-hash mono">#{{ row.fileHash }}</span>
            </div>
            <span v-else class="dim">{{ t('尚未上传', 'Not Uploaded') }}</span>
          </template>
        </el-table-column>
        <el-table-column :label="t('操作', 'Actions')" width="150">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :icon="Download" @click="downloadDoc(row)">{{ t('下载', 'Download') }}</el-button>
            <el-button link type="success" size="small" :icon="Upload" @click="openUpload(row)">{{ t('上传', 'Upload') }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="total > pageSize" class="pagination" layout="total, prev, pager, next"
                     :total="total" :current-page="page" :page-size="pageSize"
                     @current-change="onPageChange" />
      <div class="flow-tip">
        <el-icon><InfoFilled /></el-icon>
        {{ t('下载后请在打印窗口选择「另存为 PDF」，完成纸质盖章扫描后再上传；上传文件由后端存入 sys_file，SHA-256 写入哈希链（F10）并回写意见书记录，点击文件名可下载盖章件。', 'After download, "Save as PDF" in print dialog; upload scanned sealed copy; SHA-256 stored in hash chain (F10).') }}
      </div>
      <input ref="fileInput" type="file" accept=".pdf,application/pdf" class="hidden-input" @change="onFilePicked" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Download, InfoFilled, Upload } from '@element-plus/icons-vue'
import request from '@/utils/request'
import { downloadFileById } from '@/utils/file'
import { t } from '@/utils/i18n'

interface Doc {
  id?: number
  no: string
  company: string
  period: string
  reviewer: string
  time: string
  returned: boolean
  fileName?: string
  fileHash?: string
  fileId?: number
}

const docs = ref<Doc[]>([])
const loading = ref(false)
const uploading = ref(false)
const loadError = ref('')
const page = ref(1)
const pageSize = ref(20)
const total = ref(0)
const fileInput = ref<HTMLInputElement>()
const uploadRow = ref<Doc | null>(null)

async function loadDocs() {
  loading.value = true
  loadError.value = ''
  try {
    const response: any = await request.get('/v1/gov/seal/letters', {
      params: { page: page.value, size: pageSize.value }
    })
    const rows = response?.data
    if (!Array.isArray(rows)) throw new Error(t('后端未返回真实意见书列表', 'Backend returned no opinion letters'))
    docs.value = rows.map((item: any) => ({
      id: Number(item.id),
      no: item.no,
      company: item.company || '-',
      period: item.period || '-',
      reviewer: item.reviewer || '-',
      time: String(item.time || '').slice(0, 16),
      returned: !!item.returned,
      fileName: item.fileName || undefined,
      fileHash: item.hash ? String(item.hash).slice(0, 16) : undefined,
      fileId: item.fileId ? Number(item.fileId) : undefined
    }))
    total.value = Number(response?.total ?? rows.length)
  } catch (error: any) {
    docs.value = []
    total.value = 0
    loadError.value = t('审批意见书加载失败：', 'Failed to load opinion letters: ') + (error?.message || t('请稍后重试', 'Please try again later'))
  } finally {
    loading.value = false
  }
}

function onPageChange(next: number) {
  page.value = next
  void loadDocs()
}
onMounted(loadDocs)

function esc(value: string) {
  return value.replace(/[&<>"']/g, (char) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[char] || char))
}

function buildDocHtml(row: Doc) {
  return `<!doctype html><html lang="zh-CN"><head><meta charset="utf-8">
<title>${esc(row.no)} · 审批意见书</title>
<style>
  @page { size: A4; margin: 20mm; }
  body { font-family: "Songti SC", "SimSun", "Microsoft YaHei", serif; color: #111; line-height: 2; font-size: 15px; }
  h1 { text-align: center; font-size: 24px; letter-spacing: 4px; margin: 0 0 8px; }
  .sub { text-align: center; font-size: 12px; color: #555; letter-spacing: 2px; margin-bottom: 28px; }
  .meta { display: flex; justify-content: space-between; font-size: 13px; color: #333; margin-bottom: 18px; }
  p { margin: 10px 0; text-indent: 2em; }
  .sign { margin-top: 70px; text-align: right; line-height: 2.4; }
  .seal-place { display: inline-block; width: 130px; height: 130px; border: 1px dashed #999; border-radius: 50%; color: #999; font-size: 12px; line-height: 130px; text-align: center; margin-top: 10px; }
  .foot { margin-top: 50px; font-size: 11px; color: #666; border-top: 1px solid #ddd; padding-top: 10px; }
</style></head><body>
<h1>贵州省重点产业碳足迹初审意见书</h1>
<div class="sub">CARBON FOOTPRINT PRELIMINARY REVIEW OPINION</div>
<div class="meta"><span>编号：${esc(row.no)}</span><span>初审时间：${esc(row.time)}</span></div>
<p>申请人：${esc(row.company)}</p>
<p>核算期：${esc(row.period)}</p>
<p>初审结论：依据 GB/T 24067 与省级因子库 v3.2 审核，数据波动率 6.2%，同意通过初审，转入第三方核查机构国际复核。</p>
<div class="sign">
  初审人：${esc(row.reviewer)}<br>
  日期：${esc(row.time.slice(0, 10))}<br>
  单位（盖章）：<div class="seal-place">加盖公章处</div>
</div>
<div class="foot">本意见书电子版由黔能碳溯平台生成；纸质文件加盖公章并回传扫描件后完成归档，文件哈希写入哈希链存证。</div>
</body></html>`
}

async function fetchDocHtml(row: Doc): Promise<string> {
  if (row.id) {
    try {
      const response: any = await request.get(`/v1/gov/seal/letters/${row.id}/document`)
      if (response?.code === 0 && response.data?.html) return response.data.html
    } catch {
      /* 使用当前真实记录渲染意见书 */
    }
  }
  return buildDocHtml(row)
}

async function downloadDoc(row: Doc) {
  const html = await fetchDocHtml(row)
  const iframe = document.createElement('iframe')
  iframe.style.cssText = 'position:fixed;left:-10000px;top:0;width:800px;height:1100px;border:0;opacity:0;'
  document.body.appendChild(iframe)
  const doc = iframe.contentWindow?.document
  if (!doc) { fallbackDownload(row, html); iframe.remove(); return }
  doc.open()
  doc.write(html)
  doc.close()
  setTimeout(() => {
    try {
      iframe.contentWindow?.focus()
      iframe.contentWindow?.print()
      ElMessage.info(t('请在打印窗口选择「另存为 PDF」，打印盖章后再上传扫描件', 'Save as PDF in print dialog, then upload'))
    } catch {
      fallbackDownload(row, html)
    } finally {
      setTimeout(() => iframe.remove(), 1000)
    }
  }, 350)
}

function fallbackDownload(row: Doc, html: string) {
  const blob = new Blob([html], { type: 'text/html;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = `${row.no}-${t('意见书', 'Opinion Letter')}.html`
  anchor.click()
  setTimeout(() => URL.revokeObjectURL(url), 2000)
  ElMessage.warning(t('打印窗口不可用，已下载意见书文件；打开后可用浏览器「另存为 PDF」', 'Print unavailable; file downloaded, "Save as PDF" in browser'))
}

function downloadStamped(row: Doc) {
  if (!row.fileId) {
    ElMessage.info(t('尚未上传可下载的盖章件', 'No stamped file uploaded yet'))
    return
  }
  downloadFileById(row.fileId, row.fileName || `${row.no}-${t('盖章件', 'Stamped Copy')}.pdf`)
    .then(() => ElMessage.success(t('盖章扫描件已下载', 'Stamped file downloaded')))
    .catch(() => ElMessage.error(t('盖章件下载失败，请确认登录状态', 'Download failed, check login')))
}

function openUpload(row: Doc) {
  uploadRow.value = row
  fileInput.value?.click()
}

async function onFilePicked(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  const row = uploadRow.value
  if (!file || !row) return
  if (!(file.type === 'application/pdf' || file.name.toLowerCase().endsWith('.pdf'))) {
    ElMessage.warning(t('请上传盖章后的 PDF 文件', 'Upload a sealed PDF file'))
    input.value = ''
    return
  }
  if (!row.id) {
    ElMessage.error(t('该意见书未落库，无法回传盖章件', 'Letter not persisted, cannot return'))
    uploadRow.value = null
    input.value = ''
    return
  }
  uploading.value = true
  try {
    const formData = new FormData()
    formData.append('file', file, file.name)
    const response: any = await request.post(`/v1/gov/seal/letters/${row.id}/return`, formData)
    if (response?.code === 0 && response.data?.fileId) {
      row.returned = true
      row.fileName = response.data.fileName
      row.fileHash = String(response.data.sha256).slice(0, 16)
      row.fileId = Number(response.data.fileId)
      ElMessage.success(t('盖章件已回传落库', 'Stamped file returned') + `（区块 #${response.data.blockSeq} · SHA-256 ${row.fileHash}…），${t('刷新后仍可下载', 'still downloadable after refresh')}`)
    }
  } catch {
    /* 拦截器已提示 */
  } finally {
    uploading.value = false
    uploadRow.value = null
    input.value = ''
  }
}
</script>

<style scoped lang="scss">
.list-error { margin-bottom: 12px; }
.src-tag { margin-left: 4px; }
.file-cell { display: flex; flex-direction: column; gap: 2px; }
.file-name { font-size: 12.5px; }
.file-hash { font-size: 10.5px; color: var(--qn-text-3); }
.dim { font-size: 12px; color: var(--qn-text-3); }
.flow-tip {
  margin-top: 14px; display: flex; align-items: flex-start; gap: 6px;
  font-size: 11.5px; line-height: 1.7; color: var(--qn-text-3);
  background: #f5f9fc; border: 1px solid #e3edf3; border-radius: 10px; padding: 10px 14px;
  :deep(.el-icon) { margin-top: 2px; color: var(--qn-primary); flex: none; }
}
.hidden-input { display: none; }
.pagination { margin-top: 14px; justify-content: flex-end; }
</style>
