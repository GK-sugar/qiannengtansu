<template>
  <div class="page">
    <template v-if="geo">
      <div class="city-head">
        <div class="ch-left">
          <el-button round class="ghost-btn" @click="goScreen"><el-icon><Back /></el-icon>{{ t('返回态势大屏', 'Back to Big Screen') }}</el-button>
          <el-button round class="ghost-btn" @click="goDashboard">{{ t('省级工作台', 'Provincial Dashboard') }}</el-button>
        </div>
        <div class="ch-main">
          <div class="ch-tag">{{ t('市州专页 · 数据隔离', 'City Detail · Isolated Data') }}</div>
          <h1 class="ch-title">{{ geo.short }}<span v-if="fullName" class="ch-full">{{ fullName }}</span></h1>
          <div class="ch-sub">
            {{ t('纳入监测企业', 'Enterprises') }} {{ formatValue(city?.enterprises) }} {{ t('家', '') }} ｜ {{ t('占全省排放', 'of provincial emissions') }}
            <b>{{ share === null ? '—' : share + '%' }}</b> ｜ {{ t('统计期', 'Period') }} {{ city?.period || '—' }}
          </div>
        </div>
        <div class="ch-badge">
          <svg class="ch-ring" viewBox="0 0 44 44">
            <circle cx="22" cy="22" r="18" fill="none" stroke="rgba(0,181,129,.18)" stroke-width="4" />
            <circle cx="22" cy="22" r="18" fill="none" stroke="#00b581" stroke-width="4" stroke-linecap="round"
              :stroke-dasharray="`${(share ?? 0) * 1.13} 113`" transform="rotate(-90 22 22)" />
          </svg>
          <div class="ch-badge-text"><b>{{ geo.short }}</b><span>{{ t('本页仅含该市数据', 'Only this city') }}</span></div>
        </div>
      </div>

      <el-alert v-if="loadError" type="error" show-icon :closable="false" :title="loadError" class="load-error" />
      <el-empty v-if="!loading && !city" :description="loadError ? t('市州数据加载失败', 'Failed to load city data') : t('该市州暂无排放汇总数据', 'No emission summary')">
        <el-button round type="primary" @click="loadCity">{{ t('重新加载', 'Reload') }}</el-button>
      </el-empty>

      <div v-else v-loading="loading">
        <div class="stat-grid">
          <div v-for="metric in metrics" :key="metric.label" class="metric-card">
            <span class="metric-label">{{ metric.label }}</span>
            <strong>{{ formatValue(metric.value) }}<small>{{ metric.unit }}</small></strong>
            <span class="metric-extra">{{ metric.extra }}</span>
          </div>
        </div>

        <div class="main-grid">
          <div class="page-card">
            <div class="page-card-title"><h3>{{ t('月度排放趋势', 'Monthly Emission Trend') }}</h3><span class="hint">{{ t('真实接口接入后展示', 'When real API ready') }}</span></div>
            <el-empty :description="t('后端尚未提供市级月度趋势数据', 'No monthly trend API yet')" :image-size="90" />
          </div>
          <div class="page-card">
            <div class="page-card-title"><h3>{{ t('行业排放结构', 'Industry Structure') }}</h3><span class="hint">{{ t('真实接口接入后展示', 'When real API ready') }}</span></div>
            <el-empty :description="t('后端尚未提供市级行业结构数据', 'No industry structure API yet')" :image-size="90" />
          </div>
        </div>

        <div class="page-card">
          <div class="page-card-title">
            <h3>{{ t('重点排放企业', 'Top Emitters') }}</h3>
            <span class="hint">{{ t('仅列示', 'Only') }} {{ geo.short }}{{ t('辖区内企业', ' enterprises in scope') }}</span>
          </div>
          <el-table :data="[]" size="small">
            <el-table-column type="index" label="#" width="46" />
            <el-table-column prop="name" :label="t('企业名称', 'Enterprise')" min-width="180" />
            <el-table-column prop="industry" :label="t('所属行业', 'Industry')" width="130" />
            <el-table-column prop="emission" :label="t('排放量 (tCO₂e)', 'Emissions')" width="150" align="right" />
            <el-table-column :label="t('状态', 'Status')" width="100" align="center" />
            <template #empty><EmptyState :title="t('暂无市级企业明细', 'No enterprise data')" :desc="t('后端尚未提供该市州的企业排放明细接口', 'No enterprise detail API yet')" /></template>
          </el-table>
        </div>
      </div>
    </template>

    <el-empty v-else :description="t('未找到该市州', 'City not found')">
      <el-button round type="primary" @click="goScreen">{{ t('返回态势大屏', 'Back to Big Screen') }}</el-button>
    </el-empty>
  </div>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import request from '@/utils/request'
import EmptyState from '@/components/EmptyState.vue'
import { t } from '@/utils/i18n'

interface GeoCity {
  name: string
  short: string
  aliases: string[]
}

interface CityRow {
  name?: string
  value?: number | string
  emission?: number | string
  intensity?: number | string
  warnings?: number | string
  enterprises?: number | string
  period?: string
}

interface ScreenSummary {
  totalEmission?: number | string
}

const route = useRoute()
const router = useRouter()
const loading = ref(false)
const loadError = ref('')
const city = ref<CityRow | null>(null)
const summary = ref<ScreenSummary | null>(null)

// 仅保留行政区划名称与别名，不包含任何演示业务数值。
const GEO_CITIES: GeoCity[] = [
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

const cityName = computed(() => String(route.params.name ?? ''))
const geo = computed(() => GEO_CITIES.find((item) => item.name === cityName.value || item.aliases.includes(cityName.value)) ?? null)
const fullName = computed(() => geo.value && geo.value.name !== geo.value.short + '市' ? geo.value.name : '')

function toNumber(value: unknown): number | null {
  if (value === null || value === undefined || value === '') return null
  const number = Number(value)
  return Number.isFinite(number) ? number : null
}

function formatValue(value: unknown) {
  const number = toNumber(value)
  return number === null ? '—' : number.toLocaleString('zh-CN', { maximumFractionDigits: 4 })
}

const share = computed(() => {
  const emission = toNumber(city.value?.emission ?? city.value?.value)
  const total = toNumber(summary.value?.totalEmission)
  return emission === null || total === null || total <= 0 ? null : Number(((emission / total) * 100).toFixed(1))
})

const metrics = computed(() => [
  { label: t('排放总量', 'Total Emissions'), value: toNumber(city.value?.emission ?? city.value?.value), unit: ' tCO₂e', extra: t('市州接口汇总值', 'City API sum') },
  { label: t('碳强度', 'Carbon Intensity'), value: toNumber(city.value?.intensity), unit: t(' t/万元', ' t/10k CNY'), extra: t('单位工业增加值', 'per 10k CNY industry VA') },
  { label: t('待处置预警', 'Pending Alerts'), value: toNumber(city.value?.warnings), unit: ' 项', extra: t('市级预警字段', 'City alert field') },
  { label: t('纳入企业', 'Enterprises'), value: toNumber(city.value?.enterprises), unit: ' 家', extra: t('市级企业字段', 'City enterprise field') }
])

async function loadCity() {
  const targetCity = geo.value
  if (!targetCity) {
    city.value = null
    return
  }
  loading.value = true
  loadError.value = ''
  const [cityResult, summaryResult] = await Promise.allSettled([
    request.get('/v1/gov/screen/by-city'),
    request.get('/v1/gov/screen/summary')
  ])
  const errors: string[] = []
  if (cityResult.status === 'fulfilled') {
    const rows: CityRow[] = Array.isArray(cityResult.value?.data) ? cityResult.value.data : []
    const row = rows.find((item) => item.name === targetCity.name || targetCity.aliases.includes(item.name ?? ''))
    city.value = row ? { ...row, emission: toNumber(row.emission ?? row.value) ?? undefined } : null
  } else {
    city.value = null
    errors.push(cityResult.reason instanceof Error ? cityResult.reason.message : t('市州排放数据加载失败', 'Failed to load city emissions'))
  }
  if (summaryResult.status === 'fulfilled') {
    summary.value = summaryResult.value?.data ?? null
  } else {
    summary.value = null
    errors.push(summaryResult.reason instanceof Error ? summaryResult.reason.message : t('全省汇总数据加载失败', 'Failed to load summary'))
  }
  loadError.value = errors.join('；')
  loading.value = false
}

function goScreen() { router.push('/gov/big-screen') }
function goDashboard() { router.push('/gov/dashboard') }

watch(cityName, loadCity, { immediate: true })
</script>

<style scoped lang="scss">
.city-head {
  position: relative;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 20px;
  padding: 22px 26px;
  margin-bottom: 16px;
  border-radius: var(--qn-radius);
  border: 1px solid #b7e8d6;
  background:
    radial-gradient(120% 140% at 0% 0%, rgba(0, 181, 129, 0.14), transparent 56%),
    linear-gradient(120deg, #eefbf5, #f7fffb 55%, #eef8ff);
  overflow: hidden;
  &::after {
    content: '';
    position: absolute;
    right: -80px;
    top: -120px;
    width: 280px;
    height: 280px;
    border-radius: 50%;
    border: 1px solid rgba(0, 181, 129, 0.18);
  }
}
.ch-left { display: flex; flex-direction: column; gap: 8px; z-index: 1; }
.ghost-btn { margin-left: 0 !important; background: rgba(255, 255, 255, 0.8); border-color: #cde9dd; color: #157a5f; }
.ch-main { flex: 1; z-index: 1; }
.ch-tag { display: inline-block; font-size: 11px; font-weight: 700; letter-spacing: 2px; color: #008560; background: rgba(0, 181, 129, 0.1); padding: 3px 10px; border-radius: 999px; }
.ch-title { margin: 8px 0 4px; font-size: 26px; color: #064a3a; display: flex; align-items: baseline; gap: 10px;
  .ch-full { font-size: 13px; font-weight: 500; color: #2f6f5e; } }
.ch-sub { font-size: 12.5px; color: #2f6f5e;
  b { color: #008560; font-size: 14px; } }
.ch-badge { display: flex; align-items: center; gap: 10px; z-index: 1;
  .ch-ring { width: 54px; height: 54px; }
  .ch-badge-text { display: flex; flex-direction: column;
    b { font-size: 15px; color: #064a3a; }
    span { font-size: 11px; color: #2f6f5e; } } }
.load-error { margin-bottom: 16px; }
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; margin-bottom: 16px; }
.metric-card { display: flex; flex-direction: column; gap: 7px; padding: 20px; border: 1px solid var(--qn-border); border-radius: var(--qn-radius); background: var(--qn-card); box-shadow: var(--qn-shadow);
  .metric-label { font-size: 13px; color: var(--qn-text-2); }
  strong { font-size: 25px; color: var(--qn-text); font-variant-numeric: tabular-nums;
    small { font-size: 12px; font-weight: 500; color: var(--qn-text-3); } }
  .metric-extra { font-size: 11.5px; color: var(--qn-text-3); } }
.main-grid { display: grid; grid-template-columns: 3fr 2fr; gap: 16px; margin-bottom: 16px; }
.hint { font-size: 11.5px; color: var(--qn-text-3); }
@media (max-width: 1100px) {
  .stat-grid { grid-template-columns: 1fr 1fr; }
  .main-grid { grid-template-columns: 1fr; }
  .ch-badge { display: none; }
}
</style>
