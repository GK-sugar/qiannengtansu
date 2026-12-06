<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('智能初审台', 'Smart Review Console') }}</div>
      <div class="sub">{{ t('对企业核算任务进行初审；任务、评分、预警说明和通过结论均来自后端接口', 'Preliminary review for enterprise tasks; all from backend') }}</div>
    </div>

    <el-alert v-if="loadError" type="error" show-icon :closable="false" :title="loadError" class="load-error" />

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('待初审清单', 'Pending Review List') }}（{{ total }} {{ t('家', '') }}）</h3>
        <div class="toolbar">
          <el-select v-if="cityOptions.length" v-model="cityFilter" size="small" :placeholder="t('全部市州', 'All Cities')" style="width: 150px" @change="onCityChange">
            <el-option :label="t('全部市州', 'All Cities')" value="" />
            <el-option v-for="c in cityOptions" :key="c.name" :label="c.short" :value="c.name" />
          </el-select>
          <el-button v-if="cityFilter" link type="primary" size="small" @click="clearCity">{{ t('清除市州筛选', 'Clear city filter') }}</el-button>
          <el-radio-group v-model="filter" size="small">
            <el-radio-button value="all">{{ t('全部', 'All') }}</el-radio-button>
            <el-radio-button value="flagged">{{ t('有预警', 'Flagged') }}</el-radio-button>
            <el-radio-button value="passed">{{ t('已通过', 'Passed') }}</el-radio-button>
          </el-radio-group>
          <el-input v-model="kw" :placeholder="t('搜索企业 / 任务号', 'Search org / task')" clearable style="width: 190px" size="small" :prefix-icon="Search" />
          <el-button size="small" :loading="loading" @click="loadTasks">{{ t('刷新', 'Refresh') }}</el-button>
        </div>
      </div>

      <el-table :data="list" size="small" highlight-current-row v-loading="loading">
        <el-table-column prop="no" :label="t('任务编号', 'Task No.')" width="145" />
        <el-table-column prop="org" :label="t('企业', 'Enterprise')" min-width="190" />
        <el-table-column :label="t('所属市州', 'City')" width="120">
          <template #default="{ row }">{{ row.city ? cityShort(row.city) : '—' }}</template>
        </el-table-column>
        <el-table-column prop="period" :label="t('核算期', 'Period')" width="100" />
        <el-table-column prop="score" :label="t('评分', 'Score')" width="90" sortable>
          <template #default="{ row }">{{ formatScore(row.score) }}</template>
        </el-table-column>
        <el-table-column prop="flag" :label="t('预警说明', 'Warning Note')" min-width="200">
          <template #default="{ row }"><span :class="{ warning: row.flag }">{{ row.flag || '—' }}</span></template>
        </el-table-column>
        <el-table-column :label="t('状态', 'Status')" width="100">
          <template #default="{ row }"><el-tag size="small" round :type="$tag('VERIFY_CONCLUSION', row.status)">{{ $dict('VERIFY_CONCLUSION', row.status) }}</el-tag></template>
        </el-table-column>
        <el-table-column :label="t('操作', 'Actions')" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">{{ t('审查', 'Review') }}</el-button>
            <el-button v-if="row.status === 'PENDING' || row.status === 'ALERT'" link type="success" size="small" :loading="passingNo === row.no" @click="pass(row)">{{ t('通过', 'Approve') }}</el-button>
            <el-button v-else-if="row.flag" link type="warning" size="small" @click="goDispatch">{{ t('去派单', 'Dispatch') }}</el-button>
          </template>
        </el-table-column>
        <template #empty><EmptyState :title="t('暂无初审任务', 'No review tasks')" :desc="t('后端接口未返回待初审核算任务', 'Backend did not return pending tasks')" /></template>
      </el-table>
      <el-pagination v-if="total > pageSize" class="pagination" layout="total, prev, pager, next"
                     :total="total" :current-page="page" :page-size="pageSize"
                     @current-change="onPageChange" />
    </div>

    <el-dialog v-model="detailVisible" :title="t('智能初审详情', 'Review Detail')" width="min(720px, 94vw)" align-center append-to-body class="review-detail-dialog">
      <template v-if="current">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item :label="t('任务编号', 'Task No.')">{{ current.no }}</el-descriptions-item>
          <el-descriptions-item :label="t('企业', 'Enterprise')">{{ current.org }}</el-descriptions-item>
          <el-descriptions-item :label="t('所属市州', 'City')">{{ current.city ? cityShort(current.city) : '—' }}</el-descriptions-item>
          <el-descriptions-item :label="t('核算期', 'Period')">{{ current.period }}</el-descriptions-item>
          <el-descriptions-item :label="t('评分', 'Score')">{{ formatScore(current.score) }}</el-descriptions-item>
          <el-descriptions-item :label="t('状态', 'Status')">{{ $dict('VERIFY_CONCLUSION', current.status) }}</el-descriptions-item>
          <el-descriptions-item :label="t('预警说明', 'Warning Note')" :span="2">{{ current.flag || t('后端未返回预警说明', 'No warning note from backend') }}</el-descriptions-item>
        </el-descriptions>
        <div class="formula-box">
          <div class="fb-title">F6 {{ t('波动率判定', 'Volatility Check') }}</div>
          <div class="fb-note">{{ current.scoreNote || t('评分按本期与上一期活动数据逐项波动率计算：波动未超 ±20% 的项计为合规，评分为合规项占比；无历史基准时显示 —。', 'Score = share of activity indicators within the ±20% F6 threshold; “—” when no baseline data exists.') }}</div>
        </div>
        <el-alert v-if="reasonLoading" type="info" show-icon :closable="false" :title="t('正在获取后端预警说明…', 'Fetching backend warning…')" />
        <el-alert v-else-if="reasonError" type="error" show-icon :closable="false" :title="reasonError" />
        <el-alert v-else-if="reason" type="warning" show-icon :closable="false" :title="reason" />
        <el-alert v-if="actionError" type="error" show-icon :closable="false" :title="actionError" />
      </template>
      <template #footer>
        <div v-if="current" class="detail-actions">
          <el-button type="success" :loading="passingNo === current.no" :disabled="current.status !== 'PENDING' && current.status !== 'ALERT'" @click="pass(current)">{{ t('初审通过', 'Approve') }}</el-button>
          <el-button v-if="current.flag" type="warning" plain @click="goDispatch">{{ t('前往核查派单', 'Go to dispatch') }}</el-button>
          <el-button @click="detailVisible = false">{{ t('关闭', 'Close') }}</el-button>
        </div>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import request from '@/utils/request'
import EmptyState from '@/components/EmptyState.vue'
import { t } from '@/utils/i18n'

interface ReviewRow {
  no: string
  org: string
  period: string
  score: number | null
  scoreNote?: string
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
const page = ref(1)
const pageSize = ref(20)
const total = ref(0)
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

function cityShort(name: string) {
  return GEO_CITIES.find((city) => city.name === name || city.aliases.includes(name))?.short ?? name
}
function formatScore(score: number | null) {
  return score === null || score === undefined || !Number.isFinite(Number(score)) ? '—' : Number(score).toFixed(1)
}
const cityOptions = GEO_CITIES

async function loadTasks() {
  loading.value = true
  loadError.value = ''
  try {
    const res: any = await request.get('/v1/gov/review/tasks', {
      params: {
        page: page.value,
        size: pageSize.value,
        city: cityFilter.value || undefined,
        filter: filter.value === 'all' ? undefined : filter.value,
        kw: kw.value.trim() || undefined
      }
    })
    const rows = Array.isArray(res?.data) ? res.data : []
    list.value = rows.map((row: ReviewRow) => ({ ...row, flag: row.flag ?? '' }))
    total.value = Number(res?.total ?? rows.length)
  } catch (error) {
    list.value = []
    total.value = 0
    loadError.value = error instanceof Error ? error.message : t('初审任务加载失败', 'Failed to load tasks')
  } finally {
    loading.value = false
  }
}

function onPageChange(next: number) {
  page.value = next
  void loadTasks()
}

let kwTimer: number | undefined
watch([filter, cityFilter], () => {
  page.value = 1
  void loadTasks()
})
watch(kw, () => {
  if (kwTimer) window.clearTimeout(kwTimer)
  kwTimer = window.setTimeout(() => {
    page.value = 1
    void loadTasks()
  }, 300)
})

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
    if (!reason.value) throw new Error(t('后端未返回预警说明', 'No warning from backend'))
  } catch (error) {
    reasonError.value = error instanceof Error ? error.message : t('预警说明获取失败', 'Failed to get warning')
  } finally {
    reasonLoading.value = false
  }
}

async function pass(row: ReviewRow) {
  if (!row.no || passingNo.value) return
  passingNo.value = row.no
  actionError.value = ''
  try {
    await request.post(`/v1/gov/review/${encodeURIComponent(row.no)}/pass`, { comment: t('初审通过', 'Preliminary pass') })
    ElMessage.success(row.org + t(' 初审通过结论已提交', ' pass submitted'))
    detailVisible.value = false
    if (list.value.length <= 1 && page.value > 1) page.value--
    await loadTasks()
  } catch (error) {
    actionError.value = error instanceof Error ? error.message : t('初审提交失败', 'Failed to submit')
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
.pagination { margin-top: 14px; justify-content: flex-end; }
</style>
