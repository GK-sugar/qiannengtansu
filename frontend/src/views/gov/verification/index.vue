<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">核查工作台</div>
      <div class="sub">抽样计划 → 核查发现 → 整改（CAP）→ 核查声明，发现项闭环全程留痕</div>
    </div>

    <div class="stat-grid">
      <div class="mini-card"><div class="k">核查任务</div><div class="v">{{ summary.task_total || 0 }}</div></div>
      <div class="mini-card"><div class="k">进行中</div><div class="v">{{ summary.task_doing || 0 }}</div></div>
      <div class="mini-card warn"><div class="k">未闭环发现</div><div class="v">{{ summary.open_count || 0 }}</div></div>
      <div class="mini-card ok"><div class="k">已闭环</div><div class="v">{{ summary.closed_count || 0 }}</div></div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>核查任务</h3>
        <div class="filters">
          <el-button size="small" @click="loadAll">刷新</el-button>
        </div>
      </div>
      <el-table :data="tasks" size="small" stripe v-loading="loading" max-height="460">
        <el-table-column prop="task_no" label="任务编号" width="150" />
        <el-table-column prop="title" label="任务标题" min-width="200" />
        <el-table-column prop="type" label="类型" width="100" />
        <el-table-column prop="status" label="状态" width="100">
          <template #default="{ row }">
            <el-tag size="small" round :type="row.status === 'DONE' ? 'success' : row.status === 'DOING' ? 'warning' : 'info'">
              {{ statusText(row.status) }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column prop="open_count" label="未闭环" width="90" />
        <el-table-column label="操作" width="160" fixed="right">
          <template #default="{ row }">
            <el-button size="small" link type="primary" @click="openFindings(row)">发现项</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-drawer v-model="drawer" :title="`发现项 · ${current?.task_no || ''}`" size="560px">
      <div class="drawer-head">
        <el-button size="small" type="primary" plain @click="addVisible = true">新增发现项</el-button>
      </div>
      <el-table :data="findings" size="small" stripe max-height="380">
        <el-table-column prop="category" label="类别" width="90" />
        <el-table-column prop="content" label="内容" min-width="180" show-overflow-tooltip />
        <el-table-column prop="risk" label="风险" width="70" />
        <el-table-column prop="status" label="状态" width="85">
          <template #default="{ row }">
            <el-tag size="small" :type="row.status === 'CLOSED' ? 'success' : 'warning'">{{ row.status === 'CLOSED' ? '已闭环' : '待整改' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column width="80" align="center">
          <template #default="{ row }">
            <el-button v-if="row.status !== 'CLOSED'" link type="primary" size="small" @click="closeFinding(row.id)">闭环</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-empty v-if="!findings.length" description="暂无发现项" :image-size="70" />

      <el-dialog v-model="addVisible" title="新增发现项" width="480px" append-to-body>
        <el-form label-width="90px">
          <el-form-item label="类别">
            <el-select v-model="finding.category" style="width:60%">
              <el-option label="抽样计划" value="SAMPLING" />
              <el-option label="核查发现" value="FINDING" />
              <el-option label="整改要求" value="CAP" />
              <el-option label="核查声明" value="STATEMENT" />
            </el-select>
          </el-form-item>
          <el-form-item label="内容"><el-input v-model="finding.content" type="textarea" :rows="3" /></el-form-item>
          <el-form-item label="风险">
            <el-select v-model="finding.risk" style="width:40%">
              <el-option label="高" value="高" /><el-option label="中" value="中" /><el-option label="低" value="低" />
            </el-select>
          </el-form-item>
          <el-form-item label="责任人"><el-input v-model="finding.owner" /></el-form-item>
          <el-form-item label="整改期限"><el-date-picker v-model="finding.deadline" type="date" value-format="YYYY-MM-DD" style="width:60%" /></el-form-item>
        </el-form>
        <template #footer>
          <el-button @click="addVisible = false">取消</el-button>
          <el-button type="primary" :loading="saving" @click="saveFinding">保存</el-button>
        </template>
      </el-dialog>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'

const tasks = ref<any[]>([])
const findings = ref<any[]>([])
const summary = reactive<any>({ task_total: 0, task_doing: 0, open_count: 0, closed_count: 0 })
const loading = ref(false)
const saving = ref(false)
const drawer = ref(false)
const addVisible = ref(false)
const current = ref<any>(null)
const finding = reactive<any>({ category: 'FINDING', content: '', risk: '中', owner: '', deadline: '' })

function statusText(s: string) {
  return ({ PENDING: '待接收', DOING: '进行中', DONE: '已完成', OVERDUE: '已逾期', CANCELED: '已取消' } as Record<string, string>)[s] || s
}

async function loadAll() {
  loading.value = true
  try {
    const [t, s] = await Promise.all([
      request.get('/v1/gov/verification/tasks'),
      request.get('/v1/gov/verification/summary')
    ])
    tasks.value = Array.isArray((t as any)?.data) ? (t as any).data : []
    Object.assign(summary, (s as any)?.data ?? {})
  } catch (e: any) {
    ElMessage.error('核查工作台加载失败：' + (e?.message || '请稍后重试'))
  } finally { loading.value = false }
}

async function openFindings(row: any) {
  current.value = row
  drawer.value = true
  await loadFindings()
}
async function loadFindings() {
  try {
    const r: any = await request.get('/v1/gov/verification/findings', { params: { taskId: current.value?.id } })
    findings.value = Array.isArray(r?.data) ? r.data : []
  } catch { findings.value = [] }
}
async function saveFinding() {
  if (!finding.content.trim()) { ElMessage.warning('请填写内容'); return }
  saving.value = true
  try {
    await request.post('/v1/gov/verification/findings', {
      ...finding,
      taskId: current.value?.id,
      taskNo: current.value?.task_no
    })
    ElMessage.success('发现项已记录')
    addVisible.value = false
    finding.content = ''
    await Promise.all([loadFindings(), loadAll()])
  } catch (e: any) {
    ElMessage.error('保存失败：' + (e?.message || '请稍后重试'))
  } finally { saving.value = false }
}
async function closeFinding(id: number) {
  try {
    await request.post(`/v1/gov/verification/findings/${id}/close`)
    ElMessage.success('已闭环')
    await Promise.all([loadFindings(), loadAll()])
  } catch (e: any) {
    ElMessage.error('闭环失败：' + (e?.message || '请稍后重试'))
  }
}
onMounted(loadAll)
</script>

<style scoped lang="scss">
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; margin-bottom: 16px; }
.mini-card { background: var(--qn-card); border: 1px solid var(--qn-border); border-radius: var(--qn-radius); padding: 16px 18px; box-shadow: var(--qn-shadow);
  .k { font-size: 12.5px; color: var(--qn-text-3); margin-bottom: 6px; }
  .v { font-size: 24px; font-weight: 700; }
  &.warn .v { color: #e6a23c; } &.ok .v { color: #00a97e; } }
.drawer-head { margin-bottom: 12px; }
@media (max-width: 1100px) { .stat-grid { grid-template-columns: 1fr 1fr; } }
</style>
