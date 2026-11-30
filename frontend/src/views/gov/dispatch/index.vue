<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">核查派单</div>
      <div class="sub">为异常企业创建线下核查任务，由指定核查员通过移动执法 H5 完成定位打卡与现场留痕</div>
    </div>

    <div class="stat-grid" v-loading="loading">
      <StatCard label="待接收（当前页）" :value="pendingCount" icon="Clock" tint="#ffb020" />
      <StatCard label="执行中（当前页）" :value="doingCount" icon="Position" tint="#00d1ff" />
      <StatCard label="已完成（当前页）" :value="doneCount" icon="CircleCheck" />
      <StatCard label="逾期（当前页）" :value="overdueCount" icon="Warning" tint="#ff6b6b" />
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>核查任务</h3>
        <div class="toolbar">
          <el-select v-model="statusFilter" size="small" placeholder="全部状态" style="width: 130px" @change="onStatusChange">
            <el-option label="全部状态" value="" />
            <el-option label="待接收" value="PENDING" />
            <el-option label="执行中" value="DOING" />
            <el-option label="已完成" value="DONE" />
            <el-option label="已逾期" value="OVERDUE" />
            <el-option label="已取消" value="CANCELED" />
          </el-select>
          <el-button size="small" :loading="loading" @click="loadTasks">刷新</el-button>
          <el-button type="primary" :icon="Plus" @click="createVisible = true">新建派单</el-button>
        </div>
      </div>

      <el-alert v-if="loadError" type="error" show-icon :closable="false" :title="loadError" class="load-error" />
      <el-table :data="tasks" size="small" v-loading="loading">
        <el-table-column prop="taskId" label="任务编号" width="155" />
        <el-table-column prop="org" label="企业" min-width="180" />
        <el-table-column prop="title" label="核查事项" min-width="220" />
        <el-table-column label="核查员" width="120">
          <template #default="{ row }">{{ row.executor || (row.executorId ? `核查员 #${row.executorId}` : '—') }}</template>
        </el-table-column>
        <el-table-column prop="deadline" label="期限" width="115">
          <template #default="{ row }">{{ formatDate(row.deadline || row.planEnd) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }"><el-tag :type="statusMeta[row.status]?.type ?? 'info'" size="small" round>{{ statusMeta[row.status]?.text ?? row.status ?? '—' }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="checkinCount" label="打卡次数" width="90" align="right" />
        <el-table-column label="H5 打卡" width="170" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :disabled="!row.taskId" @click="copyLink(row)">复制链接</el-button>
            <el-button link size="small" :disabled="!row.taskId" @click="openCheckin(row)">预览</el-button>
          </template>
        </el-table-column>
        <template #empty><EmptyState title="暂无核查任务" desc="后端接口未返回线下核查任务" /></template>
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

    <el-dialog v-model="createVisible" title="新建核查任务" width="620px">
      <el-form label-width="110px">
        <el-form-item label="任务标题"><el-input v-model="newTask.title" placeholder="填写核查事项" /></el-form-item>
        <el-form-item label="企业 ID"><el-input v-model="newTask.orgId" placeholder="被核查企业数字 ID" inputmode="numeric" /></el-form-item>
        <el-form-item label="核查员 ID"><el-input v-model="newTask.executorId" placeholder="执行核查员数字 ID" inputmode="numeric" /></el-form-item>
        <el-form-item label="任务类型"><el-input v-model="newTask.type" placeholder="如数据核查、现场执法、飞检" /></el-form-item>
        <el-form-item label="计划开始"><el-date-picker v-model="newTask.planStart" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" style="width: 100%" /></el-form-item>
        <el-form-item label="完成期限"><el-date-picker v-model="newTask.planEnd" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" style="width: 100%" /></el-form-item>
        <el-form-item label="核查地址"><el-input v-model="newTask.address" placeholder="现场核查地址" /></el-form-item>
        <el-form-item label="核查点坐标">
          <div class="coord-row">
            <el-input v-model="newTask.lng" placeholder="经度" inputmode="decimal" />
            <el-input v-model="newTask.lat" placeholder="纬度" inputmode="decimal" />
          </div>
        </el-form-item>
        <el-form-item label="打卡半径"><el-input-number v-model="newTask.radiusM" :min="1" :step="10" /><span class="unit-tip">米</span></el-form-item>
        <el-form-item label="任务说明"><el-input v-model="newTask.desc" type="textarea" :rows="3" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="onCreate">派发任务</el-button>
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
}

const loading = ref(false)
const creating = ref(false)
const loadError = ref('')
const createVisible = ref(false)
const statusFilter = ref('')
const page = ref(1)
const pageSize = ref(10)
const total = ref(0)
const tasks = ref<InspectionTask[]>([])
const newTask = reactive({
  title: '',
  orgId: '',
  executorId: '',
  type: '数据核查',
  planStart: '',
  planEnd: '',
  address: '',
  lng: '',
  lat: '',
  radiusM: 200,
  desc: ''
})

const statusMeta: Record<string, { text: string; type: 'info' | 'warning' | 'primary' | 'success' | 'danger' }> = {
  PENDING: { text: '待接收', type: 'info' },
  DOING: { text: '执行中', type: 'warning' },
  DONE: { text: '已完成', type: 'success' },
  OVERDUE: { text: '已逾期', type: 'danger' },
  CANCELED: { text: '已取消', type: 'info' }
}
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
    loadError.value = error instanceof Error ? error.message : '核查任务加载失败'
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
    if (!navigator.clipboard?.writeText) throw new Error('当前浏览器不支持复制链接')
    await navigator.clipboard.writeText(url)
    ElMessage.success(`打卡链接已复制：${url}`)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '打卡链接复制失败')
  }
}
async function openCheckin(row: InspectionTask) {
  const base = await publicOrigin()
  window.open(`${base}/checkin/${encodeURIComponent(row.taskId)}`, '_blank')
}

async function onCreate() {
  if (creating.value) return
  const orgId = Number(newTask.orgId)
  const executorId = Number(newTask.executorId)
  if (!newTask.title.trim()) { ElMessage.warning('请填写任务标题'); return }
  if (!Number.isInteger(orgId) || orgId <= 0) { ElMessage.warning('请填写有效的企业 ID'); return }
  if (!Number.isInteger(executorId) || executorId <= 0) { ElMessage.warning('请填写有效的核查员 ID'); return }
  if (!newTask.planEnd) { ElMessage.warning('请选择完成期限'); return }
  const hasLng = newTask.lng.trim() !== ''
  const hasLat = newTask.lat.trim() !== ''
  const lng = hasLng ? Number(newTask.lng) : null
  const lat = hasLat ? Number(newTask.lat) : null
  if (hasLng !== hasLat || (lng !== null && !Number.isFinite(lng)) || (lat !== null && !Number.isFinite(lat))) {
    ElMessage.warning('请同时填写有效的经度和纬度')
    return
  }
  creating.value = true
  try {
    const res = await request.post('/v1/gov/inspection/dispatch', {
      title: newTask.title.trim(),
      orgId,
      executorId,
      type: newTask.type.trim() || '数据核查',
      planStart: newTask.planStart || undefined,
      planEnd: newTask.planEnd,
      address: newTask.address.trim() || undefined,
      lng,
      lat,
      radiusM: newTask.radiusM,
      desc: newTask.desc.trim() || undefined
    })
    const taskNo = res?.data?.taskId
    ElMessage.success(taskNo ? `核查任务 ${taskNo} 已派发` : '核查任务已派发')
    createVisible.value = false
    Object.assign(newTask, { title: '', orgId: '', executorId: '', planStart: '', planEnd: '', address: '', lng: '', lat: '', desc: '' })
    page.value = 1
    await loadTasks()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '核查任务派发失败')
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
