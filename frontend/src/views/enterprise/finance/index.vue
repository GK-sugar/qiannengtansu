<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('绿色金融', 'Green Finance') }}</div>
      <div class="sub">{{ t('基于历史核算与申报记录计算碳数据信誉分（F7），联动预授信额度（F8），输出金融机构可读的申请单', 'Calculate carbon data credit score (F7) from historical data, link to pre-credit quota (F8), and generate bank-ready application') }}</div>
    </div>

    <el-alert v-if="loadError" type="error" :closable="false" show-icon :title="loadError" class="load-error" />

    <div class="fin-grid">
      <!-- 信誉分 -->
      <div class="page-card score-card">
        <el-empty v-if="!profileLoaded" :description="t('暂无信誉画像', 'No credit profile')" />
        <template v-else>
          <div class="score-ring" :style="{ '--p': profile.score }">
            <div class="ring-num">{{ profile.score }}</div>
            <div class="ring-label">{{ t('综合信誉分', 'Overall Credit Score') }}</div>
          </div>
          <div class="score-meta">
            <div class="level">{{ t('评级 ', 'Rating ') }}<b class="A">{{ profile.level }}</b> · {{ traitLabel(profile.level) }}</div>
            <div class="level-sub">{{ t('基于 ', 'Based on ') }}{{ profile.historyCount }}{{ t(' 条活动数据 · 关联护照 ', ' activity records · Passports ') }}{{ profile.applyCount }}</div>
            <el-button type="primary" round @click="applyVisible = true">{{ t('申请授信', 'Apply for Credit') }}</el-button>
          </div>
          <div class="detail-row">
            <div v-for="d in detailRows" :key="d.label" class="dr-item">
              <span class="dr-name">{{ d.label }}</span>
              <el-progress :percentage="d.value" :stroke-width="8" :color="d.color" />
            </div>
          </div>
        </template>
      </div>

      <!-- 雷达图 -->
      <div class="page-card">
        <div class="page-card-title"><h3>{{ t('企业碳能力雷达', 'Carbon Capability Radar') }}</h3><el-tag size="small" round :title="formulaHint('F7')">F7 {{ t('指标', 'Metric') }}</el-tag></div>
        <div ref="radarRef" class="chart-box"></div>
        <div v-if="!profileLoaded" class="chart-empty">{{ t('暂无信誉数据', 'No credit data') }}</div>
        <div class="formula-note">S = 40×A + 25×B + 20×C + 15×D，{{ t('指标来自后端实时测算', 'Metrics from backend real-time calculation') }}</div>
      </div>

      <!-- 预授信 -->
      <div class="page-card credit-card">
        <div class="page-card-title"><h3>{{ t('预授信额度（F8）', 'Pre-credit Quota (F8)') }}</h3><span class="f-hint" :title="formulaHint('F8')">?</span></div>
        <el-empty v-if="!profileLoaded" :description="t('暂无预授信测算', 'No pre-credit available')" />
        <template v-else>
          <div class="credit-num">￥<b>{{ fmtWan(profile.creditQuotaWan) }}</b> {{ t('万', '10k') }}</div>
          <div class="credit-sub">Q = {{ t('基准(', 'Base ') }}{{ fmtWan(profile.baseQuotaWan) }}{{ t('万) × k(', '10k) × k(') }}{{ profile.levelCoefficient }}，{{ profile.level }} {{ t('级系数', ' level coefficient') }} {{ profile.levelCoefficient }}</div>
          <el-descriptions :column="1" size="small" border>
            <el-descriptions-item :label="t('基准额度', 'Base Quota')">{{ fmtWan(profile.baseQuotaWan) }} {{ t('万元', '10k CNY') }}</el-descriptions-item>
            <el-descriptions-item :label="t('等级系数 k', 'Level Coefficient k')">{{ profile.levelCoefficient }}（{{ profile.level }}{{ t(' 级', ' level') }}）</el-descriptions-item>
            <el-descriptions-item :label="t('测算时间', 'Calc Time')">{{ profile.calcTime || '—' }}</el-descriptions-item>
          </el-descriptions>
        </template>
      </div>
    </div>

    <!-- 授信申请记录 -->
    <div class="page-card apps-card">
      <div class="page-card-title">
        <h3>{{ t('授信申请记录', 'Credit Applications') }}</h3>
        <el-button size="small" :loading="appsLoading" @click="loadApplications">{{ t('刷新', 'Refresh') }}</el-button>
      </div>
      <el-table :data="applications" size="small" stripe v-loading="appsLoading" :empty-text="t('暂无授信申请', 'No applications')">
        <el-table-column prop="applyNo" :label="t('申请编号', 'Application No.')" min-width="170" />
        <el-table-column prop="bankName" :label="t('合作机构', 'Bank')" min-width="150" />
        <el-table-column :label="t('申请额度(万元)', 'Applied (10k)')" width="130" align="right">
          <template #default="{ row }">{{ fmtWan(row.applyQuota) }}</template>
        </el-table-column>
        <el-table-column :label="t('批复额度(万元)', 'Approved (10k)')" width="130" align="right">
          <template #default="{ row }">{{ row.approvedQuota == null ? '—' : fmtWan(row.approvedQuota) }}</template>
        </el-table-column>
        <el-table-column prop="purpose" :label="t('用途', 'Purpose')" min-width="120" show-overflow-tooltip />
        <el-table-column :label="t('状态', 'Status')" width="100">
          <template #default="{ row }">
            <el-tooltip v-if="row.reviewComment" :content="row.reviewComment" placement="top">
              <el-tag size="small" :type="statusTagType('FIN_APPLY_STATUS', row.status)">{{ dictLabel('FIN_APPLY_STATUS', row.status) }}</el-tag>
            </el-tooltip>
            <el-tag v-else size="small" :type="statusTagType('FIN_APPLY_STATUS', row.status)">{{ dictLabel('FIN_APPLY_STATUS', row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('审批时间', 'Reviewed At')" width="160">
          <template #default="{ row }">{{ row.reviewTime ? String(row.reviewTime).replace('T', ' ').slice(0, 19) : '—' }}</template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 授信申请单 -->
    <el-dialog v-model="applyVisible" :title="t('绿色金融授信申请单', 'Green Finance Credit Application')" width="620px">
      <el-form label-width="100px" label-position="left" class="apply-form">
        <el-form-item :label="t('合作机构', 'Partner Bank')"><el-input v-model="bankName" :placeholder="t('请输入金融机构名称', 'Enter bank name')" /></el-form-item>
        <el-form-item :label="t('申请用途', 'Purpose')"><el-input v-model="purpose" :placeholder="t('请输入资金用途', 'Enter purpose')" /></el-form-item>
      </el-form>
      <div class="app-preview">
        <div class="ap-head"><img src="@/assets/logo/logo.svg" style="width:30px" alt="" /><b>{{ t('碳数据信誉与预授信申请单', 'Carbon Credit & Pre-Credit Application') }}</b></div>
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item :label="t('信誉分 S', 'Credit Score S')">{{ profile.score }}（{{ profile.level }}{{ t(' 级', ' level') }}）</el-descriptions-item>
          <el-descriptions-item :label="t('预授信额度', 'Pre-credit')">{{ fmtWan(profile.creditQuotaWan) }} {{ t('万元', '10k CNY') }}</el-descriptions-item>
          <el-descriptions-item :label="t('活动数据量', 'Activity Records')">{{ profile.historyCount }}{{ t(' 条', '') }}</el-descriptions-item>
          <el-descriptions-item :label="t('测算时间', 'Calc Time')">{{ profile.calcTime || '—' }}</el-descriptions-item>
        </el-descriptions>
        <div class="ap-note">{{ t('本单由黔能碳溯平台依据后端 F7/F8 测算结果生成，仅供金融机构参考授信，不构成信用承诺。', 'Generated by Qianneng Carbon Trace platform based on backend F7/F8. For bank reference only, not a credit commitment.') }}</div>
      </div>
      <template #footer>
        <el-button @click="applyVisible = false">{{ t('关闭', 'Close') }}</el-button>
        <el-button type="primary" :loading="applying" @click="submitApply">{{ t('提交给金融机构', 'Submit to Bank') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import { formulaHint } from '@/utils/formulas'
import { locale, t } from '@/utils/i18n'
import { dictLabel, statusTagType } from '@/utils/statusDict'

interface FinanceProfile {
  score: number
  level: string
  trait: string
  creditQuotaWan: number
  baseQuotaWan: number
  levelCoefficient: number
  historyCount: number
  applyCount: number
  calcTime?: string
  detail: Record<string, number>
  radar: Record<string, number>
}

function traitLabel(level: string) {
  const map: Record<string, string> = { AAA: t('卓越', 'Excellent'), AA: t('稳健', 'Stable'), A: t('良好', 'Good'), B: t('待提升', 'Needs Improvement') }
  return map[level] ?? t('暂无评级', 'No rating')
}
const emptyProfile: FinanceProfile = {
  score: 0,
  level: '—',
  trait: t('暂无数据', 'No data'),
  creditQuotaWan: 0,
  baseQuotaWan: 0,
  levelCoefficient: 0,
  historyCount: 0,
  applyCount: 0,
  detail: {},
  radar: {}
}

const applyVisible = ref(false)
const applying = ref(false)
const profile = ref<FinanceProfile>({ ...emptyProfile })
const profileLoaded = ref(false)
const loadError = ref('')
const bankName = ref('')
const purpose = ref('')
const radarRef = ref<HTMLElement>()
let radar: echarts.ECharts | null = null

interface FinanceApplication {
  id: number
  applyNo: string
  bankName?: string
  applyQuota?: number
  approvedQuota?: number | null
  purpose?: string
  status: string
  reviewComment?: string
  reviewTime?: string
}
const applications = ref<FinanceApplication[]>([])
const appsLoading = ref(false)

async function loadApplications() {
  appsLoading.value = true
  try {
    const res = await request.get('/v1/enterprise/finance/applications') as { data?: FinanceApplication[] }
    applications.value = Array.isArray(res?.data) ? res.data : []
  } catch {
    applications.value = []
  } finally {
    appsLoading.value = false
  }
}

const fmtWan = (n?: number) => Number(n || 0).toLocaleString()
const detailRows = computed(() => {
  const d = profile.value.detail
  return [
    { label: t('数据完整度 A（40%）', 'Data Completeness A (40%)'), value: d['数据完整度'] ?? 0, color: '#00b581' },
    { label: t('及时提交率 B（25%）', 'Timeliness B (25%)'), value: d['及时提交率'] ?? 0, color: '#00d1ff' },
    { label: t('核算稳定性 C（20%）', 'Accounting Stability C (20%)'), value: d['核算稳定性'] ?? 0, color: '#a06bff' },
    { label: t('历史合规 D（15%）', 'Compliance D (15%)'), value: d['历史合规'] ?? 0, color: '#ffb020' }
  ]
})

function radarValues(): number[] {
  const d = profile.value.detail
  const r = profile.value.radar
  const completeness = d['数据完整度'] ?? r['数据质量'] ?? 0
  const timeliness = d['及时提交率'] ?? 0
  return [
    completeness,
    timeliness,
    d['核算稳定性'] ?? r['减排绩效'] ?? 0,
    d['历史合规'] ?? r['合规'] ?? 0,
    Math.round((completeness + timeliness) / 2),
    r['履约'] ?? 0
  ]
}

async function loadProfile() {
  loadError.value = ''
  profileLoaded.value = false
  try {
    const res: any = await request.get('/v1/enterprise/finance/profile')
    const d = res?.data
    if (res?.code !== 0 || !d) {
      profile.value = { ...emptyProfile }
      loadError.value = t('后端未返回信誉画像', 'Backend did not return profile')
      return
    }
    profile.value = {
      score: Number(d.score ?? 0),
      level: String(d.level ?? '—'),
      trait: traitLabel(String(d.level ?? '')),
      creditQuotaWan: Number(d.creditQuotaWan ?? 0),
      baseQuotaWan: Number(d.baseQuotaWan ?? 0),
      levelCoefficient: Number(d.levelCoefficient ?? 0),
      historyCount: Number(d.historyCount ?? 0),
      applyCount: Number(d.applyCount ?? 0),
      calcTime: d.calcTime ? String(d.calcTime) : '',
      detail: d.detail ?? {},
      radar: d.radar ?? {}
    }
    profileLoaded.value = true
  } catch (e: any) {
    profile.value = { ...emptyProfile }
    loadError.value = t('信誉画像加载失败：', 'Failed to load profile: ') + (e?.message || t('请稍后重试', 'Please try again later'))
  }
}

function renderRadar() {
  if (!radarRef.value) return
  if (!radar) radar = echarts.init(radarRef.value)
  radar.setOption({
    tooltip: {},
    legend: { bottom: 0, textStyle: { color: '#5c6b82' } },
    radar: {
      indicator: [
        { name: t('数据完整度', 'Data Completeness'), max: 100 },
        { name: t('及时提交率', 'Timeliness'), max: 100 },
        { name: t('核算稳定性', 'Accounting Stability'), max: 100 },
        { name: t('历史合规', 'Compliance'), max: 100 },
        { name: t('流程数字化', 'Digitalization'), max: 100 },
        { name: t('协同参与度', 'Collaboration'), max: 100 }
      ],
      radius: '62%',
      axisName: { color: '#5c6b82' },
      splitArea: { areaStyle: { color: ['#f7fafc', '#eef4f9'] } },
      splitLine: { lineStyle: { color: '#dbe6f0' } },
      axisLine: { lineStyle: { color: '#dbe6f0' } }
    },
    series: profileLoaded.value ? [{
      type: 'radar',
      data: [
        { value: radarValues(), name: t('本企业', 'This Enterprise'), areaStyle: { color: 'rgba(0,181,129,0.28)' }, itemStyle: { color: '#00b581' }, lineStyle: { color: '#00b581' } }
      ]
    }] : []
  })
}
const resize = () => radar?.resize()
watch(locale, () => { renderRadar() })

onMounted(async () => {
  await Promise.all([loadProfile(), loadApplications()])
  renderRadar()
  window.addEventListener('resize', resize)
})
onBeforeUnmount(() => { window.removeEventListener('resize', resize); radar?.dispose() })

async function submitApply() {
  if (!profileLoaded.value) {
    ElMessage.warning(t('暂无信誉画像，无法提交授信申请', 'No credit profile, cannot submit'))
    return
  }
  if (!bankName.value.trim() || !purpose.value.trim()) {
    ElMessage.warning(t('请填写合作机构与申请用途', 'Enter bank and purpose'))
    return
  }
  applying.value = true
  try {
    const res: any = await request.post('/v1/enterprise/finance/apply', {
      bankName: bankName.value.trim(),
      applyQuota: profile.value.creditQuotaWan,
      purpose: purpose.value.trim()
    })
    if (res?.code === 0 && res.data?.applyNo) {
      ElMessage.success(t('申请单 ', 'Application ') + res.data.applyNo + t(' 已提交至合作金融机构', ' submitted to bank'))
      applyVisible.value = false
      await Promise.all([loadProfile(), loadApplications()])
      renderRadar()
    } else {
      ElMessage.error(res?.message || t('提交失败', 'Submission failed'))
    }
  } catch (e: any) { ElMessage.error(t('提交失败：', 'Failed to submit: ') + (e?.message || t('请稍后重试', 'Please try again later'))) }
  finally { applying.value = false }
}
</script>

<style scoped lang="scss">
.fin-grid { display: grid; grid-template-columns: 5fr 5fr 4fr; gap: 16px; align-items: stretch; }
.apps-card { margin-top: 16px; }
.score-card { display: grid; grid-template-columns: 130px 1fr; gap: 16px; align-items: center; }
.score-ring {
  width: 130px; height: 130px; border-radius: 50%;
  background: conic-gradient(#00b581 calc(var(--p) * 1%), #e8eef5 0);
  display: flex; flex-direction: column; align-items: center; justify-content: center; position: relative;
  &::before { content: ''; position: absolute; inset: 10px; border-radius: 50%; background: #fff; }
  .ring-num { position: relative; font-size: 30px; font-weight: 800; color: var(--qn-text); }
  .ring-label { position: relative; font-size: 11px; color: var(--qn-text-3); }
}
.score-meta { .level { font-size: 15px; color: var(--qn-text-2); margin-bottom: 4px; b { font-size: 22px; color: var(--qn-primary); margin: 0 4px; } }
  .level-sub { font-size: 12px; color: var(--qn-text-3); margin-bottom: 14px; } }
.detail-row { grid-column: 1 / -1; display: grid; grid-template-columns: 1fr 1fr; gap: 6px 20px;
  .dr-name { display: block; font-size: 12px; color: var(--qn-text-2); margin-bottom: 4px; } }
.chart-box { height: 300px; position: relative; }
.chart-empty { position: absolute; inset: 0; display: grid; place-items: center; color: var(--qn-text-3); font-size: 12px; pointer-events: none; }
.load-error { margin-bottom: 16px; }
.apply-form { margin-bottom: 14px; }
.score-card :deep(.el-empty), .credit-card :deep(.el-empty) { grid-column: 1 / -1; margin: auto; }
.formula-note { text-align: center; font-size: 11.5px; color: var(--qn-text-3); background: #f5f8fb; border-radius: 8px; padding: 8px; margin-top: 6px; }
.credit-card .credit-num { font-size: 14px; color: var(--qn-text-2); margin: 8px 0 4px; b { font-size: 34px; color: var(--qn-primary); margin: 0 4px; font-variant-numeric: tabular-nums; } }
.credit-sub { font-size: 11.5px; color: var(--qn-text-3); margin-bottom: 14px; }
.hash-line { font-family: monospace; font-size: 11px; word-break: break-all; }
.ap-head { display: flex; align-items: center; gap: 10px; font-size: 15px; color: var(--qn-text); margin-bottom: 14px; }
.ap-note { margin-top: 12px; font-size: 11.5px; color: var(--qn-text-3); }
.f-hint { display: inline-flex; align-items: center; justify-content: center; width: 16px; height: 16px; margin-left: 6px;
  border-radius: 50%; border: 1px solid #cbd5e1; color: #64748b; font-size: 11px; cursor: help; }
@media (max-width: 1200px) { .fin-grid { grid-template-columns: 1fr; } }
</style>
