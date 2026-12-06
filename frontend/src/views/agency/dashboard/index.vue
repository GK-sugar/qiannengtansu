<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('数据包接收', 'Package Reception') }}</div>
      <div class="sub">{{ auth.user?.orgName }} ｜ {{ t('接收企业出海数据包（CBAM / ISO 14067），并进入国际标准复核队列', 'Receive enterprise export packages (CBAM / ISO 14067) and enter international review queue') }}</div>
    </div>

    <div class="stat-grid" v-loading="loading">
      <StatCard :label="t('数据包总数', 'Total Packages')" :value="list.length" icon="Box" />
      <StatCard :label="t('待复核', 'Pending Review')" :value="pendingCount" icon="Clock" tint="#ffb020" />
      <StatCard :label="t('复核中', 'Reviewing')" :value="reviewingCount" icon="Refresh" tint="#00d1ff" />
      <StatCard :label="t('已接收', 'Accepted')" :value="acceptedCount" icon="CircleCheck" />
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('数据包清单', 'Package List') }}</h3>
        <div class="toolbar">
          <el-input v-model="kw" :placeholder="t('搜索企业 / 数据包编号', 'Search enterprise / package No.')" clearable style="width: 220px" :prefix-icon="Search" />
          <el-button size="small" :loading="loading" @click="loadPackages">{{ t('刷新', 'Refresh') }}</el-button>
          <el-button size="small" type="primary" @click="openReview">{{ t('复核队列', 'Review Queue') }}</el-button>
        </div>
      </div>

      <el-alert v-if="loadError" type="error" show-icon :closable="false" :title="loadError" class="load-error" />
      <el-table :data="filtered" size="small" v-loading="loading">
        <el-table-column prop="no" :label="t('数据包编号', 'Package No.')" min-width="170" />
        <el-table-column prop="org" :label="t('企业', 'Enterprise')" min-width="180" />
        <el-table-column prop="period" :label="t('核算期', 'Period')" width="110" />
        <el-table-column prop="rows" :label="t('数据行数', 'Rows')" width="100" align="right" />
        <el-table-column prop="receivedAt" :label="t('接收时间', 'Received At')" width="130" />
        <el-table-column :label="t('状态', 'Status')" width="100">
          <template #default="{ row }"><el-tag size="small" round :type="statusMeta[row.status]?.type ?? 'info'">{{ statusMeta[row.status]?.text ?? row.status ?? '—' }}</el-tag></template>
        </el-table-column>
        <el-table-column :label="t('操作', 'Action')" width="150" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" :loading="acceptingNo === row.no" :disabled="row.status === '已接收'" @click="onAccept(row)">{{ t('接收', 'Accept') }}</el-button>
            <el-button link type="success" size="small" @click="openReview">{{ t('复核', 'Review') }}</el-button>
          </template>
        </el-table-column>
        <template #empty><EmptyState :title="t('暂无数据包', 'No packages')" :desc="t('后端接口未返回企业数据包', 'Backend did not return enterprise packages')" /></template>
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
import { t } from '@/utils/i18n'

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

const statusMeta: Record<string, { text: string; type: 'info' | 'warning' | 'primary' | 'success' | 'danger' }> = {
  SUBMITTED: { text: t('待接收', 'Awaiting Accept'), type: 'info' },
  RETURNED: { text: t('已退回', 'Returned'), type: 'danger' },
  PENDING: { text: t('待复核', 'Pending Review'), type: 'warning' },
  REVIEWING: { text: t('复核中', 'Reviewing'), type: 'primary' },
  PASSED: { text: t('已通过', 'Passed'), type: 'success' },
  ACCEPTED: { text: t('已接收', 'Accepted'), type: 'success' },
  待接收: { text: t('待接收', 'Awaiting Accept'), type: 'info' },
  已退回: { text: t('已退回', 'Returned'), type: 'danger' },
  待复核: { text: t('待复核', 'Pending Review'), type: 'warning' },
  复核中: { text: t('复核中', 'Reviewing'), type: 'primary' },
  已通过: { text: t('已通过', 'Passed'), type: 'success' },
  已接收: { text: t('已接收', 'Accepted'), type: 'success' }
}
const pendingCount = computed(() => list.value.filter((r) => ['SUBMITTED', '待接收', 'PENDING', '待复核'].includes(r.status)).length)
const reviewingCount = computed(() => list.value.filter((r) => ['REVIEWING', '复核中'].includes(r.status)).length)
const acceptedCount = computed(() => list.value.filter((r) => ['ACCEPTED', '已接收', 'PASSED', '已通过'].includes(r.status)).length)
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
    loadError.value = error instanceof Error ? error.message : t('数据包加载失败', 'Failed to load packages')
  } finally {
    loading.value = false
  }
}

async function onAccept(row: PackageRow) {
  if (!row.no || acceptingNo.value) return
  acceptingNo.value = row.no
  try {
    const res = await request.post(`/v1/agency/packages/${encodeURIComponent(row.no)}/accept`)
    if (res?.data?.accepted !== true) throw new Error(t('后端未确认数据包接收成功', 'Backend did not confirm acceptance'))
    // 后端已真的落库，返回的 status 是真实的 REVIEWING/ACCEPTED/PASSED
    row.status = res.data.status ?? 'REVIEWING'
    ElMessage.success(t('数据包 ', 'Package ') + row.no + t(' 已接收', ' accepted'))
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : t('数据包接收失败', 'Failed to accept package'))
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
