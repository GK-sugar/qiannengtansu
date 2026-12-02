<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">标准与政策库</div>
      <div class="sub">温室气体核算方法学、碳管理政策法规与合规日历；数据来自后台标准库，随国家/地方标准更新维护</div>
    </div>

    <el-tabs v-model="tab" class="std-tabs">
      <el-tab-pane label="方法学库" name="method">
        <el-table :data="methods" size="small" v-loading="loading" empty-text="暂无方法学数据">
          <el-table-column prop="code" label="标准编号" width="150" />
          <el-table-column prop="title" label="标准名称" min-width="280" />
          <el-table-column prop="category" label="类别" width="110">
            <template #default="{ row }">{{ categoryText(row.category) }}</template>
          </el-table-column>
          <el-table-column prop="industry" label="适用行业" width="100" />
          <el-table-column prop="publishDate" label="发布" width="110" />
          <el-table-column prop="effectiveDate" label="实施" width="110" />
          <el-table-column prop="summary" label="适用范围" min-width="260" show-overflow-tooltip />
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="政策库" name="policy">
        <el-table :data="policies" size="small" v-loading="loading" empty-text="暂无政策数据">
          <el-table-column prop="docNo" label="文号 / 法规编号" width="170" />
          <el-table-column prop="title" label="政策名称" min-width="260" />
          <el-table-column prop="issuer" label="发布机构" width="180" />
          <el-table-column prop="publishDate" label="发布" width="110" />
          <el-table-column prop="effectiveDate" label="生效" width="110" />
          <el-table-column prop="category" label="类别" width="120">
            <template #default="{ row }">{{ policyCategoryText(row.category) }}</template>
          </el-table-column>
          <el-table-column prop="summary" label="要点" min-width="280" show-overflow-tooltip />
        </el-table>
      </el-tab-pane>

      <el-tab-pane label="合规日历" name="calendar">
        <el-table :data="calendar" size="small" v-loading="loading" empty-text="暂无合规节点">
          <el-table-column prop="title" label="合规节点" min-width="200" />
          <el-table-column prop="periodType" label="周期" width="100">
            <template #default="{ row }">{{ periodText(row.periodType) }}</template>
          </el-table-column>
          <el-table-column prop="deadline" label="截止" width="150" />
          <el-table-column prop="applicableTo" label="适用主体" min-width="220" />
          <el-table-column prop="basis" label="依据" min-width="220" show-overflow-tooltip />
          <el-table-column prop="sourceType" label="来源" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="row.sourceType === 'POLICY' ? 'warning' : 'info'" round>
                {{ row.sourceType === 'POLICY' ? '政策要求' : '平台规则' }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>
      </el-tab-pane>
    </el-tabs>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import request, { unwrapData } from '@/utils/request'

const tab = ref('method')
const loading = ref(false)
const methods = ref<any[]>([])
const policies = ref<any[]>([])
const calendar = ref<any[]>([])

function categoryText(category: string) {
  return ({ GENERAL: '通则', INDUSTRY: '行业标准', FOOTPRINT: '产品足迹' } as Record<string, string>)[category] || category
}

function policyCategoryText(category: string) {
  return ({ MARKET: '碳市场', CBAM: 'CBAM', CARBON_FOOTPRINT: '碳足迹', MRV: 'MRV' } as Record<string, string>)[category] || category
}

function periodText(period: string) {
  return ({ MONTHLY: '月度', QUARTERLY: '季度', ANNUAL: '年度' } as Record<string, string>)[period] || period
}

async function load() {
  loading.value = true
  try {
    const [m, p, c] = await Promise.all([
      request.get('/v1/standards/methodologies'),
      request.get('/v1/standards/policies'),
      request.get('/v1/standards/calendar')
    ])
    methods.value = unwrapData<any[]>(m) ?? []
    policies.value = unwrapData<any[]>(p) ?? []
    calendar.value = unwrapData<any[]>(c) ?? []
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<style scoped lang="scss">
.std-tabs { background: #fff; border-radius: 14px; padding: 8px 18px 18px; box-shadow: var(--qn-shadow, 0 2px 12px rgba(15, 23, 42, 0.06)); }
</style>
