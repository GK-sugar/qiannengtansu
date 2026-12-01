<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">护照终审推送</div>
      <div class="sub">展示核查机构已复核通过的任务；护照编号、防伪令牌和哈希链由国家终审接口生成</div>
    </div>

    <el-alert
      type="warning"
      show-icon
      :closable="false"
      title="终审推送接口未接入"
      description="当前后端未提供代理机构可调用的国家终审推送接口，也未提供机构端已签发护照列表。本页不生成本地护照编号、二维码、令牌或哈希。"
      class="load-error"
    />
    <el-alert v-if="loadError" type="error" show-icon :closable="false" :title="loadError" class="load-error" />

    <div class="page-card">
      <div class="page-card-title">
        <h3>复核通过任务</h3>
        <el-button size="small" :loading="loading" @click="loadTasks">刷新</el-button>
      </div>
      <el-table :data="passedTasks" size="small" v-loading="loading">
        <el-table-column prop="no" label="复核任务号" min-width="160" />
        <el-table-column prop="org" label="企业" min-width="190" />
        <el-table-column prop="standard" label="复核标准" width="150" />
        <el-table-column label="复核结论" width="110">
          <template #default="{ row }"><el-tag size="small" :type="row.conclusion === 'PASS' ? 'success' : 'danger'" round>{{ conclusionText(row.conclusion) }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }"><el-button link type="primary" size="small" @click="openReview(row)">查看复核记录</el-button></template>
        </el-table-column>
        <template #empty><EmptyState title="暂无复核通过任务" desc="通过国际标准复核的真实任务将在此展示" /></template>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import request from '@/utils/request'
import EmptyState from '@/components/EmptyState.vue'

interface ReviewTask {
  no: string
  org: string
  standard: string
  checks: string[]
  status: string
  conclusion: string
}

const router = useRouter()
const loading = ref(false)
const loadError = ref('')
const tasks = ref<ReviewTask[]>([])
const passedTasks = computed(() => tasks.value.filter((row) => row.status === 'DONE' && row.conclusion === 'PASS'))

function conclusionText(conclusion: string) {
  if (conclusion === 'PASS') return '通过'
  if (conclusion === 'FAIL') return '未通过'
  return conclusion || '待复核'
}

async function loadTasks() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await request.get('/v1/agency/review/tasks')
    tasks.value = Array.isArray(res?.data) ? res.data : []
  } catch (error) {
    tasks.value = []
    loadError.value = error instanceof Error ? error.message : '复核任务加载失败'
  } finally {
    loading.value = false
  }
}

function openReview(row: ReviewTask) {
  router.push({ path: '/agency/review', query: { no: row.no } })
}

onMounted(loadTasks)
</script>

<style scoped lang="scss">
.load-error { margin-bottom: 14px; }
</style>
