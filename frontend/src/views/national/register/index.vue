<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">注册终审 · 国家审批</div>
      <div class="sub">省级初审通过的企业 / 核查机构申请在此终审，通过后自动创建机构与登录账号，并把终审结果写入哈希链</div>
    </div>

    <div class="stat-row">
      <div class="stat-card">
        <div class="sc-num warn">{{ counts.PENDING_NATIONAL }}</div>
        <div class="sc-label">待国家终审</div>
      </div>
      <div class="stat-card">
        <div class="sc-num ok">{{ counts.APPROVED }}</div>
        <div class="sc-label">已开通账号</div>
      </div>
      <div class="stat-card">
        <div class="sc-num fail">{{ counts.REJECTED }}</div>
        <div class="sc-label">已驳回</div>
      </div>
      <div class="stat-card">
        <div class="sc-num info">{{ counts.PENDING_PROVINCE }}</div>
        <div class="sc-label">省级处理中</div>
      </div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>国家终审队列</h3>
        <el-radio-group v-model="filter" size="small">
          <el-radio-button value="PENDING_NATIONAL">待终审</el-radio-button>
          <el-radio-button value="APPROVED">已通过</el-radio-button>
          <el-radio-button value="REJECTED">已驳回</el-radio-button>
          <el-radio-button value="">全部</el-radio-button>
        </el-radio-group>
        <el-button size="small" :icon="Refresh" :loading="loading" @click="loadAll">刷新</el-button>
      </div>

      <el-table :data="rows" size="small" v-loading="loading" border>
        <el-table-column prop="applyNo" label="受理编号" width="170">
          <template #default="{ row }"><span class="mono">{{ row.applyNo }}</span></template>
        </el-table-column>
        <el-table-column prop="orgType" label="类型" width="100">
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
        <el-table-column label="省级初审" min-width="220">
          <template #default="{ row }">
            <div class="op-text">{{ row.provinceOpinion || '-' }}</div>
            <div class="org-sub">{{ row.provinceByName || '-' }} · {{ fmt(row.provinceTime) || '' }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="username" label="拟开通账号" width="120" />
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="statusType(row.status)" round>{{ row.statusText || statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">详情</el-button>
            <template v-if="row.status === 'PENDING_NATIONAL'">
              <el-button link type="success" size="small" @click="onApprove(row)">终审通过并开通</el-button>
              <el-button link type="danger" size="small" @click="onReject(row)">驳回</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>
      <div class="flow-tip">
        <el-icon><InfoFilled /></el-icon>
        终审通过即创建 sys_org、sys_user 并绑定角色；账号密码为申请人提交时设置的密码，平台不可见明文。
      </div>
    </div>

    <el-drawer v-model="detailVisible" title="注册申请详情" size="520px">
      <template v-if="current">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item label="受理编号"><span class="mono">{{ current.applyNo }}</span></el-descriptions-item>
          <el-descriptions-item label="申请类型">{{ current.orgType === 'AGENCY' ? '第三方核查机构' : '企业' }}</el-descriptions-item>
          <el-descriptions-item label="机构全称">{{ current.orgName }}</el-descriptions-item>
          <el-descriptions-item label="统一社会信用代码">{{ current.orgCode || '-' }}</el-descriptions-item>
          <el-descriptions-item label="法定代表人">{{ current.legalPerson || '-' }}</el-descriptions-item>
          <el-descriptions-item label="联系人">{{ current.contactName }} / {{ current.contactPhone }}</el-descriptions-item>
          <el-descriptions-item label="所在地区">{{ [current.province, current.city, current.district].filter(Boolean).join(' ') || '-' }}</el-descriptions-item>
          <el-descriptions-item label="详细地址">{{ current.address || '-' }}</el-descriptions-item>
          <el-descriptions-item label="行业分类">{{ current.industryType || '-' }}</el-descriptions-item>
          <el-descriptions-item label="拟开通账号">{{ current.username }}（{{ current.realName || current.contactName }}）</el-descriptions-item>
          <el-descriptions-item label="资质附件">
            <el-link v-if="current.licenseFileId" type="primary" :underline="false" @click="downloadLicense(current)">
              下载附件
            </el-link>
            <span v-else class="dim">未上传</span>
          </el-descriptions-item>
          <el-descriptions-item label="省级初审">
            <div>{{ current.provinceOpinion || '-' }}</div>
            <div class="org-sub">{{ current.provinceByName }} · {{ fmt(current.provinceTime) }}</div>
          </el-descriptions-item>
          <el-descriptions-item label="国家终审">
            <div v-if="current.nationalOpinion">{{ current.nationalOpinion }}</div>
            <span v-else class="dim">待终审</span>
            <div class="org-sub" v-if="current.nationalByName">{{ current.nationalByName }} · {{ fmt(current.nationalTime) }}</div>
          </el-descriptions-item>
          <el-descriptions-item label="开通结果">
            <span v-if="current.userId">机构 #{{ current.orgId }} · 账号 #{{ current.userId }}</span>
            <span v-else class="dim">未开通</span>
          </el-descriptions-item>
          <el-descriptions-item label="存证区块">#{{ current.hashChainSeq ?? '-' }}</el-descriptions-item>
        </el-descriptions>

        <div v-if="current.status === 'PENDING_NATIONAL'" class="drawer-actions">
          <el-button type="success" @click="onApprove(current)">终审通过并开通账号</el-button>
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
  orgCode?: string
  legalPerson?: string
  contactName: string
  contactPhone: string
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
  orgId?: number
  userId?: number
  hashChainSeq?: number
}

const allRows = ref<ApplyRow[]>([])
const loading = ref(false)
const filter = ref('PENDING_NATIONAL')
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
function esc(v: unknown) {
  return String(v ?? '').replace(/[&<>"']/g, (c) => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c] as string))
}

async function loadAll() {
  loading.value = true
  try {
    const r: any = await request.get('/v1/national/register/list')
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
    const res = await ElMessageBox.prompt(
      `终审通过后将立即创建机构「${row.orgName}」并开通账号「${row.username}」，是否继续？请填写终审意见。`,
      '终审通过并开通账号',
      {
        confirmButtonText: '终审通过',
        cancelButtonText: '取消',
        inputType: 'textarea',
        inputValue: '终审通过，同意开通平台账号',
        inputValidator: (v: string) => (v && v.trim() ? true : '请填写终审意见')
      }
    )
    value = res.value
  } catch {
    return
  }
  try {
    const r: any = await request.post(`/v1/national/register/${row.id}/approve`, { opinion: value })
    const d = r?.data || {}
    ElMessageBox.alert(
      `<div style="line-height:1.9">
        <div>机构已创建：<b>${esc(d.orgName || row.orgName)}</b>（机构 #${esc(d.orgId ?? '-')}）</div>
        <div>登录账号：<b style="color:#00a67e">${esc(d.username || row.username)}</b>（用户 #${esc(d.userId ?? '-')}）</div>
        <div>初始密码：申请人注册时设置的密码（平台不可见）</div>
        <div style="color:#8a94a6;font-size:12px;margin-top:6px">存证区块 #${esc(d.blockSeq ?? '-')} · ${esc(String(d.chainHash || '').slice(0, 16))}…</div>
      </div>`,
      '账号已开通',
      { dangerouslyUseHTMLString: true, confirmButtonText: '知道了' }
    ).catch(() => {})
    detailVisible.value = false
    await loadAll()
  } catch { /* 拦截器已提示 */ }
}

async function onReject(row: ApplyRow) {
  let value = ''
  try {
    const res = await ElMessageBox.prompt('请填写终审驳回原因，流程将终止', '驳回注册申请', {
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
    await request.post(`/v1/national/register/${row.id}/reject`, { opinion: value })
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
.op-text { font-size: 12px; color: #4a5a6a; }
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
