<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">智能初审台</div>
      <div class="sub">对企业核算任务进行初审；任务、评分、预警说明和通过结论均来自后端接口</div>
    </div>

    <el-alert v-if="loadError" type="error" show-icon :closable="false" :title="loadError" class="load-error" />

    <div class="page-card">
      <div class="page-card-title">
        <h3>待初审清单（{{ filtered.length }} 家）</h3>
        <div class="toolbar">
          <el-select v-if="cityOptions.length" v-model="cityFilter" size="small" placeholder="全部市州" style="width: 150px" @change="onCityChange">
            <el-option label="全部市州" value="" />
            <el-option v-for="c in cityOptions" :key="c.name" :label="`${c.short}（${c.count}）`" :value="c.name" />
          </el-select>
          <el-button v-if="cityFilter" link type="primary" size="small" @click="clearCity">清除市州筛选</el-button>
          <el-radio-group v-model="filter" size="small">
            <el-radio-button value="all">全部</el-radio-button>
            <el-radio-button value="flagged">有预警</el-radio-button>
            <el-radio-button value="passed">已通过</el-radio-button>
          </el-radio-group>
          <el-input v-model="kw" placeholder="搜索企业 / 任务号" clearable style="width: 190px" size="small" :prefix-icon="Search" />
          <el-button size="small" :loading="loading" @click="loadTasks">刷新</el-button>
        </div>
      </div>

      <el-table :data="filtered" size="small" highlight-current-row v-loading="loading">
        <el-table-column prop="no" label="任务编号" width="145" />
        <el-table-column prop="org" label="企业" min-width="190" />
        <el-table-column label="所属市州" width="120">
          <template #default="{ row }">{{ row.city ? cityShort(row.city) : '—' }}</template>
        </el-table-column>
        <el-table-column prop="period" label="核算期" width="100" />
        <el-table-column prop="score" label="评分" width="90" sortable>
          <template #default="{ row }">{{ formatScore(row.score) }}</template>
        </el-table-column>
        <el-table-column prop="flag" label="预警说明" min-width="200">
          <template #default="{ row }"><span :class="{ warning: row.flag }">{{ row.flag || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }"><el-tag size="small" round :type="statusMeta[row.status]?.type ?? 'info'">{{ statusMeta[row.status]?.text ?? row.status ?? '—' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">审查</el-button>
            <el-button v-if="row.status === 'PENDING'" link type="success" size="small" :loading="passingNo === row.no" @click="pass(row)">通过</el-button>
            <el-button v-else-if="row.flag" link type="warning" size="small" @click="goDispatch">去派单</el-button>
          </template>
        </el-table-column>
        <template #empty><EmptyState title="暂无初审任务" desc="后端接口未返回待初审核算任务" /></template>
      </el-table>
    </div>

    <el-dialog v-model="detailVisible" title="智能初审详情" width="min(720px, 94vw)" align-center append-to-body class="review-detail-dialog">
      <template v-if="current">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="任务编号">{{ current.no }}</el-descriptions-item>
          <el-descriptions-item label="企业">{{ current.org }}</el-descriptions-item>
          <el-descriptions-item label="所属市州">{{ current.city ? cityShort(current.city) : '—' }}</el-descriptions-item>
          <el-descriptions-item label="核算期">{{ current.period }}</el-descriptions-item>
          <el-descriptions-item label="评分">{{ formatScore(current.score) }}</el-descriptions-item>
          <el-descriptions-item label="状态">{{ statusMeta[current.status]?.text ?? current.status }}</el-descriptions-item>
          <el-descriptions-item label="预警说明" :span="2">{{ current.flag || '后端未返回预警说明' }}</el-descriptions-item>
        </el-descriptions>
        <div class="formula-box">
          <div class="fb-title">F6 波动率判定</div>
          <div class="fb-note">当前任务接口未返回本期值、基准值和阈值，因此不在前端推算或展示演示波动率。</div>
        </div>
        <el-alert v-if="reasonLoading" type="info" show-icon :closable="false" title="正在获取后端预警说明…" />
        <el-alert v-else-if="reasonError" type="error" show-icon :closable="false" :title="reasonError" />
        <el-alert v-else-if="reason" type="warning" show-icon :closable="false" :title="reason" />
        <el-alert v-if="actionError" type="error" show-icon :closable="false" :title="actionError" />
      </template>
      <template #footer>
        <div v-if="current" class="detail-actions">
          <el-button type="success" :loading="passingNo === current.no" :disabled="current.status !== 'PENDING'" @click="pass(current)">初审通过</el-button>
          <el-button v-if="current.flag" type="warning" plain @click="goDispatch">前往核查派单</el-button>
          <el-button @click="detailVisible = false">关闭</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import request from '@/utils/request'
import EmptyState from '@/components/EmptyState.vue'

interface ReviewRow {
  no: string
  org: string
  period: string
  score: number | null
  status: string
  flag: string
  city?: string
}

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const loadError = ref('')
const actionError = ref('')
const passingNo = ref('')
const detailVisible = ref(false)
const reasonLoading = ref(false)
const reasonError = ref('')
const reason = ref('')
const current = ref<ReviewRow | null>(null)
const list = ref<ReviewRow[]>([])
const filter = ref<'all' | 'flagged' | 'passed'>(
  route.query.status === 'warn' || route.query.status === 'flagged'
    ? 'flagged'
    : route.query.status === 'ok' || route.query.status === 'passed' ? 'passed' : 'all'
)
const kw = ref('')
const cityFilter = ref(String(route.query.city ?? ''))

// 纯行政区划映射，仅用于展示和筛选，不含排放、预警等业务数据。
const GEO_CITIES = [
  { name: '贵阳市', short: '贵阳', aliases: ['贵阳'] },
  { name: '六盘水市', short: '六盘水', aliases: ['六盘水'] },
  { name: '遵义市', short: '遵义', aliases: ['遵义'] },
  { name: '安顺市', short: '安顺', aliases: ['安顺'] },
  { name: '毕节市', short: '毕节', aliases: ['毕节'] },
  { name: '铜仁市', short: '铜仁', aliases: ['铜仁'] },
  { name: '黔西南布依族苗族自治州', short: '黔西南', aliases: ['黔西南', '黔西南州'] },
  { name: '黔东南苗族侗族自治州', short: '黔东南', aliases: ['黔东南', '黔东南州'] },
  { name: '黔南布依族苗族自治州', short: '黔南', aliases: ['黔南', '黔南州'] }
]

const statusMeta: Record<string, { text: string; type: 'info' | 'warning' | 'success' }> = {
  PENDING: { text: '待初审', type: 'warning' },
  PASSED: { text: '已通过', type: 'success' },
  REJECTED: { text: '已退回', type: 'info' }
}

function canonicalCity(name: string) {
  return GEO_CITIES.find((city) => city.name === name || city.aliases.includes(name))?.name ?? name
}
function cityShort(name: string) {
  return GEO_CITIES.find((city) => city.name === name || city.aliases.includes(name))?.short ?? name
}
function formatScore(score: number | null) {
  return score === null || score === undefined || !Number.isFinite(Number(score)) ? '—' : Number(score).toFixed(1)
}
function statusHit(row: ReviewRow) {
  return filter.value === 'all'
    || (filter.value === 'flagged' && !!row.flag)
    || (filter.value === 'passed' && row.status === 'PASSED')
}
const filtered = computed(() => list.value.filter((row) =>
  statusHit(row)
  && (!cityFilter.value || canonicalCity(row.city ?? '') === canonicalCity(cityFilter.value))
  && (!kw.value.trim() || `${row.org} ${row.no}`.toLowerCase().includes(kw.value.trim().toLowerCase()))
))
const cityOptions = computed(() => {
  const keyword = kw.value.trim().toLowerCase()
  return GEO_CITIES.map((city) => ({
    ...city,
    count: list.value.filter((row) => canonicalCity(row.city ?? '') === city.name
      && statusHit(row)
      && (!keyword || `${row.org} ${row.no}`.toLowerCase().includes(keyword))).length
  })).filter((city) => city.count > 0)
})

async function loadTasks() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await request.get('/v1/gov/review/tasks')
    list.value = Array.isArray(res?.data) ? res.data.map((row: ReviewRow) => ({ ...row, flag: row.flag ?? '' })) : []
  } catch (error) {
    list.value = []
    loadError.value = error instanceof Error ? error.message : '初审任务加载失败'
  } finally {
    loading.value = false
  }
}

function onCityChange(value: string) {
  cityFilter.value = value
  router.replace({
    path: '/gov/review',
    query: { ...(value ? { city: value } : {}), ...(filter.value !== 'all' ? { status: filter.value } : {}) }
  })
}
function clearCity() {
  cityFilter.value = ''
  onCityChange('')
}
function goDispatch() {
  detailVisible.value = false
  router.push('/gov/dispatch')
}

async function openDetail(row: ReviewRow) {
  current.value = row
  detailVisible.value = true
  actionError.value = ''
  reason.value = ''
  reasonError.value = ''
  if (!row.flag) return
  reasonLoading.value = true
  try {
    const res = await request.post('/v1/gov/review/reason', { desc: `${row.org} ${row.period}：${row.flag}` })
    reason.value = typeof res?.data?.reason === 'string' ? res.data.reason : ''
    if (!reason.value) throw new Error('后端未返回预警说明')
  } catch (error) {
    reasonError.value = error instanceof Error ? error.message : '预警说明获取失败'
  } finally {
    reasonLoading.value = false
  }
}

async function pass(row: ReviewRow) {
  if (!row.no || passingNo.value) return
  passingNo.value = row.no
  actionError.value = ''
  try {
    await request.post(`/v1/gov/review/${encodeURIComponent(row.no)}/pass`, { comment: '初审通过' })
    ElMessage.success(`${row.org} 初审通过结论已提交`)
    detailVisible.value = false
    await loadTasks()
  } catch (error) {
    actionError.value = error instanceof Error ? error.message : '初审提交失败'
  } finally {
    passingNo.value = ''
  }
}

watch(() => route.query.city, (value) => { cityFilter.value = String(value ?? '') })
watch(() => route.query.status, (value) => {
  filter.value = value === 'warn' || value === 'flagged' ? 'flagged' : value === 'ok' || value === 'passed' ? 'passed' : 'all'
})
onMounted(loadTasks)
</script>

<style scoped lang="scss">
.toolbar { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; }
.load-error { margin-bottom: 14px; }
.warning { color: #d99000; }
.formula-box { background: #f5f8fc; border-radius: 10px; padding: 14px 16px; margin: 14px 0; border: 1px dashed #c9d9e8;
  .fb-title { font-size: 12px; color: var(--qn-text-2); margin-bottom: 6px; }
  .fb-note { font-size: 11.5px; color: var(--qn-text-3); line-height: 1.6; } }
.detail-actions { display: flex; gap: 10px; justify-content: flex-end; flex-wrap: wrap; }
:deep(.el-button.is-link.el-button--primary) { color: #00659a; }
:deep(.el-button.is-link.el-button--warning) { color: #9a5b00; }
:deep(.el-button.is-link.el-button--success) { color: #00795c; }
</style>
