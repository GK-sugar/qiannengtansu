<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('注册终审 · 国家审批', 'Registration Final Review · National Approval') }}</div>
      <div class="sub">{{ t('省级初审通过的企业 / 核查机构申请在此终审，通过后自动创建机构与登录账号，并把终审结果写入哈希链', 'Applications from enterprises and verifier agencies that passed provincial preliminary review are finalized here. Upon approval, org and accounts are auto-created and the final result is written to the hash chain.') }}</div>
    </div>

    <div class="stat-row">
      <div class="stat-card">
        <div class="sc-num warn">{{ counts.PENDING_NATIONAL }}</div>
        <div class="sc-label">{{ t('待国家终审', 'Awaiting National Review') }}</div>
      </div>
      <div class="stat-card">
        <div class="sc-num ok">{{ counts.APPROVED }}</div>
        <div class="sc-label">{{ t('已开通账号', 'Accounts Opened') }}</div>
      </div>
      <div class="stat-card">
        <div class="sc-num fail">{{ counts.REJECTED }}</div>
        <div class="sc-label">{{ t('已驳回', 'Rejected') }}</div>
      </div>
      <div class="stat-card">
        <div class="sc-num info">{{ counts.PENDING_PROVINCE }}</div>
        <div class="sc-label">{{ t('省级处理中', 'Provincial Processing') }}</div>
      </div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('国家终审队列', 'National Review Queue') }}</h3>
        <el-radio-group v-model="filter" size="small">
          <el-radio-button value="PENDING_NATIONAL">{{ t('待终审', 'Pending') }}</el-radio-button>
          <el-radio-button value="APPROVED">{{ t('已通过', 'Approved') }}</el-radio-button>
          <el-radio-button value="REJECTED">{{ t('已驳回', 'Rejected') }}</el-radio-button>
          <el-radio-button value="">{{ t('全部', 'All') }}</el-radio-button>
        </el-radio-group>
        <el-button size="small" :icon="Refresh" :loading="loading" @click="loadAll">{{ t('刷新', 'Refresh') }}</el-button>
      </div>

      <el-table :data="rows" size="small" v-loading="loading" border>
        <el-table-column prop="applyNo" :label="t('受理编号', 'Application No.')" width="170">
          <template #default="{ row }"><span class="mono">{{ row.applyNo }}</span></template>
        </el-table-column>
        <el-table-column prop="orgType" :label="t('类型', 'Type')" width="100">
          <template #default="{ row }">
            <el-tag size="small" :type="row.orgType === 'AGENCY' ? 'warning' : 'success'" effect="plain">
              {{ row.orgType === 'AGENCY' ? t('核查机构', 'Verifier Agency') : t('企业', 'Enterprise') }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('申请机构', 'Applicant')" min-width="220">
          <template #default="{ row }">
            <div class="org-name">{{ row.orgName }}</div>
            <div class="org-sub">{{ row.orgCode || t('未填信用代码', 'Unfilled Credit Code') }}</div>
          </template>
        </el-table-column>
        <el-table-column :label="t('省级初审', 'Provincial Preliminary')" min-width="220">
          <template #default="{ row }">
            <div class="op-text">{{ row.provinceOpinion || '-' }}</div>
            <div class="org-sub">{{ row.provinceByName || '-' }} · {{ fmt(row.provinceTime) || '' }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="username" :label="t('拟开通账号', 'Account to Open')" width="120" />
        <el-table-column :label="t('状态', 'Status')" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="$tag('REGISTER_STATUS', row.status)" round>{{ row.statusText || $dict('REGISTER_STATUS', row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('操作', 'Actions')" width="200" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">{{ t('详情', 'Detail') }}</el-button>
            <template v-if="row.status === 'PENDING_NATIONAL'">
              <el-button link type="success" size="small" @click="onApprove(row)">{{ t('终审通过并开通', 'Approve & Open') }}</el-button>
              <el-button link type="danger" size="small" @click="onReject(row)">{{ t('驳回', 'Reject') }}</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>
      <div class="flow-tip">
        <el-icon><InfoFilled /></el-icon>
        {{ t('终审通过即创建 sys_org、sys_user 并绑定角色；账号密码为申请人提交时设置的密码，平台不可见明文。', 'Approval creates sys_org, sys_user and binds roles immediately. Password is the one set by the applicant at submission and is not visible in plaintext to the platform.') }}
      </div>
    </div>

    <el-drawer v-model="detailVisible" :title="t('注册申请详情', 'Registration Application Detail')" size="520px">
      <template v-if="current">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item :label="t('受理编号', 'Application No.')"><span class="mono">{{ current.applyNo }}</span></el-descriptions-item>
          <el-descriptions-item :label="t('申请类型', 'Application Type')">{{ current.orgType === 'AGENCY' ? t('第三方核查机构', 'Third-party Verifier Agency') : t('企业', 'Enterprise') }}</el-descriptions-item>
          <el-descriptions-item :label="t('机构全称', 'Full Org Name')">{{ current.orgName }}</el-descriptions-item>
          <el-descriptions-item :label="t('统一社会信用代码', 'Unified Social Credit Code')">{{ current.orgCode || '-' }}</el-descriptions-item>
          <el-descriptions-item :label="t('法定代表人', 'Legal Person')">{{ current.legalPerson || '-' }}</el-descriptions-item>
          <el-descriptions-item :label="t('联系人', 'Contact')">{{ current.contactName }} / {{ current.contactPhone }}</el-descriptions-item>
          <el-descriptions-item :label="t('所在地区', 'Region')">{{ [current.province, current.city, current.district].filter(Boolean).join(' ') || '-' }}</el-descriptions-item>
          <el-descriptions-item :label="t('详细地址', 'Address')">{{ current.address || '-' }}</el-descriptions-item>
          <el-descriptions-item :label="t('行业分类', 'Industry')">{{ current.industryType || '-' }}</el-descriptions-item>
          <el-descriptions-item :label="t('拟开通账号', 'Account to Open')">{{ current.username }}（{{ current.realName || current.contactName }}）</el-descriptions-item>
          <el-descriptions-item :label="t('资质附件', 'Qualification Attachment')">
            <el-link v-if="current.licenseFileId" type="primary" :underline="false" @click="downloadLicense(current)">
              {{ t('下载附件', 'Download Attachment') }}
            </el-link>
            <span v-else class="dim">{{ t('未上传', 'Not Uploaded') }}</span>
          </el-descriptions-item>
          <el-descriptions-item :label="t('省级初审', 'Provincial Preliminary')">
            <div>{{ current.provinceOpinion || '-' }}</div>
            <div class="org-sub">{{ current.provinceByName }} · {{ fmt(current.provinceTime) }}</div>
          </el-descriptions-item>
          <el-descriptions-item :label="t('国家终审', 'National Final Review')">
            <div v-if="current.nationalOpinion">{{ current.nationalOpinion }}</div>
            <span v-else class="dim">{{ t('待终审', 'Awaiting Review') }}</span>
            <div class="org-sub" v-if="current.nationalByName">{{ current.nationalByName }} · {{ fmt(current.nationalTime) }}</div>
          </el-descriptions-item>
          <el-descriptions-item :label="t('开通结果', 'Opening Result')">
            <span v-if="current.userId">{{ t('机构', 'Org') }} #{{ current.orgId }} · {{ t('账号', 'Account') }} #{{ current.userId }}</span>
            <span v-else class="dim">{{ t('未开通', 'Not Opened') }}</span>
          </el-descriptions-item>
          <el-descriptions-item :label="t('存证区块', 'Blockchain Seq')">#{{ current.hashChainSeq ?? '-' }}</el-descriptions-item>
        </el-descriptions>

        <div v-if="current.status === 'PENDING_NATIONAL'" class="drawer-actions">
          <el-button type="success" @click="onApprove(current)">{{ t('终审通过并开通账号', 'Approve & Open Account') }}</el-button>
          <el-button type="danger" plain @click="onReject(current)">{{ t('驳回申请', 'Reject Application') }}</el-button>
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
import { t } from '@/utils/i18n'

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
    await downloadFileById(row.licenseFileId, `${t('资质附件', 'Qualification Attachment')}-${row.orgName}`)
  } catch { /* 拦截器已提示 */ }
}

async function onApprove(row: ApplyRow) {
  let value = ''
  try {
    const res = await ElMessageBox.prompt(
      t('终审通过后将立即创建机构「{org}」并开通账号「{user}」，是否继续？请填写终审意见。', 'After approval, org "{org}" and account "{user}" will be created immediately. Continue? Please fill in your review opinion.').replace('{org}', row.orgName).replace('{user}', row.username),
      t('终审通过并开通账号', 'Approve & Open Account'),
      {
        confirmButtonText: t('终审通过', 'Approve'),
        cancelButtonText: t('取消', 'Cancel'),
        inputType: 'textarea',
        inputValue: t('终审通过，同意开通平台账号', 'Review approved, agree to open platform account'),
        inputValidator: (v: string) => (v && v.trim() ? true : t('请填写终审意见', 'Please fill in review opinion'))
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
        <div>${t('机构已创建', 'Org created')}：<b>${esc(d.orgName || row.orgName)}</b>（机构 #${esc(d.orgId ?? '-')}）</div>
        <div>${t('登录账号', 'Login account')}：<b style="color:#00a67e">${esc(d.username || row.username)}</b>（用户 #${esc(d.userId ?? '-')}）</div>
        <div>${t('初始密码：申请人注册时设置的密码（平台不可见）', 'Initial password: the one set by the applicant at registration (not visible to platform)')}</div>
        <div style="color:#8a94a6;font-size:12px;margin-top:6px">${t('存证区块', 'Blockchain')} #${esc(d.blockSeq ?? '-')} · ${esc(String(d.chainHash || '').slice(0, 16))}…</div>
      </div>`,
      t('账号已开通', 'Account Opened'),
      { dangerouslyUseHTMLString: true, confirmButtonText: t('知道了', 'Got it') }
    ).catch(() => {})
    detailVisible.value = false
    await loadAll()
  } catch (e: any) {
    // 409 = 状态已被其他请求改变；刷新列表，避免继续操作旧状态
    if (e?.response?.status === 409) await loadAll()
  }
}

async function onReject(row: ApplyRow) {
  let value = ''
  try {
    const res = await ElMessageBox.prompt(t('请填写终审驳回原因，流程将终止', 'Please fill in the rejection reason, the process will be terminated'), t('驳回注册申请', 'Reject Registration'), {
      confirmButtonText: t('确认驳回', 'Confirm Reject'),
      cancelButtonText: t('取消', 'Cancel'),
      inputType: 'textarea',
      inputValidator: (v: string) => (v && v.trim() ? true : t('驳回原因不能为空', 'Rejection reason cannot be empty')),
      type: 'warning'
    })
    value = res.value
  } catch {
    return
  }
  try {
    await request.post(`/v1/national/register/${row.id}/reject`, { opinion: value })
    ElMessage.success(t('已驳回该注册申请', 'Registration application has been rejected'))
    detailVisible.value = false
    await loadAll()
  } catch (e: any) {
    if (e?.response?.status === 409) await loadAll()
  }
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
