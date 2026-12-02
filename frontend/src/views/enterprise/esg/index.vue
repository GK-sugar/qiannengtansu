<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">ESG 披露框架</div>
      <div class="sub">环境（E）· 社会（S）· 治理（G）三栏指标均由业务表实时聚合，无静态演示值；缺失维度如实标注不可用</div>
    </div>

    <el-alert v-if="loadError" type="error" :closable="false" show-icon :title="loadError" class="load-error" />

    <div class="page-card">
      <div class="esg-head">
        <el-radio-group v-model="esgTab">
          <el-radio-button value="E">E · 环境 Environment</el-radio-button>
          <el-radio-button value="S">S · 社会 Social</el-radio-button>
          <el-radio-button value="G">G · 治理 Governance</el-radio-button>
        </el-radio-group>
        <el-select v-model="year" style="width: 120px" @change="load">
          <el-option v-for="y in years" :key="y" :label="y + ' 年'" :value="y" />
        </el-select>
      </div>

      <!-- E 环境 -->
      <template v-if="esgTab === 'E'">
        <el-empty v-if="!data.E?.available" description="本年度暂无活动数据，无法生成环境维度披露" :image-size="80" />
        <template v-else>
          <div class="stat-grid">
            <div class="mini-card"><div class="k">年度排放总量</div><div class="v">{{ fmt(data.E.yearEmission) }}<i> tCO₂e</i></div></div>
            <div class="mini-card"><div class="k">范围一 · 直接排放</div><div class="v">{{ fmt(scopeVal('范围1')) }}<i> tCO₂e</i></div></div>
            <div class="mini-card"><div class="k">范围二 · 外购电力</div><div class="v">{{ fmt(scopeVal('范围2')) }}<i> tCO₂e</i></div></div>
            <div class="mini-card"><div class="k">范围三 · 运输等</div><div class="v">{{ fmt(scopeVal('范围3')) }}<i> tCO₂e</i></div></div>
          </div>
          <div class="sub-grid">
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="年度配额">{{ fmt(data.E.quota) }} tCO₂e</el-descriptions-item>
              <el-descriptions-item label="CCER 抵消">{{ fmt(data.E.ccerOffset) }} tCO₂e</el-descriptions-item>
              <el-descriptions-item label="实际排放">{{ fmt(data.E.actualEmission) }} tCO₂e</el-descriptions-item>
              <el-descriptions-item label="履约状态">
                <el-tag :type="data.E.complianceStatus === 'DEFICIT' ? 'danger' : data.E.complianceStatus === 'SURPLUS' ? 'success' : 'info'" size="small" round>
                  {{ statusText(data.E.complianceStatus) }}
                </el-tag>
              </el-descriptions-item>
              <el-descriptions-item label="CBAM 已购可抵销量">{{ data.E.cbamPurchased != null ? fmt(data.E.cbamPurchased) + ' tCO₂e' : '—' }}</el-descriptions-item>
              <el-descriptions-item label="数据来源">ent_activity_data / ent_carbon_account / cbam_certificate 实时聚合</el-descriptions-item>
            </el-descriptions>
          </div>
        </template>
      </template>

      <!-- S 社会 -->
      <template v-if="esgTab === 'S'">
        <el-empty v-if="!data.S?.available" description="暂无供应链协同数据" :image-size="80" />
        <template v-else>
          <div class="stat-grid">
            <div class="mini-card"><div class="k">在册供应商</div><div class="v">{{ fmt(data.S.suppliers) }}<i> 家</i></div></div>
            <div class="mini-card"><div class="k">物料流登记</div><div class="v">{{ fmt(data.S.materialFlows) }}<i> 条</i></div></div>
            <div class="mini-card"><div class="k">物流航程</div><div class="v">{{ fmt(data.S.logisticsTrips) }}<i> 程次</i></div></div>
            <div class="mini-card"><div class="k">协同任务</div><div class="v">{{ fmt(data.S.collabTasks) }}<i> 项</i></div></div>
          </div>
          <div class="sub-grid">
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="整改事项总数">{{ data.S.rectifyTotal ?? 0 }}</el-descriptions-item>
              <el-descriptions-item label="整改闭环数">{{ data.S.rectifyClosed ?? 0 }}</el-descriptions-item>
              <el-descriptions-item label="整改闭环率">
                <el-progress :percentage="rectifyRate" :stroke-width="10" />
              </el-descriptions-item>
              <el-descriptions-item label="数据来源">sc_supplier / sc_material_flow / ent_logistics_trip / ent_rectify_issue 实时聚合</el-descriptions-item>
            </el-descriptions>
          </div>
        </template>
      </template>

      <!-- G 治理 -->
      <template v-if="esgTab === 'G'">
        <el-empty v-if="!data.G?.available" description="暂无信誉档案，请先在绿色金融页触发信誉测算" :image-size="80" />
        <template v-else>
          <div class="stat-grid">
            <div class="mini-card"><div class="k">碳数据信誉分（F7）</div><div class="v">{{ fmt(data.G.score) }}<i> / 100</i></div></div>
            <div class="mini-card"><div class="k">信用评级</div><div class="v">{{ data.G.level || '—' }}</div></div>
            <div class="mini-card"><div class="k">预授信额度（F8）</div><div class="v">{{ fmt(data.G.creditQuotaWan) }}<i> 万元</i></div></div>
            <div class="mini-card" :class="data.G.pendingAlerts > 0 ? 'danger' : ''"><div class="k">待处理预警</div><div class="v">{{ data.G.pendingAlerts ?? 0 }}<i> 条</i></div></div>
          </div>
          <div class="sub-grid">
            <el-descriptions :column="2" border size="small">
              <el-descriptions-item label="已签发碳足迹护照">{{ data.G.passportCount ?? 0 }} 本</el-descriptions-item>
              <el-descriptions-item label="核算报告归档">{{ data.G.reportCount ?? 0 }} 份</el-descriptions-item>
              <el-descriptions-item label="历史核算任务">{{ data.G.historyCount ?? 0 }} 条</el-descriptions-item>
              <el-descriptions-item label="最近测算时间">{{ data.G.calcTime || '—' }}</el-descriptions-item>
            </el-descriptions>
          </div>
        </template>
      </template>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'

const years = [2026, 2025, 2024]
const year = ref(2026)
const esgTab = ref('E')
const data = reactive<any>({})
const loadError = ref('')

const rectifyRate = computed(() => {
  const total = Number(data.S?.rectifyTotal || 0)
  const closed = Number(data.S?.rectifyClosed || 0)
  return total ? Math.round((closed / total) * 100) : 0
})

function fmt(v: any) {
  return Number(v || 0).toLocaleString(undefined, { maximumFractionDigits: 2 })
}
function scopeVal(name: string) {
  return data.E?.scopes?.[name] ?? 0
}
function statusText(s?: string) {
  return ({ SURPLUS: '盈余', DEFICIT: '缺口', BALANCED: '平衡', PENDING: '待登记' } as Record<string, string>)[s || ''] || s || '—'
}

async function load() {
  loadError.value = ''
  try {
    const r: any = await request.get('/v1/enterprise/esg/overview', { params: { year: year.value } })
    if (r?.code !== 0 || !r.data) throw new Error('后端未返回披露数据')
    Object.keys(data).forEach((k) => delete data[k])
    Object.assign(data, r.data)
  } catch (e: any) {
    Object.keys(data).forEach((k) => delete data[k])
    loadError.value = 'ESG 披露加载失败：' + (e?.message || '请稍后重试')
  }
}
onMounted(load)
</script>

<style scoped lang="scss">
.load-error { margin-bottom: 16px; }
.esg-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 18px; flex-wrap: wrap; }
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; margin-bottom: 16px; }
.mini-card { background: var(--qn-card); border: 1px solid var(--qn-border); border-radius: var(--qn-radius); padding: 16px 18px; box-shadow: var(--qn-shadow);
  .k { font-size: 12.5px; color: var(--qn-text-3); margin-bottom: 6px; }
  .v { font-size: 22px; font-weight: 700; color: var(--qn-text); i { font-style: normal; font-size: 11px; color: var(--qn-text-3); margin-left: 4px; } }
  &.danger .v { color: #e34d59; } }
.sub-grid { margin-top: 4px; }
@media (max-width: 1100px) { .stat-grid { grid-template-columns: 1fr 1fr; } }
</style>
