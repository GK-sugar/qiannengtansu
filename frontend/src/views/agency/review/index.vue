<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">国际标准复核</div>
      <div class="sub">对企业数据包按 ISO 14067 / EU CBAM 方法学逐项核对；核对项和复核结论均来自后端任务接口</div>
    </div>

    <el-alert v-if="loadError" type="error" show-icon :closable="false" :title="loadError" class="load-error" />

    <div class="review-grid">
      <div class="page-card">
        <div class="page-card-title">
          <h3>复核队列</h3>
          <el-button size="small" :loading="loading" @click="loadTasks">刷新</el-button>
        </div>
        <el-table :data="queue" size="small" highlight-current-row v-loading="loading" @current-change="onPick">
          <el-table-column prop="no" label="复核任务号" min-width="150" />
          <el-table-column prop="org" label="企业" min-width="160" />
          <el-table-column prop="standard" label="复核标准" width="130" />
          <el-table-column label="状态" width="100">
            <template #default="{ row }"><el-tag size="small" round :type="statusMeta[row.status]?.type ?? 'info'">{{ statusMeta[row.status]?.text ?? row.status ?? '—' }}</el-tag></template>
          </el-table-column>
          <template #empty><EmptyState title="暂无复核任务" desc="后端接口未返回国际标准复核任务" /></template>
        </el-table>
      </div>

      <div class="page-card">
        <div class="page-card-title">
          <h3>核对清单{{ current ? ' · ' + current.no : '' }}</h3>
          <el-tag v-if="current?.status === 'PASSED'" type="success" round>已复核通过</el-tag>
        </div>
        <template v-if="current">
          <div class="check-list">
            <div v-for="(check, index) in checks" :key="`${check}-${index}`" class="check-item" :class="{ warn: checkMeta(check).type === 'warning' }">
              <div class="ci-head">
                <span class="ci-name">{{ check }}</span>
                <el-tag size="small" :type="checkMeta(check).type" round>{{ checkMeta(check).text }}</el-tag>
              </div>
            </div>
          </div>
          <el-alert v-if="actionError" type="error" show-icon :closable="false" :title="actionError" class="action-error" />
          <div class="conclusion">
            <el-input v-model="opinion" type="textarea" :rows="3" placeholder="填写复核意见，可调用后端接口辅助润色" />
            <div class="btn-row">
              <el-button size="small" :loading="polishing" @click="polishOpinion">辅助润色</el-button>
              <el-button type="success" :loading="submitting" :disabled="current.status === 'PASSED'" @click="decide('pass')">复核通过</el-button>
              <el-button type="warning" plain :loading="submitting" @click="decide('reject')">退回整改</el-button>
            </div>
          </div>
        </template>
        <EmptyState v-else title="请选择复核任务" desc="在左侧选择真实任务后查看核对项" />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import EmptyState from '@/components/EmptyState.vue'

interface ReviewTask {
  no: string
  org: string
  standard: string
  checks: string[]
  status: string
}

const route = useRoute()
const loading = ref(false)
const loadError = ref('')
const actionError = ref('')
const polishing = ref(false)
const submitting = ref(false)
const queue = ref<ReviewTask[]>([])
const current = ref<ReviewTask | null>(null)
const opinion = ref('')

const statusMeta: Record<string, { text: string; type: 'info' | 'warning' | 'success' }> = {
  PENDING: { text: '待复核', type: 'warning' },
  PASSED: { text: '已通过', type: 'success' },
  REJECTED: { text: '已退回', type: 'info' }
}
const checks = computed(() => current.value?.checks ?? [])

function checkMeta(check: string): { type: 'info' | 'warning' | 'success'; text: string } {
  if (/⚠|待|异常|失败|不一致/.test(check)) return { type: 'warning', text: '需关注' }
  if (/✓|通过|一致/.test(check)) return { type: 'success', text: '已核对' }
  return { type: 'info', text: '核对项' }
}

async function loadTasks() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await request.get('/v1/agency/review/tasks')
    queue.value = Array.isArray(res?.data) ? res.data : []
    const requestedNo = String(route.query.no ?? '')
    current.value = queue.value.find((row) => row.no === requestedNo)
      ?? queue.value.find((row) => row.no === current.value?.no)
      ?? queue.value[0]
      ?? null
  } catch (error) {
    queue.value = []
    current.value = null
    loadError.value = error instanceof Error ? error.message : '复核任务加载失败'
  } finally {
    loading.value = false
  }
}

function onPick(row: ReviewTask | null) {
  current.value = row
  actionError.value = ''
}

async function polishOpinion() {
  if (!opinion.value.trim()) {
    ElMessage.warning('请先填写复核意见')
    return
  }
  polishing.value = true
  actionError.value = ''
  try {
    const res = await request.post('/v1/agency/review/polish', { draft: opinion.value })
    if (typeof res?.data?.opinion !== 'string') throw new Error('后端未返回润色后的复核意见')
    opinion.value = res.data.opinion
  } catch (error) {
    actionError.value = error instanceof Error ? error.message : '复核意见润色失败'
  } finally {
    polishing.value = false
  }
}

async function decide(action: 'pass' | 'reject') {
  if (!current.value || submitting.value) return
  submitting.value = true
  actionError.value = ''
  try {
    await request.post(`/v1/agency/review/${encodeURIComponent(current.value.no)}/decide`, {
      decision: action === 'pass' ? 'PASS' : 'REJECT',
      comment: opinion.value
    })
    ElMessage.success(action === 'pass' ? '复核通过结论已提交' : '退回整改结论已提交')
    await loadTasks()
  } catch (error) {
    actionError.value = error instanceof Error ? error.message : '复核结论提交失败'
  } finally {
    submitting.value = false
  }
}

onMounted(loadTasks)
</script>

<style scoped lang="scss">
.review-grid { display: grid; grid-template-columns: 7fr 8fr; gap: 16px; align-items: start; }
.load-error, .action-error { margin-bottom: 14px; }
.check-list { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; margin-bottom: 16px; }
.check-item { border: 1px solid var(--qn-border); border-radius: 10px; padding: 12px 14px; background: #fbfcfe;
  &.warn { border-color: #ffd591; background: #fffaf3; }
  .ci-head { display: flex; justify-content: space-between; align-items: center; gap: 8px; }
  .ci-name { font-size: 13.5px; font-weight: 600; color: var(--qn-text); } }
.conclusion .btn-row { margin-top: 12px; display: flex; gap: 10px; flex-wrap: wrap; }
@media (max-width: 1100px) { .review-grid { grid-template-columns: 1fr; } }
</style>
