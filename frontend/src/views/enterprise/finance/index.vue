<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">绿色金融</div>
      <div class="sub">基于历史核算与申报记录计算碳数据信誉分（F7），联动预授信额度（F8），输出金融机构可读的申请单</div>
    </div>

    <el-alert v-if="loadError" type="error" :closable="false" show-icon :title="loadError" class="load-error" />

    <div class="fin-grid">
      <!-- 信誉分 -->
      <div class="page-card score-card">
        <el-empty v-if="!profileLoaded" description="暂无信誉画像" />
        <template v-else>
          <div class="score-ring" :style="{ '--p': profile.score }">
            <div class="ring-num">{{ profile.score }}</div>
            <div class="ring-label">综合信誉分</div>
          </div>
          <div class="score-meta">
            <div class="level">评级 <b class="A">{{ profile.level }}</b> · {{ profile.trait }}</div>
            <div class="level-sub">基于 {{ profile.historyCount }} 条活动数据 · 关联护照 {{ profile.applyCount }} 本</div>
            <el-button type="primary" round @click="applyVisible = true">申请授信</el-button>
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
        <div class="page-card-title"><h3>企业碳能力雷达</h3><el-tag size="small" round :title="formulaHint('F7')">F7 指标</el-tag></div>
        <div ref="radarRef" class="chart-box"></div>
        <div v-if="!profileLoaded" class="chart-empty">暂无信誉数据</div>
        <div class="formula-note">S = 40×A + 25×B + 20×C + 15×D，指标来自后端实时测算</div>
      </div>

      <!-- 预授信 -->
      <div class="page-card credit-card">
        <div class="page-card-title"><h3>预授信额度（F8）</h3><span class="f-hint" :title="formulaHint('F8')">?</span></div>
        <el-empty v-if="!profileLoaded" description="暂无预授信测算" />
        <template v-else>
          <div class="credit-num">￥<b>{{ fmtWan(profile.creditQuotaWan) }}</b> 万</div>
          <div class="credit-sub">Q = Q基准({{ fmtWan(profile.baseQuotaWan) }}万) × k等级({{ profile.levelCoefficient }})，{{ profile.level }} 级系数 {{ profile.levelCoefficient }}</div>
          <el-descriptions :column="1" size="small" border>
            <el-descriptions-item label="基准额度">{{ fmtWan(profile.baseQuotaWan) }} 万元</el-descriptions-item>
            <el-descriptions-item label="等级系数 k">{{ profile.levelCoefficient }}（{{ profile.level }} 级）</el-descriptions-item>
            <el-descriptions-item label="测算时间">{{ profile.calcTime || '—' }}</el-descriptions-item>
          </el-descriptions>
        </template>
      </div>
    </div>

    <!-- 授信申请单 -->
    <el-dialog v-model="applyVisible" title="绿色金融授信申请单" width="620px">
      <el-form label-width="100px" label-position="left" class="apply-form">
        <el-form-item label="合作机构"><el-input v-model="bankName" placeholder="请输入金融机构名称" /></el-form-item>
        <el-form-item label="申请用途"><el-input v-model="purpose" placeholder="请输入资金用途" /></el-form-item>
      </el-form>
      <div class="app-preview">
        <div class="ap-head"><img src="@/assets/logo/logo.svg" style="width:30px" /><b>碳数据信誉与预授信申请单</b></div>
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="信誉分 S">{{ profile.score }}（{{ profile.level }} 级）</el-descriptions-item>
          <el-descriptions-item label="预授信额度">{{ fmtWan(profile.creditQuotaWan) }} 万元</el-descriptions-item>
          <el-descriptions-item label="活动数据量">{{ profile.historyCount }} 条</el-descriptions-item>
          <el-descriptions-item label="测算时间">{{ profile.calcTime || '—' }}</el-descriptions-item>
        </el-descriptions>
        <div class="ap-note">本单由黔能碳溯平台依据后端 F7/F8 测算结果生成，仅供金融机构参考授信，不构成信用承诺。</div>
      </div>
      <template #footer>
        <el-button @click="applyVisible = false">关闭</el-button>
        <el-button type="primary" :loading="applying" @click="submitApply">提交给金融机构</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import * as echarts from 'echarts'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import { formulaHint } from '@/utils/formulas'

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

const traitMap: Record<string, string> = { AAA: '卓越', AA: '稳健', A: '良好', B: '待提升' }
const emptyProfile: FinanceProfile = {
  score: 0,
  level: '—',
  trait: '暂无数据',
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

const fmtWan = (n?: number) => Number(n || 0).toLocaleString('zh-CN')
const detailRows = computed(() => {
  const d = profile.value.detail
  return [
    { label: '数据完整度 A（40%）', value: d['数据完整度'] ?? 0, color: '#00b581' },
    { label: '及时提交率 B（25%）', value: d['及时提交率'] ?? 0, color: '#00d1ff' },
    { label: '核算稳定性 C（20%）', value: d['核算稳定性'] ?? 0, color: '#a06bff' },
    { label: '历史合规 D（15%）', value: d['历史合规'] ?? 0, color: '#ffb020' }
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
      loadError.value = '后端未返回信誉画像'
      return
    }
    profile.value = {
      score: Number(d.score ?? 0),
      level: String(d.level ?? '—'),
      trait: traitMap[d.level] ?? '暂无评级',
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
    loadError.value = '信誉画像加载失败：' + (e?.message || '请稍后重试')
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
        { name: '数据完整度', max: 100 },
        { name: '及时提交率', max: 100 },
        { name: '核算稳定性', max: 100 },
        { name: '历史合规', max: 100 },
        { name: '流程数字化', max: 100 },
        { name: '协同参与度', max: 100 }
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
        { value: radarValues(), name: '本企业', areaStyle: { color: 'rgba(0,181,129,0.28)' }, itemStyle: { color: '#00b581' }, lineStyle: { color: '#00b581' } }
      ]
    }] : []
  })
}
const resize = () => radar?.resize()
onMounted(async () => {
  await loadProfile()
  renderRadar()
  window.addEventListener('resize', resize)
})
onBeforeUnmount(() => { window.removeEventListener('resize', resize); radar?.dispose() })

async function submitApply() {
  if (!profileLoaded.value) {
    ElMessage.warning('暂无信誉画像，无法提交授信申请')
    return
  }
  if (!bankName.value.trim() || !purpose.value.trim()) {
    ElMessage.warning('请填写合作机构与申请用途')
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
      ElMessage.success('申请单 ' + res.data.applyNo + ' 已提交至合作金融机构')
      applyVisible.value = false
      await loadProfile()
      renderRadar()
    } else {
      ElMessage.error(res?.message || '提交失败')
    }
  } catch (e: any) { ElMessage.error('提交失败：' + (e?.message || '请稍后重试')) }
  finally { applying.value = false }
}
</script>

<style scoped lang="scss">
.fin-grid { display: grid; grid-template-columns: 5fr 5fr 4fr; gap: 16px; align-items: stretch; }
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