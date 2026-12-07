<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('核查派单', 'Verification Dispatch') }}</div>
      <div class="sub">{{ t('为异常企业创建线下核查任务，由指定核查员通过移动执法 H5 完成定位打卡与现场留痕', 'Create field tasks for flagged enterprises; verifiers check-in via H5') }}</div>
    </div>

    <div class="stat-grid" v-loading="loading">
      <StatCard :label="t('待接收（当前页）', 'Pending (page)')" :value="pendingCount" icon="Clock" tint="#ffb020" />
      <StatCard :label="t('执行中（当前页）', 'Doing (page)')" :value="doingCount" icon="Position" tint="#00d1ff" />
      <StatCard :label="t('已完成（当前页）', 'Done (page)')" :value="doneCount" icon="CircleCheck" />
      <StatCard :label="t('逾期（当前页）', 'Overdue (page)')" :value="overdueCount" icon="Warning" tint="#ff6b6b" />
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('核查任务', 'Verification Tasks') }}</h3>
        <div class="toolbar">
          <el-select v-model="statusFilter" size="small" :placeholder="t('全部状态', 'All status')" style="width: 130px" @change="onStatusChange">
            <el-option :label="t('全部状态', 'All status')" value="" />
            <el-option :label="t('待接收', 'Pending')" value="PENDING" />
            <el-option :label="t('执行中', 'Doing')" value="DOING" />
            <el-option :label="t('已完成', 'Done')" value="DONE" />
            <el-option :label="t('已逾期', 'Overdue')" value="OVERDUE" />
            <el-option :label="t('已取消', 'Canceled')" value="CANCELED" />
          </el-select>
          <el-button size="small" :loading="loading" @click="loadTasks">{{ t('刷新', 'Refresh') }}</el-button>
          <el-button type="primary" :icon="Plus" @click="openCreate">{{ t('新建派单', 'New Dispatch') }}</el-button>
        </div>
      </div>

      <el-alert v-if="loadError" type="error" show-icon :closable="false" :title="loadError" class="load-error" />
      <el-table :data="tasks" size="small" v-loading="loading">
        <el-table-column prop="taskId" :label="t('任务编号', 'Task No.')" width="155" />
        <el-table-column prop="org" :label="t('企业', 'Enterprise')" min-width="180" />
        <el-table-column prop="title" :label="t('核查事项', 'Subject')" min-width="220" />
        <el-table-column :label="t('核查员', 'Verifier')" width="120">
          <template #default="{ row }">{{ row.executor || (row.executorId ? t('核查员', 'Verifier') + ` #${row.executorId}` : '—') }}</template>
        </el-table-column>
        <el-table-column prop="deadline" :label="t('期限', 'Deadline')" width="115">
          <template #default="{ row }">{{ formatDate(row.deadline || row.planEnd) }}</template>
        </el-table-column>
        <el-table-column :label="t('状态', 'Status')" width="100">
          <template #default="{ row }"><el-tag :type="$tag('TASK_STATUS', row.status)" size="small" round>{{ $dict('TASK_STATUS', row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="checkinCount" :label="t('打卡次数', 'Check-ins')" width="90" align="right" />
        <el-table-column :label="t('H5 打卡', 'H5 Check-in')" width="170" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :disabled="!row.taskId" @click="copyLink(row)">{{ t('复制链接', 'Copy Link') }}</el-button>
            <el-button link size="small" :disabled="!row.taskId" @click="openCheckin(row)">{{ t('预览', 'Preview') }}</el-button>
            <el-button v-if="row.status === 'DONE'" link type="success" size="small"
                       :loading="archivingId === row.id" @click="archiveTask(row)">
              {{ row.archiveFileId ? t('下载归档', 'Archive File') : t('归档', 'Archive') }}
            </el-button>
          </template>
        </el-table-column>
        <template #empty><EmptyState :title="t('暂无核查任务', 'No verification tasks')" :desc="t('后端接口未返回线下核查任务', 'Backend did not return field tasks')" /></template>
      </el-table>
      <el-pagination
        class="pagination"
        layout="total, prev, pager, next"
        :total="total"
        :current-page="page"
        :page-size="pageSize"
        @current-change="onPageChange"
      />
    </div>

    <el-dialog v-model="createVisible" :title="t('新建核查任务', 'New Verification Task')" width="620px">
      <el-form label-width="110px">
        <el-form-item :label="t('任务标题', 'Task Title')"><el-input v-model="newTask.title" :placeholder="t('填写核查事项', 'Enter subject')" /></el-form-item>
        <el-form-item :label="t('被核查企业', 'Enterprise')">
          <el-select v-model="newTask.orgId" filterable :placeholder="t('请选择企业', 'Select enterprise')" style="width: 100%">
            <el-option v-for="e in enterpriseOptions" :key="e.id" :label="`${e.name}${e.city ? ' · ' + e.city : ''}`" :value="String(e.id)" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('执行核查员', 'Verifier')">
          <el-select v-model="newTask.executorId" filterable :placeholder="t('请选择核查员', 'Select verifier')" style="width: 100%">
            <el-option v-for="u in inspectorOptions" :key="u.id" :label="`${u.name}${u.city ? ' · ' + u.city : ''}`" :value="String(u.id)" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('任务类型', 'Task Type')"><el-input v-model="newTask.type" :placeholder="t('如数据核查、现场执法、飞检', 'e.g. data check, field visit')" /></el-form-item>
        <el-form-item :label="t('计划开始', 'Planned Start')"><el-date-picker v-model="newTask.planStart" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" style="width: 100%" /></el-form-item>
        <el-form-item :label="t('完成期限', 'Deadline')"><el-date-picker v-model="newTask.planEnd" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" style="width: 100%" /></el-form-item>
        <el-form-item :label="t('核查地址', 'Check Address')"><el-input v-model="newTask.address" :placeholder="t('现场核查地址', 'Field address')" /></el-form-item>
        <el-form-item :label="t('核查点坐标', 'Coordinates')">
          <div class="coord-row">
            <el-input v-model="newTask.lng" :placeholder="t('经度', 'Lng')" inputmode="decimal" />
            <el-input v-model="newTask.lat" :placeholder="t('纬度', 'Lat')" inputmode="decimal" />
          </div>
        </el-form-item>
        <el-form-item :label="t('打卡半径', 'Check Radius')"><el-input-number v-model="newTask.radiusM" :min="1" :step="10" /><span class="unit-tip">{{ t('米', 'm') }}</span></el-form-item>
        <el-form-item :label="t('任务说明', 'Notes')"><el-input v-model="newTask.desc" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="creating" @click="onCreate">{{ t('派发任务', 'Dispatch') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus } from '@element-plus/icons-vue'
import request from '@/utils/request'
import StatCard from '@/components/StatCard.vue'
import EmptyState from '@/components/EmptyState.vue'
import { publicOrigin } from '@/utils/publicUrl'
import { downloadFileById } from '@/utils/file'
import { errorMessage } from '@/types/api'
import { t } from '@/utils/i18n'

interface InspectionTask {
  id?: number
  taskId: string
  org: string
  title: string
  executor?: string
  executorId?: number
  deadline?: string
  planEnd?: string
  status: string
  checkinCount?: number
  archiveFileId?: number | null
  archiveTime?: string
}

const loading = ref(false)
const archivingId = ref<number | null>(null)
const creating = ref(false)
const loadError = ref('')
const createVisible = ref(false)
const enterpriseOptions = ref<Array<{ id: number; name: string; city?: string }>>([])
const inspectorOptions = ref<Array<{ id: number; name: string; city?: string }>>([])
const statusFilter = ref('')
const page = ref(1)
const pageSize = ref(10)
const total = ref(0)
const tasks = ref<InspectionTask[]>([])
const newTask = reactive({
  title: '',
  orgId: '',
  executorId: '',
  type: '',
  planStart: '',
  planEnd: '',
  address: '',
  lng: '',
  lat: '',
  radiusM: 200,
  desc: ''
})

const pendingCount = computed(() => tasks.value.filter((row) => row.status === 'PENDING').length)
const doingCount = computed(() => tasks.value.filter((row) => row.status === 'DOING').length)
const doneCount = computed(() => tasks.value.filter((row) => row.status === 'DONE').length)
const overdueCount = computed(() => tasks.value.filter((row) => row.status === 'OVERDUE').length)

function formatDate(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 16) : '—'
}

async function loadTasks() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await request.get('/v1/gov/inspection/tasks', {
      params: { status: statusFilter.value || undefined, page: page.value, size: pageSize.value }
    })
    tasks.value = Array.isArray(res?.data?.records) ? res.data.records : []
    total.value = Number(res?.data?.total ?? 0)
  } catch (error) {
    tasks.value = []
    total.value = 0
    loadError.value = error instanceof Error ? error.message : t('核查任务加载失败', 'Failed to load tasks')
  } finally {
    loading.value = false
  }
}

function onStatusChange() {
  page.value = 1
  loadTasks()
}
function onPageChange(value: number) {
  page.value = value
  loadTasks()
}

async function copyLink(row: InspectionTask) {
  try {
    const base = await publicOrigin()
    const url = `${base}/checkin/${encodeURIComponent(row.taskId)}`
    if (!navigator.clipboard?.writeText) throw new Error(t('当前浏览器不支持复制链接', 'Clipboard not supported'))
    await navigator.clipboard.writeText(url)
    ElMessage.success(t('打卡链接已复制', 'Check-in link copied') + `：${url}`)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : t('打卡链接复制失败', 'Failed to copy link'))
  }
}
async function archiveTask(row: InspectionTask) {
  if (!row.id) return
  archivingId.value = row.id
  try {
    const res = await request.post(`/v1/gov/inspection/${row.id}/archive`) as {
      code?: number; msg?: string; data?: { fileId?: number; fileName?: string; already?: boolean; blockSeq?: number }
    }
    if (res?.code !== 0 || !res.data?.fileId) throw new Error(res?.msg || t('后端未返回归档文件', 'Backend did not return archive file'))
    await downloadFileById(res.data.fileId, res.data.fileName || `${row.taskId}_核查归档.html`)
    ElMessage.success(res.data.already
      ? t('已下载归档回执', 'Archive receipt downloaded')
      : t('归档完成并写入哈希链（区块 #{seq}）', 'Archived and chained (block #{seq})').replace('{seq}', String(res.data.blockSeq ?? '—')))
    await loadTasks()
  } catch (error) {
    ElMessage.error(t('归档失败', 'Archive failed') + '：' + errorMessage(error, t('请稍后重试', 'Retry later')))
  } finally { archivingId.value = null }
}
async function openCheckin(row: InspectionTask) {
  const base = await publicOrigin()
  window.open(`${base}/checkin/${encodeURIComponent(row.taskId)}`, '_blank')
}

async function openCreate() {
  createVisible.value = true
  try {
    const res = await request.get('/v1/gov/inspection/options') as {
      data?: { enterprises?: Array<{ id: number; name: string; city?: string }>; inspectors?: Array<{ id: number; name: string; city?: string }> }
    }
    enterpriseOptions.value = Array.isArray(res?.data?.enterprises) ? res.data.enterprises : []
    inspectorOptions.value = Array.isArray(res?.data?.inspectors) ? res.data.inspectors : []
  } catch {
    enterpriseOptions.value = []
    inspectorOptions.value = []
  }
}

async function onCreate() {
  if (creating.value) return
  const orgId = Number(newTask.orgId)
  const executorId = Number(newTask.executorId)
  if (!newTask.title.trim()) { ElMessage.warning(t('请填写任务标题', 'Enter task title')); return }
  if (!Number.isInteger(orgId) || orgId <= 0) { ElMessage.warning(t('请填写有效的企业 ID', 'Valid enterprise ID required')); return }
  if (!Number.isInteger(executorId) || executorId <= 0) { ElMessage.warning(t('请填写有效的核查员 ID', 'Valid verifier ID required')); return }
  if (!newTask.planEnd) { ElMessage.warning(t('请选择完成期限', 'Select deadline')); return }
  const hasLng = newTask.lng.trim() !== ''
  const hasLat = newTask.lat.trim() !== ''
  const lng = hasLng ? Number(newTask.lng) : null
  const lat = hasLat ? Number(newTask.lat) : null
  if (hasLng !== hasLat || (lng !== null && !Number.isFinite(lng)) || (lat !== null && !Number.isFinite(lat))) {
    ElMessage.warning(t('请同时填写有效的经度和纬度', 'Valid lng & lat required'))
    return
  }
  creating.value = true
  try {
    const res = await request.post('/v1/gov/inspection/dispatch', {
      title: newTask.title.trim(),
      orgId,
      executorId,
      type: newTask.type.trim() || t('数据核查', 'Data Check'),
      planStart: newTask.planStart || undefined,
      planEnd: newTask.planEnd,
      address: newTask.address.trim() || undefined,
      lng,
      lat,
      radiusM: newTask.radiusM,
      desc: newTask.desc.trim() || undefined
    })
    const taskNo = res?.data?.taskId
    ElMessage.success(taskNo ? t('核查任务已派发', 'Task dispatched') + ` #${taskNo}` : t('核查任务已派发', 'Task dispatched'))
    createVisible.value = false
    Object.assign(newTask, { title: '', orgId: '', executorId: '', planStart: '', planEnd: '', address: '', lng: '', lat: '', desc: '' })
    page.value = 1
    await loadTasks()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : t('核查任务派发失败', 'Failed to dispatch'))
  } finally {
    creating.value = false
  }
}

onMounted(loadTasks)
</script>

<style scoped lang="scss">
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; }
.toolbar { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; }
.load-error { margin-bottom: 14px; }
.pagination { margin-top: 14px; justify-content: flex-end; }
.coord-row { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; width: 100%; }
.unit-tip { margin-left: 8px; color: var(--qn-text-3); }
@media (max-width: 1100px) { .stat-grid { grid-template-columns: 1fr 1fr; } }
</style>
