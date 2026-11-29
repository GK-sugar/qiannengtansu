<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">出海数据包</div>
      <div class="sub">调用后端 CBAM 数据包服务生成文件与哈希链存证，仅展示接口实际返回的结果</div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>CBAM 数据包生成</h3>
      </div>
      <div class="gen-row">
        <el-form inline>
          <el-form-item label="核算期">
            <el-input v-model="period" style="width: 160px" placeholder="如 2026-10" />
          </el-form-item>
          <el-form-item label="标准">
            <el-tag type="info" round>CBAM</el-tag>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="genLoading" @click="onGenerate">生成数据包</el-button>
          </el-form-item>
        </el-form>
      </div>

      <el-alert type="info" show-icon :closable="false" class="tip-alert"
        title="数据包由后端服务拼装并写入 sys_file 与哈希链；文件路径、区块号和存证哈希均来自接口，前端不本地生成。" />

      <el-alert v-if="genError" type="error" show-icon :closable="false" :title="genError" class="list-error" />
      <el-table :data="preview" size="small" border class="mt16" empty-text="尚未生成数据包">
        <el-table-column prop="module" label="结果字段" min-width="200" />
        <el-table-column prop="value" label="取值" min-width="260" />
        <el-table-column prop="source" label="数据来源" min-width="180" />
      </el-table>
      <div v-if="generated?.file" class="download-row">
        <el-button type="primary" plain @click="downloadGenerated">下载后端文件</el-button>
      </div>
    </div>

    <div class="page-card history-card">
      <div class="page-card-title">
        <h3>历史数据包</h3>
        <el-button size="small" @click="loadPackages">刷新</el-button>
      </div>
      <el-alert v-if="historyError" type="error" show-icon :closable="false" :title="historyError" class="list-error" />
      <el-table :data="history" size="small" empty-text="暂无历史数据包">
        <el-table-column prop="no" label="数据包编号" min-width="180" />
        <el-table-column prop="period" label="核算期" width="110" />
        <el-table-column prop="rows" label="行数" width="90" align="right" />
        <el-table-column prop="size" label="大小" width="100" />
        <el-table-column prop="status" label="状态" width="110" />
        <el-table-column prop="hash" label="存证哈希" min-width="180">
          <template #default="{ row }"><span class="mono">{{ row.hash || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="120">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :disabled="!row.file" @click="onDownload(row)">下载</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import { downloadFileById } from '@/utils/file'

interface GeneratedPackage {
  fileId?: number
  file?: string
  name?: string
  rows?: number
  blockSeq?: number | string
  hash?: string
  sha256?: string
  [key: string]: unknown
}
interface PackageRow {
  no?: string
  name?: string
  period?: string
  rows?: number
  size?: string
  status?: string
  hash?: string
  sha256?: string
  file?: string
  fileId?: number
  [key: string]: unknown
}

const period = ref('')
const genLoading = ref(false)
const genError = ref('')
const generated = ref<GeneratedPackage | null>(null)
const history = ref<PackageRow[]>([])
const historyError = ref('')

const preview = computed(() => {
  const data = generated.value
  if (!data) return []
  return [
    { module: '文件', value: data.name || data.file || '—', source: '后端数据包服务' },
    { module: '存证区块号', value: data.blockSeq ?? '—', source: '后端哈希链服务' },
    { module: '存证哈希', value: data.sha256 || data.hash || '—', source: '后端哈希链服务' }
  ]
})

async function loadPackages() {
  historyError.value = ''
  try {
    const response: any = await request.get('/v1/enterprise/package/list')
    history.value = Array.isArray(response?.data) ? response.data : []
  } catch (error: any) {
    history.value = []
    historyError.value = '历史数据包加载失败：' + (error?.message || '请稍后重试')
  }
}

async function onGenerate() {
  if (!period.value.trim()) {
    ElMessage.warning('请输入核算期')
    return
  }
  genLoading.value = true
  genError.value = ''
  generated.value = null
  try {
    const response: any = await request.post('/v1/enterprise/package/export', {
      period: period.value.trim(),
      standard: 'CBAM'
    })
    generated.value = response?.data ?? null
    if (!generated.value || (!generated.value.fileId && !generated.value.file && !generated.value.hash && !generated.value.sha256)) {
      genError.value = '后端未返回有效数据包结果'
      return
    }
    if (generated.value.fileId) {
      await downloadFileById(generated.value.fileId, generated.value.name)
    }
    ElMessage.success('数据包已由后端生成并落库')
    await loadPackages()
  } catch (error: any) {
    genError.value = '数据包生成失败：' + (error?.message || '请稍后重试')
  } finally {
    genLoading.value = false
  }
}

function downloadGenerated() {
  if (!generated.value) return
  if (generated.value.fileId) {
    downloadFileById(generated.value.fileId, generated.value.name)
      .then(() => ElMessage.success('数据包已下载'))
      .catch(() => ElMessage.error('数据包下载失败，请确认登录状态'))
    return
  }
  if (generated.value.file) window.open(generated.value.file, '_blank', 'noopener,noreferrer')
}

function onDownload(row: PackageRow) {
  if (row.fileId) {
    downloadFileById(row.fileId, row.name || row.no)
      .then(() => ElMessage.success('数据包已下载'))
      .catch(() => ElMessage.error('数据包下载失败，请确认登录状态'))
    return
  }
  if (row.file) {
    window.open(row.file, '_blank', 'noopener,noreferrer')
    return
  }
  ElMessage.info('后端未提供该数据包的文件地址')
}

onMounted(loadPackages)
</script>

<style scoped lang="scss">
.gen-row { margin-bottom: 8px; }
.mt16 { margin-top: 16px; }
.tip-alert { margin-bottom: 4px; }
.list-error { margin: 10px 0; }
.download-row { margin-top: 14px; }
.history-card { margin-top: 16px; }
.mono { font-family: monospace; font-size: 12px; word-break: break-all; }
</style>
