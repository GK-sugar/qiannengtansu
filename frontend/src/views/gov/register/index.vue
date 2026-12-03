<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('注册审批 · 省级初审', 'Registration Approval · Provincial Review') }}</div>
      <div class="sub">{{ t('企业、第三方核查机构注册申请先由省厅核验资质，通过后报国家终审；省级 / 国家级监管账号不在此办理', 'Enterprise & verifier registration reviewed here, then sent to national') }}</div>
    </div>

    <div class="stat-row">
      <div class="stat-card">
        <div class="sc-num warn">{{ counts.PENDING_PROVINCE }}</div>
        <div class="sc-label">{{ t('待省级初审', 'Pending Provincial Review') }}</div>
      </div>
      <div class="stat-card">
        <div class="sc-num info">{{ counts.PENDING_NATIONAL }}</div>
        <div class="sc-label">{{ t('已报国家终审', 'Sent to National') }}</div>
      </div>
      <div class="stat-card">
        <div class="sc-num ok">{{ counts.APPROVED }}</div>
        <div class="sc-label">{{ t('已通过开通', 'Approved') }}</div>
      </div>
      <div class="stat-card">
        <div class="sc-num fail">{{ counts.REJECTED }}</div>
        <div class="sc-label">{{ t('已驳回', 'Rejected') }}</div>
      </div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('注册申请列表', 'Registration List') }}</h3>
        <el-radio-group v-model="filter" size="small">
          <el-radio-button value="">{{ t('全部', 'All') }}</el-radio-button>
          <el-radio-button value="PENDING_PROVINCE">{{ t('待初审', 'Pending') }}</el-radio-button>
          <el-radio-button value="PENDING_NATIONAL">{{ t('已报国家', 'To National') }}</el-radio-button>
          <el-radio-button value="APPROVED">{{ t('已通过', 'Approved') }}</el-radio-button>
          <el-radio-button value="REJECTED">{{ t('已驳回', 'Rejected') }}</el-radio-button>
        </el-radio-group>
        <el-button size="small" :icon="Refresh" :loading="loading" @click="loadAll">{{ t('刷新', 'Refresh') }}</el-button>
      </div>

      <el-table :data="rows" size="small" v-loading="loading" border>
        <el-table-column prop="applyNo" :label="t('受理编号', 'Apply No.')" width="170">
          <template #default="{ row }"><span class="mono">{{ row.applyNo }}</span></template>
        </el-table-column>
        <el-table-column prop="orgType" :label="t('申请类型', 'Type')" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="row.orgType === 'AGENCY' ? 'warning' : 'success'" effect="plain">
              {{ row.orgType === 'AGENCY' ? t('核查机构', 'Verifier') : t('企业', 'Enterprise') }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('申请机构', 'Organization')" min-width="220">
          <template #default="{ row }">
            <div class="org-name">{{ row.orgName }}</div>
            <div class="org-sub">{{ row.orgCode || t('未填信用代码', 'No credit code') }}</div>
          </template>
        </el-table-column>
        <el-table-column :label="t('联系人', 'Contact')" width="140">
          <template #default="{ row }">
            <div>{{ row.contactName }}</div>
            <div class="org-sub">{{ row.contactPhone }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="username" :label="t('申请账号', 'Username')" width="120" />
        <el-table-column prop="createTime" :label="t('提交时间', 'Submitted At')" width="150">
          <template #default="{ row }">{{ fmt(row.createTime) }}</template>
        </el-table-column>
        <el-table-column :label="t('状态', 'Status')" width="110">
          <template #default="{ row }">
            <el-tag size="small" :type="$tag('REGISTER_STATUS', row.status)" round>{{ row.statusText || $dict('REGISTER_STATUS', row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('操作', 'Actions')" width="190" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="openDetail(row)">{{ t('详情', 'Detail') }}</el-button>
            <template v-if="row.status === 'PENDING_PROVINCE'">
              <el-button link type="success" size="small" @click="onApprove(row)">{{ t('通过报国家', 'Approve to National') }}</el-button>
              <el-button link type="danger" size="small" @click="onReject(row)">{{ t('驳回', 'Reject') }}</el-button>
            </template>
          </template>
        </el-table-column>
      </el-table>
      <div class="flow-tip">
        <el-icon><InfoFilled /></el-icon>
        {{ t('省级初审通过后申请转入国家级终审队列；终审通过时系统自动创建机构与登录账号，并将各节点写入哈希链存证。', 'After provincial approval, sent to national; national approval creates account and hash chain record.') }}
      </div>
    </div>

    <el-drawer v-model="detailVisible" :title="t('注册申请详情', 'Registration Detail')" size="520px">
      <template v-if="current">
        <el-descriptions :column="1" border size="small">
          <el-descriptions-item :label="t('受理编号', 'Apply No.')"><span class="mono">{{ current.applyNo }}</span></el-descriptions-item>
          <el-descriptions-item :label="t('申请类型', 'Type')">{{ current.orgType === 'AGENCY' ? t('第三方核查机构', 'Verifier Agency') : t('企业', 'Enterprise') }}</el-descriptions-item>
          <el-descriptions-item :label="t('机构全称', 'Full Name')">{{ current.orgName }}</el-descriptions-item>
          <el-descriptions-item :label="t('机构简称', 'Short Name')">{{ current.shortName || '-' }}</el-descriptions-item>
          <el-descriptions-item :label="t('统一社会信用代码', 'Credit Code')">{{ current.orgCode || '-' }}</el-descriptions-item>
          <el-descriptions-item :label="t('法定代表人', 'Legal Rep.')">{{ current.legalPerson || '-' }}</el-descriptions-item>
          <el-descriptions-item :label="t('联系人', 'Contact')">{{ current.contactName }} / {{ current.contactPhone }}</el-descriptions-item>
          <el-descriptions-item :label="t('联系邮箱', 'Email')">{{ current.email || '-' }}</el-descriptions-item>
          <el-descriptions-item :label="t('所在地区', 'Region')">{{ [current.province, current.city, current.district].filter(Boolean).join(' ') || '-' }}</el-descriptions-item>
          <el-descriptions-item :label="t('详细地址', 'Address')">{{ current.address || '-' }}</el-descriptions-item>
          <el-descriptions-item :label="t('行业分类', 'Industry')">{{ current.industryType || '-' }}</el-descriptions-item>
          <el-descriptions-item :label="t('申请账号', 'Username')">{{ current.username }}（{{ current.realName || current.contactName }}）</el-descriptions-item>
          <el-descriptions-item :label="t('当前状态', 'Current Status')">
            <el-tag size="small" :type="$tag('REGISTER_STATUS', current.status)">{{ current.statusText }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item :label="t('资质附件', 'License File')">
            <el-link v-if="current.licenseFileId" type="primary" :underline="false" @click="downloadLicense(current)">
              {{ t('下载附件', 'Download') }}
            </el-link>
            <span v-else class="dim">{{ t('未上传', 'Not Uploaded') }}</span>
          </el-descriptions-item>
          <el-descriptions-item :label="t('省级意见', 'Provincial Comment')">
            <span v-if="current.provinceOpinion">{{ current.provinceOpinion }}</span>
            <span v-else class="dim">{{ t('待填写', 'Pending') }}</span>
            <div class="org-sub" v-if="current.provinceByName">{{ current.provinceByName }} · {{ fmt(current.provinceTime) }}</div>
          </el-descriptions-item>
          <el-descriptions-item :label="t('国家意见', 'National Comment')">
            <span v-if="current.nationalOpinion">{{ current.nationalOpinion }}</span>
            <span v-else class="dim">{{ t('待国家终审', 'Pending National') }}</span>
            <div class="org-sub" v-if="current.nationalByName">{{ current.nationalByName }} · {{ fmt(current.nationalTime) }}</div>
          </el-descriptions-item>
          <el-descriptions-item :label="t('存证区块', 'Hash Block')">#{{ current.hashChainSeq ?? '-' }}</el-descriptions-item>
        </el-descriptions>

        <div v-if="current.status === 'PENDING_PROVINCE'" class="drawer-actions">
          <el-button type="success" @click="onApprove(current)">{{ t('通过并报国家终审', 'Approve to National') }}</el-button>
          <el-button type="danger" plain @click="onReject(current)">{{ t('驳回申请', 'Reject') }}</el-button>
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
    await downloadFileById(row.licenseFileId, t('资质附件', 'License') + `-${row.orgName}`)
  } catch { /* 拦截器已提示 */ }
}

async function onApprove(row: ApplyRow) {
  let value = ''
  try {
    const res = await ElMessageBox.prompt(t('省级初审意见（随申请报国家终审）', 'Provincial review comment'), t('通过并报国家终审', 'Approve to National'), {
      confirmButtonText: t('通过并上报', 'Approve & Send'),
      cancelButtonText: t('取消', 'Cancel'),
      inputType: 'textarea',
      inputValue: t('机构资质与联系人信息核验无误，同意报国家终审', 'Verified, approve to national'),
      inputValidator: (v: string) => (v && v.trim() ? true : t('请填写初审意见', 'Enter review comment'))
    })
    value = res.value
  } catch {
    return
  }
  try {
    const r: any = await request.post(`/v1/gov/register/${row.id}/approve`, { opinion: value })
    const d = r?.data || {}
    ElMessage.success(t('已通过省级初审，转入国家终审', 'Provincial approved, sent to national') + `（#${d.hashChainSeq ?? '-'}）`)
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
    const res = await ElMessageBox.prompt(t('请填写驳回原因，申请人可修改后重新提交', 'Enter reject reason, applicant can resubmit'), t('驳回注册申请', 'Reject Registration'), {
      confirmButtonText: t('确认驳回', 'Confirm Reject'),
      cancelButtonText: t('取消', 'Cancel'),
      inputType: 'textarea',
      inputValidator: (v: string) => (v && v.trim() ? true : t('驳回原因不能为空', 'Reject reason required')),
      type: 'warning'
    })
    value = res.value
  } catch {
    return
  }
  try {
    await request.post(`/v1/gov/register/${row.id}/reject`, { opinion: value })
    ElMessage.success(t('已驳回该注册申请', 'Registration rejected'))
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
