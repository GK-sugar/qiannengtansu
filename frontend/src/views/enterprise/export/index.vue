<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('出海数据包', 'Export Data Package') }}</div>
      <div class="sub">{{ t('调用后端 CBAM 数据包服务生成文件与哈希链存证，仅展示接口实际返回的结果', 'CBAM data package service from backend with hash chain notarization; displays only real API responses') }}</div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('CBAM 数据包生成', 'CBAM Package Generation') }}</h3>
      </div>
      <div class="gen-row">
        <el-form inline>
          <el-form-item :label="t('核算期', 'Period')">
            <el-input v-model="period" style="width: 160px" :placeholder="t('如 2026-10', 'e.g. 2026-10')" />
          </el-form-item>
          <el-form-item :label="t('标准', 'Standard')">
            <el-tag type="info" round>CBAM</el-tag>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="genLoading" @click="onGenerate">{{ t('生成数据包', 'Generate Package') }}</el-button>
          </el-form-item>
        </el-form>
      </div>

      <el-alert type="info" show-icon :closable="false" class="tip-alert"
        :title="t('数据包由后端服务拼装并写入 sys_file 与哈希链；文件路径、区块号和存证哈希均来自接口，前端不本地生成。', 'Backend assembles package to sys_file and hash chain; frontend does not generate locally')" />

      <el-alert v-if="genError" type="error" show-icon :closable="false" :title="genError" class="list-error" />
      <el-table :data="preview" size="small" border class="mt16" :empty-text="t('尚未生成数据包', 'Not generated yet')">
        <el-table-column prop="module" :label="t('结果字段', 'Field')" min-width="200" />
        <el-table-column prop="value" :label="t('取值', 'Value')" min-width="260" />
        <el-table-column prop="source" :label="t('数据来源', 'Source')" min-width="180" />
      </el-table>
      <div v-if="generated?.file" class="download-row">
        <el-button type="primary" plain @click="downloadGenerated">{{ t('下载后端文件', 'Download Backend File') }}</el-button>
      </div>
    </div>

    <div class="page-card history-card">
      <div class="page-card-title">
        <h3>{{ t('历史数据包', 'History') }}</h3>
        <el-button size="small" @click="loadPackages">{{ t('刷新', 'Refresh') }}</el-button>
      </div>
      <el-alert v-if="historyError" type="error" show-icon :closable="false" :title="historyError" class="list-error" />
      <el-table :data="history" size="small" :empty-text="t('暂无历史数据包', 'No history')">
        <el-table-column prop="no" :label="t('数据包编号', 'No.')" min-width="180" />
        <el-table-column prop="period" :label="t('核算期', 'Period')" width="110" />
        <el-table-column prop="rows" :label="t('行数', 'Rows')" width="90" align="right" />
        <el-table-column prop="size" :label="t('大小', 'Size')" width="100" />
        <el-table-column prop="status" :label="t('状态', 'Status')" width="110" />
        <el-table-column prop="hash" :label="t('存证哈希', 'Notarization Hash')" min-width="180">
          <template #default="{ row }"><span class="mono">{{ row.hash || '—' }}</span></template>
        </el-table-column>
        <el-table-column :label="t('操作', 'Action')" width="120">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :disabled="!row.fileId && !row.file" @click="onDownload(row)">{{ t('下载', 'Download') }}</el-button>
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
import { t } from '@/utils/i18n'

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
    { module: t('文件', 'File'), value: data.name || data.file || '—', source: t('后端数据包服务', 'Backend Package Service') },
    { module: t('存证区块号', 'Block No.'), value: data.blockSeq ?? '—', source: t('后端哈希链服务', 'Backend Hash Chain') },
    { module: t('存证哈希', 'Notarization Hash'), value: data.sha256 || data.hash || '—', source: t('后端哈希链服务', 'Backend Hash Chain') }
  ]
})

async function loadPackages() {
  historyError.value = ''
  try {
    const response: any = await request.get('/v1/enterprise/package/list')
    history.value = Array.isArray(response?.data) ? response.data : []
  } catch (error: any) {
    history.value = []
    historyError.value = t('历史数据包加载失败：', 'Failed to load history: ') + (error?.message || t('请稍后重试', 'Please try again later'))
  }
}

async function onGenerate() {
  if (!period.value.trim()) {
    ElMessage.warning(t('请输入核算期', 'Enter period'))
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
      genError.value = t('后端未返回有效数据包结果', 'Backend did not return valid result')
      return
    }
    if (generated.value.fileId) {
      await downloadFileById(generated.value.fileId, generated.value.name)
    }
    ElMessage.success(t('数据包已由后端生成并落库', 'Package generated and saved by backend'))
    await loadPackages()
  } catch (error: any) {
    genError.value = t('数据包生成失败：', 'Generation failed: ') + (error?.message || t('请稍后重试', 'Please try again later'))
  } finally {
    genLoading.value = false
  }
}

function downloadGenerated() {
  if (!generated.value) return
  if (generated.value.fileId) {
    downloadFileById(generated.value.fileId, generated.value.name)
      .then(() => ElMessage.success(t('数据包已下载', 'Package downloaded')))
      .catch(() => ElMessage.error(t('数据包下载失败，请确认登录状态', 'Download failed, check login')))
    return
  }
  if (generated.value.file) window.open(generated.value.file, '_blank', 'noopener,noreferrer')
}

function onDownload(row: PackageRow) {
  if (row.fileId) {
    downloadFileById(row.fileId, row.name || row.no)
      .then(() => ElMessage.success(t('数据包已下载', 'Package downloaded')))
      .catch(() => ElMessage.error(t('数据包下载失败，请确认登录状态', 'Download failed, check login')))
    return
  }
  if (row.file) {
    window.open(row.file, '_blank', 'noopener,noreferrer')
    return
  }
  ElMessage.info(t('后端未提供该数据包的文件地址', 'Backend did not provide file URL'))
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
