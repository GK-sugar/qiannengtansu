<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">注册审批 · 省级初审</div>
      <div class="sub">企业、第三方核查机构注册申请先由省厅核验资质，通过后报国家终审；省级 / 国家级监管账号不在此办理</div>
    </div>

    <div class="stat-row">
      <div class="stat-card">
        <div class="sc-num warn">{{ counts.PENDING_PROVINCE }}</div>
        <div class="sc-label">待省级初审</div>
      </div>
      <div class="stat-card">
        <div class="sc-num info">{{ counts.PENDING_NATIONAL }}</div>
        <div class="sc-label">已报国家终审</div>
      </div>
      <div class="stat-card">
        <div class="sc-num ok">{{ counts.APPROVED }}</div>
        <div class="sc-label">已通过开通</div>
      </div>
      <div class="stat-card">
        <div class="sc-num fail">{{ counts.REJECTED }}</div>
        <div class="sc-label">已驳回</div>
      </div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>注册申请列表</h3>
        <el-radio-group v-model="filter" size="small">
          <el-radio-button value="">全部</el-radio-button>
          <el-radio-button value="PENDING_PROVINCE">待初审</el-radio-button>
          <el-radio-button value="PENDING_NATIONAL">已报国家</el-radio-button>
          <el-radio-button value="APPROVED">已通过</el-radio-button>
          <el-radio-button value="REJECTED">已驳回</el-radio-button>
        </el-radio-group>
        <el-button size="small" :icon="Refresh" :loading="loading" @click="loadAll">刷新</el-button>
      </div>

      <el-table :data="rows" size="small" v-loading="loading" border>
        <el-table-column prop="applyNo" label="受理编号" width="170">
          <template #default="{ row }"><span class="mono">{{ row.applyNo }}</span></template>
        </el-table-column>
        <el-table-column prop="orgType" label="申请类型" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="row.orgType === 'AGENCY' ? 'warning' : 'success'" effect="plain">
              {{ row.orgType === 'AGENCY' ? '核查机构' : '企业' }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="申请机构" min-width="220">
          <template #default="{ row }">
            <div class="org-name">{{ row.orgName }}</div>
            <div class="org-sub">{{ row.orgCode || '未填信用代码' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="联系人" width="140">
          <template #default="{ row }">
            <div>{{ row.contactName }}</div>
            <div class="org-sub">{{ row.contactPhone }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="username" label="申请账号" width="120" />
        <el-table-column prop="createTime" label="提交时间" width="150">
          <template #default="{ row }">{{ fmt(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)" round>{{ row.statusText || statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="190" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
            <template v-if="row.status === 'PENDING_PROVINCE'">
              <el-button link type="success" size="small" @click="onApprove(row)">通过报国家</el-button>
              <el-button link type="danger" size="small" @click="onReject(row)">驳回</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>
      <div class="flow-tip">
        <el-icon><InfoFilled /></el-icon>
        省级初审通过后申请转入国家级终审队列；终审通过时系统自动创建机构与登录账号，并将各节点写入哈希链存证。
      </div>
    </div>

    <el-drawer v-model="detailVisible" title="注册申请详情" size="520px">
      <template v-if="current">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="受理编号"><span class="mono">{{ current.applyNo }}</span></el-descriptions-item>
          <el-descriptions-item label="申请类型">{{ current.orgType === 'AGENCY' ? '第三方核查机构' : '企业' }}</el-descriptions-item>
          <el-descriptions-item label="机构全称">{{ current.orgName }}</el-descriptions-item>
          <el-descriptions-item label="机构简称">{{ current.shortName || '-' }}</el-descriptions-item>
          <el-descriptions-item label="统一社会信用代码">{{ current.orgCode || '-' }}</el-descriptions-item>
          <el-descriptions-item label="法定代表人">{{ current.legalPerson || '-' }}</el-descriptions-item>
          <el-descriptions-item label="联系人">{{ current.contactName }} / {{ current.contactPhone }}</el-descriptions-item>
          <el-descriptions-item label="联系邮箱">{{ current.email || '-' }}</el-descriptions-item>
          <el-descriptions-item label="所在地区">{{ [current.province, current.city, current.district].filter(Boolean).join(' ') || '-' }}</el-descriptions-item>
          <el-descriptions-item label="详细地址">{{ current.address || '-' }}</el-descriptions-item>
          <el-descriptions-item label="行业分类">{{ current.industryType || '-' }}</el-descriptions-item>
          <el-descriptions-item label="申请账号">{{ current.username }}（{{ current.realName || current.contactName }}）</el-descriptions-item>
          <el-descriptions-item label="当前状态">
            <el-tag size="small" :type="statusType(current.status)">{{ current.statusText }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item label="资质附件">
            <el-link v-if="current.licenseFileId" type="primary" :underline="false" @click="downloadLicense(current)">
              下载附件
            </el-link>
            <span v-else class="dim">未上传</span>
          </el-descriptions-item>
          <el-descriptions-item label="省级意见">
            <span v-if="current.provinceOpinion">{{ current.provinceOpinion }}</span>
            <span v-else class="dim">待填写</span>
            <div class="org-sub" v-if="current.provinceByName">{{ current.provinceByName }} · {{ fmt(current.provinceTime) }}</div>
          </el-descriptions-item>
          <el-descriptions-item label="国家意见">
            <span v-if="current.nationalOpinion">{{ current.nationalOpinion }}</span>
            <span v-else class="dim">待国家终审</span>
            <div class="org-sub" v-if="current.nationalByName">{{ current.nationalByName }} · {{ fmt(current.nationalTime) }}</div>
          </el-descriptions-item>
          <el-descriptions-item label="存证区块">#{{ current.hashChainSeq ?? '-' }}</el-descriptions-item>
        </el-descriptions>

        <div v-if="current.status === 'PENDING_PROVINCE'" class="drawer-actions">
          <el-button type="success" @click="onApprove(current)">通过并报国家终审</el-button>
          <el-button type="danger" plain @click="onReject(current)">驳回申请</el-button>
        </div>
      </template>
    </el-drawer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { InfoFilled, Refresh } from '@element-plus/icons-vue'
import request from '@/utils/request'
import { downloadFileById } from '@/utils/file'

interface ApplyRow {
  id: number
  applyNo: string
  orgType: string
  orgName: string
  shortName?: string
  orgCode?: string
  legalPerson?: string
  contactName: string
  contactPhone: string
  email?: string
  province?: string
  city?: string
  district?: string
  address?: string
  industryType?: string
  licenseFileId?: number
  username: string
  realName?: string
  status: string
  statusText?: string
  provinceOpinion?: string
  provinceByName?: string
  provinceTime?: string
  nationalOpinion?: string
  nationalByName?: string
  nationalTime?: string
  hashChainSeq?: number
  createTime?: string
}

const allRows = ref<ApplyRow[]>([])
const loading = ref(false)
const filter = ref('')
const detailVisible = ref(false)
const current = ref<ApplyRow | null>(null)

const rows = computed(() => (filter.value ? allRows.value.filter((r) => r.status === filter.value) : allRows.value))
const counts = computed(() => {
  const c: Record<string, number> = { PENDING_PROVINCE: 0, PENDING_NATIONAL: 0, APPROVED: 0, REJECTED: 0 }
  allRows.value.forEach((r) => { c[r.status] = (c[r.status] || 0) + 1 })
  return c
})

const statusMap: Record<string, string> = {
  PENDING_PROVINCE: '待省级初审',
  PENDING_NATIONAL: '待国家终审',
  APPROVED: '已通过',
  REJECTED: '已驳回'
}
function statusText(s: string) {
  return statusMap[s] || s
}
function statusType(s: string) {
  if (s === 'APPROVED') return 'success'
  if (s === 'REJECTED') return 'danger'
  if (s === 'PENDING_NATIONAL') return 'primary'
  return 'warning'
}
function fmt(t?: string) {
  return t ? String(t).replace('T', ' ').slice(0, 16) : ''
}

async function loadAll() {
  loading.value = true
  try {
    const r: any = await request.get('/v1/gov/register/list')
    allRows.value = Array.isArray(r?.data) ? r.data : []
  } finally {
    loading.value = false
  }
}

function openDetail(row: ApplyRow) {
  current.value = row
  detailVisible.value = true
}

async function downloadLicense(row: ApplyRow) {
  if (!row.licenseFileId) return
  try {
    await downloadFileById(row.licenseFileId, `资质附件-${row.orgName}`)
  } catch { /* 拦截器已提示 */ }
}

async function onApprove(row: ApplyRow) {
  let value = ''
  try {
    const res = await ElMessageBox.prompt('省级初审意见（随申请报国家终审）', '通过并报国家终审', {
      confirmButtonText: '通过并上报',
      cancelButtonText: '取消',
      inputType: 'textarea',
      inputValue: '机构资质与联系人信息核验无误，同意报国家终审',
      inputValidator: (v: string) => (v && v.trim() ? true : '请填写初审意见')
    })
    value = res.value
  } catch {
    return
  }
  try {
    const r: any = await request.post(`/v1/gov/register/${row.id}/approve`, { opinion: value })
    const d = r?.data || {}
    ElMessage.success(`已通过省级初审，转入国家终审（区块 #${d.hashChainSeq ?? '-'}）`)
    detailVisible.value = false
    await loadAll()
  } catch { /* 拦截器已提示 */ }
}

async function onReject(row: ApplyRow) {
  let value = ''
  try {
    const res = await ElMessageBox.prompt('请填写驳回原因，申请人可修改后重新提交', '驳回注册申请', {
      confirmButtonText: '确认驳回',
      cancelButtonText: '取消',
      inputType: 'textarea',
      inputValidator: (v: string) => (v && v.trim() ? true : '驳回原因不能为空'),
      type: 'warning'
    })
    value = res.value
  } catch {
    return
  }
  try {
    await request.post(`/v1/gov/register/${row.id}/reject`, { opinion: value })
    ElMessage.success('已驳回该注册申请')
    detailVisible.value = false
    await loadAll()
  } catch { /* 拦截器已提示 */ }
}

onMounted(loadAll)
</script>

<style scoped lang="scss">
.stat-row { display: grid; grid-template-columns: repeat(4, 1fr); gap: 14px; margin-bottom: 14px; }
.stat-card {
  padding: 16px 18px; border-radius: 12px; background: #fff;
  border: 1px solid #e8eef6; box-shadow: 0 2px 10px rgba(30, 60, 100, 0.05);
}
.sc-num { font-size: 26px; font-weight: 700; font-variant-numeric: tabular-nums; }
.sc-num.warn { color: #e6a23c; }
.sc-num.info { color: #2f7fd6; }
.sc-num.ok { color: #12a67e; }
.sc-num.fail { color: #d9534f; }
.sc-label { font-size: 12px; color: #7b8a9d; margin-top: 4px; }
.mono { font-family: monospace; font-size: 12px; }
.org-name { font-weight: 600; color: #26364a; }
.org-sub { font-size: 11.5px; color: #8a97a8; margin-top: 2px; }
.dim { color: #9aa6b6; }
.flow-tip {
  display: flex; align-items: center; gap: 6px; margin-top: 12px;
  font-size: 12px; color: #8a97a8;
}
.drawer-actions { display: flex; gap: 10px; margin-top: 18px; }
@media (max-width: 900px) {
  .stat-row { grid-template-columns: repeat(2, 1fr); }
}
</style>
