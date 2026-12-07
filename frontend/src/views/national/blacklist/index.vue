<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('黑名单通报系统', 'Blacklist Notification System') }}</div>
      <div class="sub">{{ t('涉嫌数据造假、违规核算的企业纳入全国黑名单；名单与处置状态均来自后端接口', 'Enterprises suspected of data fraud or irregular accounting are added to the national blacklist. List and disposal status come from backend APIs.') }}</div>
      <div class="banner-actions">
        <el-button type="danger" :icon="Plus" @click="openAdd">{{ t('新增通报', 'Add Notification') }}</el-button>
        <el-button :icon="Refresh" :loading="loading" @click="load">{{ t('刷新名单', 'Refresh List') }}</el-button>
      </div>
    </div>

    <div class="stat-grid">
      <StatCard :label="t('已冻结企业', 'Frozen Enterprises')" :value="stat.frozen" icon="Lock" tint="#ff5f56" :suffix="t(' 家', ' orgs')" :extra="t('当前名单', 'Current List')" :animated="false" />
      <StatCard :label="t('观察期企业', 'Enterprises Under Observation')" :value="stat.observing" icon="View" tint="#ffb020" :suffix="t(' 家', ' orgs')" :extra="t('限期整改跟踪', 'Rectification Tracking')" :animated="false" />
      <StatCard :label="t('已通报', 'Notified')" :value="stat.notified" icon="BellFilled" tint="#00d1ff" :suffix="t(' 家', ' orgs')" :extra="t('当前名单', 'Current List')" :animated="false" />
    </div>

    <div class="page-card">
      <el-table :data="list" size="small" v-loading="loading" :empty-text="t('暂无黑名单通报记录', 'No blacklist notification records')">
        <el-table-column :label="t('违规企业', 'Violating Enterprise')" min-width="190">
          <template #default="{ row }">
            <div class="ent-cell">
              <el-avatar :size="28" class="ent-avatar">{{ row.entName?.slice(0, 1) || '?' }}</el-avatar>
              <div>
                <div class="ent-name">{{ row.entName || '—' }}</div>
                <div class="dim mono">{{ row.evidenceNo || t('暂无证据编号', 'No Evidence No.') }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="reason" :label="t('违规事项', 'Violation Details')" min-width="250" show-overflow-tooltip />
        <el-table-column :label="t('严重级别', 'Severity')" width="110">
          <template #default="{ row }">
            <el-tag :type="row.severity === 'HIGH' ? 'danger' : 'warning'" size="small" round effect="dark">{{ row.severity === 'HIGH' ? t('重大违规', 'Major Violation') : t('一般违规', 'Minor Violation') }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('处置状态', 'Disposal Status')" width="120">
          <template #default="{ row }"><el-tag :type="statusType(row.penaltyStatus)" size="small" round>{{ statusText(row.penaltyStatus) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="source" :label="t('证据来源', 'Evidence Source')" width="110"><template #default="{ row }"><span class="dim">{{ sourceText(row.source) }}</span></template></el-table-column>
        <el-table-column :label="t('通报时间', 'Notification Time')" width="150"><template #default="{ row }">{{ fmt(row.createTime) }}</template></el-table-column>
        <el-table-column :label="t('处置操作', 'Disposal Action')" width="200" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.penaltyStatus !== 'FROZEN'" link type="danger" size="small" @click="freeze(row)">{{ t('冻结权限', 'Freeze Access') }}</el-button>
            <el-button v-else link type="success" size="small" @click="release(row)">{{ t('解除冻结', 'Unfreeze') }}</el-button>
            <el-button link type="primary" size="small" @click="detail(row)">{{ t('通报详情', 'Notification Detail') }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="note-row">
        <el-icon><Warning /></el-icon>
        <span>{{ t('冻结与解除冻结以后端返回的操作结果为准；接口失败时不会本地修改处置状态。', 'Freeze and unfreeze depend on backend operation results. Local disposal status is not modified on API failure.') }}</span>
      </div>
    </div>

    <el-dialog v-model="addVisible" :title="t('新增全国黑名单通报', 'Add National Blacklist Notification')" width="560px">
      <el-form label-width="100px">
        <el-form-item :label="t('企业名称', 'Enterprise Name')"><el-input v-model="form.entName" :placeholder="t('请输入企业名称', 'Please enter enterprise name')" /></el-form-item>
        <el-form-item :label="t('违规事项', 'Violation Details')"><el-input v-model="form.reason" type="textarea" :rows="3" :placeholder="t('描述违规事实（核算造假 / 数据篡改等）', 'Describe violation (accounting fraud / data tampering etc.)')" /></el-form-item>
        <el-form-item :label="t('严重级别', 'Severity')">
          <el-radio-group v-model="form.severity">
            <el-radio value="HIGH">{{ t('重大违规', 'Major Violation') }}</el-radio>
            <el-radio value="MEDIUM">{{ t('一般违规', 'Minor Violation') }}</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item :label="t('证据来源', 'Evidence Source')">
          <el-select v-model="form.source" style="width: 100%">
            <el-option :label="t('数据核查', 'Data Verification')" value="数据核查" />
            <el-option :label="t('海关协查', 'Customs Assistance')" value="海关协查" />
            <el-option :label="t('匿名举报', 'Anonymous Report')" value="匿名举报" />
            <el-option :label="t('第三方审计', 'Third-party Audit')" value="第三方审计" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('证据编号', 'Evidence No.')"><el-input v-model="form.evidenceNo" :placeholder="t('选填，由后端保存，不自动生成', 'Optional, saved by backend, not auto-generated')" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="danger" :loading="submitting" @click="submitAdd">{{ t('确认通报', 'Confirm Notification') }}</el-button>
      </template>
    </el-dialog>
    <el-dialog v-model="detailVisible" :title="t('黑名单通报详情', 'Blacklist Notification Detail')" width="520px">
      <el-descriptions v-if="detailRow" :column="1" border size="small">
        <el-descriptions-item :label="t('违规企业', 'Enterprise')">{{ detailRow.entName || '—' }}</el-descriptions-item>
        <el-descriptions-item :label="t('违规事项', 'Violation')">{{ detailRow.reason || '—' }}</el-descriptions-item>
        <el-descriptions-item :label="t('严重级别', 'Severity')">{{ detailRow.severity === 'HIGH' ? t('重大违规', 'Major Violation') : t('一般违规', 'Minor Violation') }}</el-descriptions-item>
        <el-descriptions-item :label="t('证据编号', 'Evidence No.')"><span class="mono">{{ detailRow.evidenceNo || '—' }}</span></el-descriptions-item>
        <el-descriptions-item :label="t('证据来源', 'Evidence Source')">{{ sourceText(detailRow.source) }}</el-descriptions-item>
        <el-descriptions-item :label="t('处置状态', 'Disposal Status')">{{ statusText(detailRow.penaltyStatus) }}</el-descriptions-item>
        <el-descriptions-item :label="t('通报时间', 'Notification Time')">{{ fmt(detailRow.createTime) }}</el-descriptions-item>
      </el-descriptions>
      <template #footer>
        <el-button type="primary" @click="detailVisible = false">{{ t('关闭', 'Close') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh, Warning } from '@element-plus/icons-vue'
import request, { unwrapData } from '@/utils/request'
import StatCard from '@/components/StatCard.vue'
import { t } from '@/utils/i18n'

interface Row {
  id?: number
  entName: string
  reason: string
  severity: string
  penaltyStatus: string
  source: string
  evidenceNo: string
  createTime?: string
}

const list = ref<Row[]>([])
const loading = ref(false)
const addVisible = ref(false)
const detailVisible = ref(false)
const detailRow = ref<Row | null>(null)
const submitting = ref(false)
const form = reactive({ entName: '', reason: '', severity: 'HIGH', source: '数据核查', evidenceNo: '' })

const stat = computed(() => ({
  frozen: list.value.filter((row) => row.penaltyStatus === 'FROZEN').length,
  observing: list.value.filter((row) => row.penaltyStatus === 'OBSERVING').length,
  notified: list.value.filter((row) => row.penaltyStatus === 'NOTIFIED').length
}))

function fmt(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '—'
}

function statusType(status: string) {
  return status === 'FROZEN' ? 'danger' as const : status === 'OBSERVING' ? 'warning' as const : 'info' as const
}

function statusText(status: string) {
  return status === 'FROZEN' ? t('已冻结', 'Frozen') : status === 'OBSERVING' ? t('观察期', 'Under Observation') : status === 'NOTIFIED' ? t('已通报', 'Notified') : t('未知', 'Unknown')
}

function sourceText(source?: string) {
  if (!source) return '—'
  if (source === '数据核查') return t('数据核查', 'Data Verification')
  return source
}

async function load() {
  loading.value = true
  try {
    const data = unwrapData<Row[]>(await request.get('/v1/national/blacklist/list'))
    if (!Array.isArray(data)) throw new Error(t('黑名单响应格式不正确', 'Blacklist response format is incorrect'))
    list.value = data
  } catch {
    list.value = []
    ElMessage.error(t('黑名单加载失败，请稍后重试', 'Failed to load blacklist, please try again later'))
  } finally {
    loading.value = false
  }
}

function openAdd() {
  Object.assign(form, { entName: '', reason: '', severity: 'HIGH', source: '数据核查', evidenceNo: '' })
  addVisible.value = true
}

async function freeze(row: Row) {
  try {
    await ElMessageBox.confirm(
      t('冻结后该企业将被禁止提交核算数据，并同步全国 / 省 / 市三级监管端。确认冻结？', 'After freezing, the enterprise will be prohibited from submitting accounting data, synced to national / provincial / municipal regulators. Confirm freeze?'),
      t('冻结权限', 'Freeze Access'),
      { type: 'warning', confirmButtonText: t('确认冻结', 'Confirm Freeze'), cancelButtonText: t('取消', 'Cancel') }
    )
  } catch {
    return
  }
  try {
    const data = unwrapData<{ frozen?: boolean }>(await request.post('/v1/national/blacklist/freeze', { id: row.id, entName: row.entName }))
    if (!data?.frozen) throw new Error(t('后端未确认冻结成功', 'Backend did not confirm freeze'))
    row.penaltyStatus = 'FROZEN'
    ElMessage.success(t('已冻结', 'Frozen') + '：' + row.entName)
  } catch (error: any) {
    ElMessage.error(t('冻结失败', 'Freeze failed') + '：' + (error?.message || t('请稍后重试', 'Please try again later')))
  }
}

async function release(row: Row) {
  try {
    await ElMessageBox.confirm(
      t('解除冻结后企业转为观察期，继续接受跟踪核查。确认解除？', 'After unfreezing, the enterprise will enter observation period and continue tracking. Confirm unfreeze?'),
      t('解除冻结', 'Unfreeze'),
      { type: 'info', confirmButtonText: t('确认解除', 'Confirm Unfreeze'), cancelButtonText: t('取消', 'Cancel') }
    )
  } catch {
    return
  }
  try {
    const data = unwrapData<{ released?: boolean }>(await request.post('/v1/national/blacklist/release', { id: row.id, entName: row.entName }))
    if (!data?.released) throw new Error(t('后端未确认解除冻结成功', 'Backend did not confirm unfreeze'))
    row.penaltyStatus = 'OBSERVING'
    ElMessage.success(t('已解除冻结，转为观察期', 'Unfrozen, now under observation') + '：' + row.entName)
  } catch (error: any) {
    ElMessage.error(t('解除失败', 'Unfreeze failed') + '：' + (error?.message || t('请稍后重试', 'Please try again later')))
  }
}

async function submitAdd() {
  if (!form.entName.trim() || !form.reason.trim()) {
    ElMessage.warning(t('请填写企业名称与违规事项', 'Please fill in enterprise name and violation details'))
    return
  }
  submitting.value = true
  try {
    await request.post('/v1/national/blacklist/add', {
      entName: form.entName.trim(),
      reason: form.reason.trim(),
      severity: form.severity,
      source: form.source,
      evidenceNo: form.evidenceNo.trim()
    })
    addVisible.value = false
    ElMessage.success(t('通报已提交后端', 'Notification submitted to backend'))
    await load()
  } catch (error: any) {
    ElMessage.error(t('通报提交失败', 'Notification submission failed') + '：' + (error?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    submitting.value = false
  }
}

function detail(row: Row) {
  detailRow.value = row
  detailVisible.value = true
}

onMounted(load)
</script>

<style scoped lang="scss">
.banner-actions { margin-top: 16px; display: flex; gap: 12px; }
.stat-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; margin-bottom: 16px; }
.note-row { margin-top: 14px; display: flex; gap: 8px; align-items: center; font-size: 12.5px; color: var(--qn-text-3); }
.mono { font-family: ui-monospace, Consolas, monospace; font-size: 11.5px; }
.dim { color: var(--qn-text-3); font-size: 11.5px; }
.ent-cell { display: flex; align-items: center; gap: 10px; }
.ent-avatar { background: linear-gradient(135deg, #ff5f56, #a06bff); color: #fff; font-size: 13px; flex-shrink: 0; }
.ent-name { font-weight: 600; }
@media (max-width: 900px) { .stat-grid { grid-template-columns: 1fr; } }
</style>
