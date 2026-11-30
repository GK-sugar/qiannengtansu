<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">数据包接收</div>
      <div class="sub">{{ auth.user?.orgName }} ｜ 接收企业出海数据包（CBAM / ISO 14067），并进入国际标准复核队列</div>
    </div>

    <div class="stat-grid" v-loading="loading">
      <StatCard label="数据包总数" :value="list.length" icon="Box" />
      <StatCard label="待复核" :value="pendingCount" icon="Clock" tint="#ffb020" />
      <StatCard label="复核中" :value="reviewingCount" icon="Refresh" tint="#00d1ff" />
      <StatCard label="已接收" :value="acceptedCount" icon="CircleCheck" />
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>数据包清单</h3>
        <div class="toolbar">
          <el-input v-model="kw" placeholder="搜索企业 / 数据包编号" clearable style="width: 220px" :prefix-icon="Search" />
          <el-button size="small" :loading="loading" @click="loadPackages">刷新</el-button>
          <el-button size="small" type="primary" @click="openReview">复核队列</el-button>
        </div>
      </div>

      <el-alert v-if="loadError" type="error" show-icon :closable="false" :title="loadError" class="load-error" />
      <el-table :data="filtered" size="small" v-loading="loading">
        <el-table-column prop="no" label="数据包编号" min-width="170" />
        <el-table-column prop="org" label="企业" min-width="180" />
        <el-table-column prop="period" label="核算期" width="110" />
        <el-table-column prop="rows" label="数据行数" width="100" align="right" />
        <el-table-column prop="receivedAt" label="接收时间" width="130" />
        <el-table-column label="状态" width="100">
          <template #default="{ row }"><el-tag size="small" round :type="statusMeta[row.status]?.type ?? 'info'">{{ statusMeta[row.status]?.text ?? row.status ?? '—' }}</el-tag></template>
        </el-table-column>
        <el-table-column label="操作" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :loading="acceptingNo === row.no" :disabled="row.status === '已接收'" @click="onAccept(row)">接收</el-button>
            <el-button link type="success" size="small" @click="openReview">复核</el-button>
          </template>
        </el-table-column>
        <template #empty><EmptyState title="暂无数据包" desc="后端接口未返回企业数据包" /></template>
      </el-table>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Search } from '@element-plus/icons-vue'
import request from '@/utils/request'
import StatCard from '@/components/StatCard.vue'
import EmptyState from '@/components/EmptyState.vue'
import { useAuthStore } from '@/stores/auth'

interface PackageRow {
  no: string
  org: string
  period: string
  rows: number
  receivedAt: string
  status: string
}

const auth = useAuthStore()
const router = useRouter()
const kw = ref('')
const loading = ref(false)
const loadError = ref('')
const acceptingNo = ref('')
const list = ref<PackageRow[]>([])

const statusMeta: Record<string, { text: string; type: 'info' | 'warning' | 'primary' | 'success' }> = {
  待复核: { text: '待复核', type: 'warning' },
  复核中: { text: '复核中', type: 'primary' },
  已接收: { text: '已接收', type: 'success' },
  PENDING: { text: '待复核', type: 'warning' },
  REVIEWING: { text: '复核中', type: 'primary' },
  ACCEPTED: { text: '已接收', type: 'success' }
}
const pendingCount = computed(() => list.value.filter((r) => ['待复核', 'PENDING'].includes(r.status)).length)
const reviewingCount = computed(() => list.value.filter((r) => ['复核中', 'REVIEWING'].includes(r.status)).length)
const acceptedCount = computed(() => list.value.filter((r) => ['已接收', 'ACCEPTED'].includes(r.status)).length)
const filtered = computed(() => {
  const keyword = kw.value.trim().toLowerCase()
  return list.value.filter((r) => !keyword || r.org?.toLowerCase().includes(keyword) || r.no?.toLowerCase().includes(keyword))
})

async function loadPackages() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await request.get('/v1/agency/packages')
    list.value = Array.isArray(res?.data) ? res.data : []
  } catch (error) {
    loadError.value = error instanceof Error ? error.message : '数据包加载失败'
  } finally {
    loading.value = false
  }
}

async function onAccept(row: PackageRow) {
  if (!row.no || acceptingNo.value) return
  acceptingNo.value = row.no
  try {
    const res = await request.post(`/v1/agency/packages/${encodeURIComponent(row.no)}/accept`)
    if (res?.data?.accepted !== true) throw new Error('后端未确认数据包接收成功')
    row.status = '已接收'
    ElMessage.success(`数据包 ${row.no} 已接收`)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '数据包接收失败')
  } finally {
    acceptingNo.value = ''
  }
}

function openReview() {
  router.push('/agency/review')
}

onMounted(loadPackages)
</script>

<style scoped lang="scss">
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; }
.toolbar { display: flex; gap: 10px; }
.load-error { margin-bottom: 14px; }
@media (max-width: 1100px) { .stat-grid { grid-template-columns: 1fr 1fr; } }
</style>
