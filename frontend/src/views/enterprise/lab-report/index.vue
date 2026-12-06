<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('化验单识别', 'Lab Report OCR') }}</div>
      <div class="sub">{{ t('上传化验单照片，由后端多模态视觉模型提取结构化字段，人工核对后确认入库', 'Upload photos; backend multimodal model extracts structured fields for review and save') }}</div>
    </div>

    <div class="lab-grid">
      <!-- 上传区 -->
      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('化验单上传', 'Upload') }}</h3></div>
        <el-upload drag multiple :auto-upload="false" list-type="picture"
                   v-model:file-list="fileList" accept="image/*" :limit="3"
                   :on-change="onFileChange">
          <el-icon class="el-icon--upload"><UploadFilled /></el-icon>
          <div class="el-upload__text">{{ t('拖拽照片到此处，或 ', 'Drag photos here, or ') }}<em>{{ t('点击上传', 'click to upload') }}</em></div>
          <template #tip>
            <div class="el-upload__tip">{{ t('支持化验单 / 检测报告清晰照片，单张不超过 10MB；识别结果仅来自后端接口', 'Clear photos only, max 10MB each. Results from backend API only') }}</div>
          </template>
        </el-upload>

        <div class="recognize-bar">
          <el-button type="primary" :loading="recognizing" :disabled="!fileList.length" @click="onRecognize">
            <el-icon><MagicStick /></el-icon>&nbsp;AI {{ t('识别', 'Recognize') }}
          </el-button>
          <el-tag round size="small" type="info">{{ t('后端多模态识别', 'Backend Multimodal OCR') }}</el-tag>
        </div>
      </div>

      <!-- 识别结果 -->
      <div class="page-card">
        <div class="page-card-title">
          <h3>{{ t('结构化字段', 'Structured Fields') }}</h3>
          <el-button v-if="result" size="small" type="primary" plain :loading="confirming" :disabled="!!confirmResp" @click="onConfirm">{{ t('确认入库', 'Confirm & Save') }}</el-button>
        </div>

        <template v-if="!result">
          <EmptyState type="default"
            :title="recognizeError ? t('识别失败', 'Recognition Failed') : t('等待识别', 'Waiting')"
            :desc="recognizeError || t('上传化验单后点击「AI 识别」，结构化字段将展示在这里', 'Upload and click AI Recognize to see fields here')" />
        </template>
        <template v-else>
          <el-form label-width="132px" label-position="left" size="default">
            <el-form-item :label="t('煤种', 'Coal Type')"> <el-input v-model="result.coalType" /> </el-form-item>
            <el-form-item :label="t('灰分 Aad', 'Ash Aad')"> <el-input v-model="result.ash"><template #append>%</template></el-input> </el-form-item>
            <el-form-item :label="t('全硫 St,d', 'Total Sulfur St,d')"> <el-input v-model="result.sulfur"><template #append>%</template></el-input> </el-form-item>
            <el-form-item :label="t('低位发热量 Qnet,ar', 'Lower Heating Value Qnet,ar')"> <el-input v-model="result.ncv"><template #append>GJ/t</template></el-input> </el-form-item>
            <el-form-item :label="t('水分 Mt', 'Moisture Mt')"> <el-input v-model="result.moisture"><template #append>%</template></el-input> </el-form-item>
            <el-form-item :label="t('挥发分 Vdaf', 'Volatile Vdaf')"> <el-input v-model="result.volatile"><template #append>%</template></el-input> </el-form-item>
            <el-form-item :label="t('报告编号', 'Report No.')"> <el-input v-model="result.reportNo" /> </el-form-item>
          </el-form>

          <div v-if="result.confidence != null" class="confidence">
            <div class="confidence-label">
              <span>{{ t('整体识别置信度', 'Overall Confidence') }}</span>
              <span>{{ formatConfidence(result.confidence) }}%</span>
            </div>
            <el-progress :percentage="formatConfidence(result.confidence)" :stroke-width="8" />
          </div>

          <!-- FR-09 煤质合规面板 -->
          <el-divider />
          <div v-if="confirmResp" class="coal-panel" :class="confirmResp.compliance?.status === 'PASS' ? 'pass' : 'fail'">
            <div class="coal-head">
              <span class="coal-title">FR-09 {{ t('煤质合规校验', 'Coal Quality Compliance') }}</span>
              <el-tag :type="confirmResp.compliance?.status === 'PASS' ? 'success' : 'danger'" effect="dark" round>
                {{ confirmResp.compliance?.status === 'PASS' ? t('合规通过', 'Passed') : t('不通过', 'Failed') }}
              </el-tag>
            </div>
            <el-table v-if="confirmResp.compliance" :data="coalRows" size="small" border>
              <el-table-column prop="label" :label="t('指标', 'Metric')" width="110" />
              <el-table-column prop="actual" :label="t('实测值', 'Actual')" width="110" align="right">
                <template #default="{ row }"><span :class="{ warn: !row.pass }">{{ row.actual }}</span></template>
              </el-table-column>
              <el-table-column prop="rule" :label="t('阈值', 'Threshold')" width="160" />
              <el-table-column prop="dev" :label="t('结论说明', 'Notes')" />
            </el-table>
            <div v-if="!confirmResp.compliance" class="coal-hint">
              <el-alert type="warning" :closable="false" show-icon
                :title="t('当前数据库 sys_dict_item 未配置 COAL_NCV_MIN / COAL_ASH_MAX 等阈值字典项，请管理员在「系统监控 → 数据字典」配置后刷新页面生效', 'Threshold dicts not configured; please set up COAL_NCV_MIN / COAL_ASH_MAX etc. first')" />
            </div>
            <div v-if="confirmResp.compliance?.status === 'FAIL'" class="coal-alert">
              <el-alert type="error" :closable="false" show-icon
                :title="t('已自动写入 gov_anomaly_alert（FR-09 煤质异常告警），省厅监管端可实时监测', 'Anomaly written to gov_anomaly_alert for real-time monitoring')" />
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
import { t } from '@/utils/i18n'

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
    ncv: t('低位发热量', 'NCV'),
    ash: t('灰分', 'Ash'),
    sulfur: t('硫分', 'Sulfur'),
    moisture: t('水分', 'Moisture')
  }
  const unitMap: Record<string, string> = { ncv: 'GJ/t', ash: '%', sulfur: '%', moisture: '%' }
  return ['ncv', 'ash', 'sulfur', 'moisture'].map((k) => ({
    label: labelMap[k],
    actual: c.actuals?.[k] != null ? `${c.actuals[k]} ${unitMap[k]}` : t('未检测', 'N/A'),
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
    ElMessage.warning(t('请先上传化验单照片', 'Upload a photo first'))
    return
  }
  if (file.size > 10 * 1024 * 1024) {
    ElMessage.warning(t('单张化验单照片不能超过 10MB', 'Photo must not exceed 10MB'))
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
      throw new Error(t('后端未返回识别结果，请稍后重试', 'Backend returned no result'))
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
      throw new Error(t('后端未识别到有效字段，请更换清晰照片后重试', 'No valid fields detected. Try a clearer photo'))
    }
    result.value = next
    ElMessage.success(t('识别完成，请人工核对后确认入库', 'Done. Please review and confirm'))
  } catch (error: any) {
    result.value = null
    recognizeError.value = t('识别失败：', 'Recognition failed: ') + (error?.message || t('请稍后重试', 'Please try again later'))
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
  if (!result.value || confirming.value) return
  confirming.value = true
  confirmResp.value = null
  try {
    const response: any = await request.post('/v1/enterprise/lab-report/confirm', {
      reportNo: result.value.reportNo,
      fields: result.value
    })
    if (!response?.data?.confirmed) throw new Error(t('后端未确认入库结果', 'Backend did not confirm save'))
    confirmResp.value = response.data
    const pass = response.data.compliance?.status === 'PASS'
    const coalTip = response.data.compliance ? t('，煤质校验', ', coal quality ') + (pass ? t('通过', 'passed') : t('未通过', 'failed')) : ''
    ElMessage.success(t('字段已确认入库', 'Fields saved') + (response.data.syncedToActivity ? t('，低位发热量已同步当月原煤活动数据', ', NCV synced to monthly activity data') : '') + coalTip)
  } catch (error: any) {
    ElMessage.error(t('确认入库失败：', 'Confirm failed: ') + (error?.message || t('请稍后重试', 'Please try again later')))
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
