<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">化验单识别</div>
      <div class="sub">上传化验单照片，由后端多模态视觉模型提取结构化字段，人工核对后确认入库</div>
    </div>

    <div class="lab-grid">
      <!-- 上传区 -->
      <div class="page-card">
        <div class="page-card-title"><h3>化验单上传</h3></div>
        <el-upload drag multiple :auto-upload="false" list-type="picture"
                   v-model:file-list="fileList" accept="image/*" :limit="3"
                   :on-change="onFileChange">
          <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
          <div class="el-upload__text">拖拽照片到此处，或 <em>点击上传</em></div>
          <template #tip>
            <div class="el-upload__tip">支持化验单 / 检测报告清晰照片，单张不超过 10MB；识别结果仅来自后端接口</div>
          </template>
        </el-upload>

        <div class="recognize-bar">
          <el-button type="primary" :loading="recognizing" :disabled="!fileList.length" @click="onRecognize">
            <el-icon><MagicStick /></el-icon>&nbsp;AI 识别
          </el-button>
          <el-tag round size="small" type="info">后端多模态识别</el-tag>
        </div>
      </div>

      <!-- 识别结果 -->
      <div class="page-card">
        <div class="page-card-title">
          <h3>结构化字段</h3>
          <el-button v-if="result" size="small" type="primary" plain :loading="confirming" @click="onConfirm">确认入库</el-button>
        </div>

        <template v-if="!result">
          <EmptyState type="default"
            :title="recognizeError ? '识别失败' : '等待识别'"
            :desc="recognizeError || '上传化验单后点击「AI 识别」，结构化字段将展示在这里'" />
        </template>
        <template v-else>
          <el-form label-width="132px" label-position="left" size="default">
            <el-form-item label="煤种"> <el-input v-model="result.coalType" /> </el-form-item>
            <el-form-item label="灰分 Aad"> <el-input v-model="result.ash"><template #append>%</template></el-input> </el-form-item>
            <el-form-item label="全硫 St,d"> <el-input v-model="result.sulfur"><template #append>%</template></el-input> </el-form-item>
            <el-form-item label="低位发热量 Qnet,ar"> <el-input v-model="result.ncv"><template #append>GJ/t</template></el-input> </el-form-item>
            <el-form-item label="水分 Mt"> <el-input v-model="result.moisture"><template #append>%</template></el-input> </el-form-item>
            <el-form-item label="挥发分 Vdaf"> <el-input v-model="result.volatile"><template #append>%</template></el-input> </el-form-item>
            <el-form-item label="报告编号"> <el-input v-model="result.reportNo" /> </el-form-item>
          </el-form>

          <div v-if="result.confidence != null" class="confidence">
            <div class="confidence-label">
              <span>整体识别置信度</span>
              <span>{{ formatConfidence(result.confidence) }}%</span>
            </div>
            <el-progress :percentage="formatConfidence(result.confidence)" :stroke-width="8" />
          </div>

          <!-- FR-09 煤质合规面板：确认入库后自动显示 -->
          <el-divider />
          <div v-if="confirmResp" class="coal-panel" :class="confirmResp.compliance?.status === 'PASS' ? 'pass' : 'fail'">
            <div class="coal-head">
              <span class="coal-title">FR-09 煤质合规校验</span>
              <el-tag :type="confirmResp.compliance?.status === 'PASS' ? 'success' : 'danger'" effect="dark" round>
                {{ confirmResp.compliance?.status === 'PASS' ? '合规通过' : '不通过' }}
              </el-tag>
            </div>
            <el-table v-if="confirmResp.compliance" :data="coalRows" size="small" border>
              <el-table-column prop="label" label="指标" width="110" />
              <el-table-column prop="actual" label="实测值" width="110" align="right">
                <template #default="{ row }"><span :class="{ warn: !row.pass }">{{ row.actual }}</span></template>
              </el-table-column>
              <el-table-column prop="rule" label="阈值" width="160" />
              <el-table-column prop="dev" label="结论说明" />
            </el-table>
            <div v-if="!confirmResp.compliance" class="coal-hint">
              <el-alert type="warning" :closable="false" show-icon
                title="当前数据库 sys_dict_item 未配置 COAL_NCV_MIN / COAL_ASH_MAX 等阈值字典项，请管理员在「系统监控 → 数据字典」配置后刷新页面生效" />
            </div>
            <div v-if="confirmResp.compliance?.status === 'FAIL'" class="coal-alert">
              <el-alert type="error" :closable="false" show-icon
                title="已自动写入 gov_anomaly_alert（FR-09 煤质异常告警），省厅监管端可实时监测" />
            </div>
          </div>
        </template>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { ElMessage } from 'element-plus'
import type { UploadUserFile } from 'element-plus'
import request from '@/utils/request'
import EmptyState from '@/components/EmptyState.vue'

interface LabResult {
  coalType: string
  ash: string
  sulfur: string
  ncv: string
  moisture: string
  volatile: string
  reportNo: string
  confidence: number | null
}

const fileList = ref<UploadUserFile[]>([])
const recognizing = ref(false)
const confirming = ref(false)
const recognizeError = ref('')
const result = ref<LabResult | null>(null)
const confirmResp = ref<any>(null)

const coalRows = computed(() => {
  const c = confirmResp.value?.compliance
  if (!c) return []
  const labelMap: Record<string, string> = {
    ncv: '低位发热量',
    ash: '灰分',
    sulfur: '硫分',
    moisture: '水分'
  }
  const unitMap: Record<string, string> = { ncv: 'GJ/t', ash: '%', sulfur: '%', moisture: '%' }
  return ['ncv', 'ash', 'sulfur', 'moisture'].map((k) => ({
    label: labelMap[k],
    actual: c.actuals?.[k] != null ? `${c.actuals[k]} ${unitMap[k]}` : '未检测',
    rule: c.rules?.[k] || '',
    dev: c.deviations?.[k] || '',
    pass: c.passMap?.[k] ?? false
  }))
})

function onFileChange() {
  result.value = null
  confirmResp.value = null
  recognizeError.value = ''
}

function formatConfidence(value: number): number {
  const percentage = value <= 1 ? value * 100 : value
  return Math.round(Math.max(0, Math.min(100, percentage)))
}

async function onRecognize() {
  const file = fileList.value[0]?.raw
  if (!file) {
    ElMessage.warning('请先上传化验单照片')
    return
  }
  if (file.size > 10 * 1024 * 1024) {
    ElMessage.warning('单张化验单照片不能超过 10MB')
    return
  }

  recognizing.value = true
  recognizeError.value = ''
  result.value = null
  confirmResp.value = null
  try {
    const image = await file2dataUrl(file)
    const response: any = await request.post('/v1/enterprise/lab-report/recognize', { image })
    const data = response?.data ?? response
    if (!data) {
      throw new Error('后端未返回识别结果，请稍后重试')
    }

    const confidence = data.confidence == null ? null : Number(data.confidence)
    const next: LabResult = {
      coalType: String(data.coalName ?? ''),
      ash: String(data.ash ?? ''),
      sulfur: String(data.sulfur ?? ''),
      ncv: String(data.ncv ?? ''),
      moisture: String(data.moisture ?? ''),
      volatile: String(data.volatile ?? ''),
      reportNo: String(data.reportNo ?? ''),
      confidence: confidence != null && Number.isFinite(confidence) ? confidence : null
    }
    if (!next.coalType && !next.ash && !next.sulfur && !next.ncv && !next.moisture && !next.volatile && !next.reportNo) {
      throw new Error('后端未识别到有效字段，请更换清晰照片后重试')
    }
    result.value = next
    ElMessage.success('识别完成，请人工核对后确认入库')
  } catch (error: any) {
    result.value = null
    recognizeError.value = '识别失败：' + (error?.message || '请稍后重试')
    ElMessage.error(recognizeError.value)
  } finally {
    recognizing.value = false
  }
}

function file2dataUrl(file: File): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(reader.result as string)
    reader.onerror = reject
    reader.readAsDataURL(file)
  })
}

async function onConfirm() {
  if (!result.value) return
  confirming.value = true
  confirmResp.value = null
  try {
    const response: any = await request.post('/v1/enterprise/lab-report/confirm', {
      reportNo: result.value.reportNo,
      fields: result.value
    })
    if (!response?.data?.confirmed) throw new Error('后端未确认入库结果')
    confirmResp.value = response.data
    const pass = response.data.compliance?.status === 'PASS'
    const coalTip = response.data.compliance ? `，煤质校验${pass ? '通过' : '未通过'}` : ''
    ElMessage.success('字段已确认入库' + (response.data.syncedToActivity ? '，低位发热量已同步当月原煤活动数据' : '') + coalTip)
  } catch (error: any) {
    ElMessage.error('确认入库失败：' + (error?.message || '请稍后重试'))
  } finally {
    confirming.value = false
  }
}
</script>

<style scoped lang="scss">
.lab-grid { display: grid; grid-template-columns: 5fr 6fr; gap: 16px; align-items: start; }
:deep(.el-upload) { width: 100%; }
:deep(.el-upload-dragger) { width: 100%; padding: 36px 20px; }
:deep(.el-upload__tip) { margin-top: 10px; line-height: 1.6; }
:deep(.el-upload-list) { margin-top: 12px; }
.recognize-bar { margin-top: 18px; display: flex; align-items: center; gap: 14px; }
.confidence { margin-top: 20px; }
.confidence-label { display: flex; justify-content: space-between; margin-bottom: 8px; font-size: 12px; color: var(--qn-text-2); }
.coal-panel { margin-top: 4px; padding: 14px; border-radius: 10px; border: 1px solid transparent;
  &.pass { background: #f0fbf5; border-color: #b9ebd2; }
  &.fail { background: #fff1f0; border-color: #ffccc7; }
}
.coal-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 10px; }
.coal-title { font-size: 13.5px; font-weight: 600; }
.coal-hint, .coal-alert { margin-top: 10px; }
.warn { color: #cf1322; font-weight: 600; }
@media (max-width: 1100px) { .lab-grid { grid-template-columns: 1fr; } }
</style>
