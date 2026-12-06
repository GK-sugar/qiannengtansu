<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('标准与政策库', 'Standards & Policy Library') }}</div>
      <div class="sub">{{ t('温室气体核算方法学、碳管理政策法规与合规日历；数据来自后台标准库，随国家/地方标准更新维护', 'GHG accounting methodologies, carbon policies & compliance calendar; maintained by backend standards library') }}</div>
    </div>

    <el-tabs v-model="tab" class="std-tabs">
      <el-tab-pane :label="t('方法学库', 'Methodology')" name="method">
        <el-table :data="methods" size="small" v-loading="loading" :empty-text="t('暂无方法学数据', 'No methodology data')">
          <el-table-column prop="code" :label="t('标准编号', 'Standard Code')" width="150" />
          <el-table-column prop="title" :label="t('标准名称', 'Standard Title')" min-width="280" />
          <el-table-column prop="category" :label="t('类别', 'Category')" width="110">
            <template #default="{ row }">{{ categoryText(row.category) }}</template>
          </el-table-column>
          <el-table-column prop="industry" :label="t('适用行业', 'Applicable Industry')" width="100" />
          <el-table-column prop="publishDate" :label="t('发布', 'Published')" width="110" />
          <el-table-column prop="effectiveDate" :label="t('实施', 'Effective')" width="110" />
          <el-table-column prop="summary" :label="t('适用范围', 'Scope')" min-width="260" show-overflow-tooltip />
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="t('政策库', 'Policies')" name="policy">
        <el-table :data="policies" size="small" v-loading="loading" :empty-text="t('暂无政策数据', 'No policy data')">
          <el-table-column prop="docNo" :label="t('文号 / 法规编号', 'Doc / Regulation No.')" width="170" />
          <el-table-column prop="title" :label="t('政策名称', 'Policy Title')" min-width="260" />
          <el-table-column prop="issuer" :label="t('发布机构', 'Issuer')" width="180" />
          <el-table-column prop="publishDate" :label="t('发布', 'Published')" width="110" />
          <el-table-column prop="effectiveDate" :label="t('生效', 'Effective')" width="110" />
          <el-table-column prop="category" :label="t('类别', 'Category')" width="120">
            <template #default="{ row }">{{ policyCategoryText(row.category) }}</template>
          </el-table-column>
          <el-table-column prop="summary" :label="t('要点', 'Highlights')" min-width="280" show-overflow-tooltip />
        </el-table>
      </el-tab-pane>

      <el-tab-pane :label="t('合规日历', 'Compliance Calendar')" name="calendar">
        <el-table :data="calendar" size="small" v-loading="loading" :empty-text="t('暂无合规节点', 'No compliance nodes')">
          <el-table-column prop="title" :label="t('合规节点', 'Compliance Node')" min-width="200" />
          <el-table-column prop="periodType" :label="t('周期', 'Period')" width="100">
            <template #default="{ row }">{{ periodText(row.periodType) }}</template>
          </el-table-column>
          <el-table-column prop="deadline" :label="t('截止', 'Deadline')" width="150" />
          <el-table-column prop="applicableTo" :label="t('适用主体', 'Applicable Entity')" min-width="220" />
          <el-table-column prop="basis" :label="t('依据', 'Basis')" min-width="220" show-overflow-tooltip />
          <el-table-column prop="sourceType" :label="t('来源', 'Source')" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="row.sourceType === 'POLICY' ? 'warning' : 'info'" round>
                {{ row.sourceType === 'POLICY' ? t('政策要求', 'Policy Requirement') : t('平台规则', 'Platform Rule') }}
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
import { t } from '@/utils/i18n'

const tab = ref('method')
const loading = ref(false)
const methods = ref<any[]>([])
const policies = ref<any[]>([])
const calendar = ref<any[]>([])

function categoryText(category: string) {
  return ({ GENERAL: t('通则', 'General'), INDUSTRY: t('行业标准', 'Industry'), FOOTPRINT: t('产品足迹', 'Product Footprint') } as Record<string, string>)[category] || category
}

function policyCategoryText(category: string) {
  return ({ MARKET: t('碳市场', 'Carbon Market'), CBAM: 'CBAM', CARBON_FOOTPRINT: t('碳足迹', 'Carbon Footprint'), MRV: 'MRV' } as Record<string, string>)[category] || category
}

function periodText(period: string) {
  return ({ MONTHLY: t('月度', 'Monthly'), QUARTERLY: t('季度', 'Quarterly'), ANNUAL: t('年度', 'Annual') } as Record<string, string>)[period] || period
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
