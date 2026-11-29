<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">审批意见书回传</div>
      <div class="sub">下载初审意见书 → 打印后加盖实体公章并签字 → 扫描为 PDF 上传回传；回传文件落库并做 SHA-256 哈希存证，刷新不丢失</div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>待处理审批意见书</h3>
        <el-tag size="small" round type="warning">{{ pendingCount }} 份待回传</el-tag>
        <el-tag v-if="dataSource === 'DB'" size="small" round type="success" class="src-tag">数据来自 gov_approval_letter</el-tag>
      </div>
      <el-table :data="docs" size="small" v-loading="loading">
        <el-table-column prop="no" label="意见书编号" width="160" />
        <el-table-column prop="company" label="企业" min-width="180" />
        <el-table-column prop="period" label="核算期" width="90" />
        <el-table-column prop="reviewer" label="初审人" width="100" />
        <el-table-column prop="time" label="初审时间" width="130" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.returned ? 'success' : 'warning'" round>{{ row.returned ? '已回传' : '待回传' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="盖章文件" min-width="200">
          <template #default="{ row }">
            <div v-if="row.fileName" class="file-cell">
              <el-link type="primary" :underline="false" class="file-name" @click="downloadStamped(row)">
                {{ row.fileName }}
              </el-link>
              <span v-if="row.fileHash" class="file-hash mono">#{{ row.fileHash }}</span>
            </div>
            <span v-else class="dim">尚未上传</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="150">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :icon="Download" @click="downloadDoc(row)">下载</el-button>
            <el-button link type="success" size="small" :icon="Upload" @click="openUpload(row)">上传</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="flow-tip">
        <el-icon><InfoFilled /></el-icon>
        下载后请在打印窗口选择「另存为 PDF」，完成纸质盖章扫描后再上传；上传文件由后端存入 sys_file，SHA-256 写入哈希链（F10）并回写意见书记录，点击文件名可下载盖章件。
      </div>
      <input ref="fileInput" type="file" accept=".pdf,application/pdf" class="hidden-input" @change="onFilePicked" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Download, InfoFilled, Upload } from '@element-plus/icons-vue'
import { sha256Hex } from '@/utils/hash'
import request from '@/utils/request'
import { downloadFileById } from '@/utils/file'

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

const demoDocs: Doc[] = [
  { no: 'QN-YJ-2026-118', company: '贵州黔能矿业有限责任公司', period: '2026-10', reviewer: '李处长', time: '2026-11-26 10:12', returned: false },
  { no: 'QN-YJ-2026-116', company: '贵州振华新材料股份有限公司', period: '2026-10', reviewer: '张副处', time: '2026-11-25 16:40', returned: false },
  { no: 'QN-YJ-2026-113', company: '贵州西南水泥有限公司', period: '2026-10', reviewer: '李处长', time: '2026-11-24 09:31', returned: true, fileName: 'QN-YJ-2026-113-盖章扫描件.pdf', fileHash: '8c1f3a72d9e04b65' }
]

const docs = ref<Doc[]>([...demoDocs])
const dataSource = ref<'DB' | 'DEMO'>('DEMO')
const loading = ref(false)
const uploading = ref(false)
const pendingCount = computed(() => docs.value.filter((d) => !d.returned).length)
const fileInput = ref<HTMLInputElement>()
const uploadRow = ref<Doc | null>(null)

async function loadDocs() {
  loading.value = true
  try {
    const r: any = await request.get('/v1/gov/seal/letters')
    if (r?.code === 0 && Array.isArray(r.data) && r.data.length) {
      docs.value = r.data.map((x: any) => ({
        id: Number(x.id),
        no: x.no,
        company: x.company || '-',
        period: x.period || '-',
        reviewer: x.reviewer || '-',
        time: String(x.time || '').slice(0, 16),
        returned: !!x.returned,
        fileName: x.fileName || undefined,
        fileHash: x.hash ? String(x.hash).slice(0, 16) : undefined,
        fileId: x.fileId ? Number(x.fileId) : undefined
      }))
      dataSource.value = 'DB'
    }
  } catch { /* 接口不可用时保留演示数据 */ } finally {
    loading.value = false
  }
}
onMounted(loadDocs)

function esc(s: string) {
  return s.replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c] || c))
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
      const r: any = await request.get(`/v1/gov/seal/letters/${row.id}/document`)
      if (r?.code === 0 && r.data?.html) return r.data.html
    } catch { /* 降级前端渲染 */ }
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
      ElMessage.info('请在打印窗口选择「另存为 PDF」，打印盖章后再上传扫描件')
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
  const a = document.createElement('a')
  a.href = url
  a.download = `${row.no}-意见书.html`
  a.click()
  setTimeout(() => URL.revokeObjectURL(url), 2000)
  ElMessage.warning('打印窗口不可用，已下载意见书文件；打开后可用浏览器「另存为 PDF」')
}

function downloadStamped(row: Doc) {
  if (!row.fileId) {
    ElMessage.info('该演示记录没有落盘盖章件；真实回传上传后可在此下载 PDF')
    return
  }
  downloadFileById(row.fileId, row.fileName || `${row.no}-盖章件.pdf`)
    .then(() => ElMessage.success('盖章扫描件已下载'))
    .catch(() => ElMessage.error('盖章件下载失败，请确认登录状态'))
}

function openUpload(row: Doc) {
  uploadRow.value = row
  fileInput.value?.click()
}

async function onFilePicked(e: Event) {
  const input = e.target as HTMLInputElement
  const file = input.files?.[0]
  const row = uploadRow.value
  if (!file || !row) return
  if (!(file.type === 'application/pdf' || file.name.toLowerCase().endsWith('.pdf'))) {
    ElMessage.warning('请上传盖章后的 PDF 文件')
    input.value = ''
    return
  }
  if (row.id) {
    uploading.value = true
    try {
      const fd = new FormData()
      fd.append('file', file, file.name)
      const r: any = await request.post(`/v1/gov/seal/letters/${row.id}/return`, fd)
      if (r?.code === 0 && r.data?.fileId) {
        row.returned = true
        row.fileName = r.data.fileName
        row.fileHash = String(r.data.sha256).slice(0, 16)
        row.fileId = Number(r.data.fileId)
        ElMessage.success(`盖章件已回传落库（区块 #${r.data.blockSeq} · SHA-256 ${row.fileHash}…），刷新后仍可下载`)
      }
    } catch { /* 拦截器已提示 */ } finally {
      uploading.value = false
      uploadRow.value = null
      input.value = ''
    }
    return
  }
  row.fileName = file.name
  row.fileHash = (await sha256Hex(file.name + '|' + file.size + '|' + file.lastModified)).slice(0, 16)
  row.returned = true
  ElMessage.warning('当前为演示数据（无意见书 ID），文件未落库；接后端后上传将写入 sys_file 与哈希链')
  uploadRow.value = null
  input.value = ''
}
</script>

<style scoped lang="scss">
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
</style>
