<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('绿色金融授信审批', 'Green Finance Credit Review') }}</div>
      <div class="sub">{{ t('审批企业授信申请；通过后批复额度回写企业信誉档案并写入哈希链', 'Review enterprise credit applications; approved quota is written back to the credit profile and hash chain') }}</div>
    </div>

    <el-alert v-if="loadError" type="error" :closable="false" show-icon :title="loadError" class="load-error" />

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('授信申请', 'Credit Applications') }}</h3>
        <div class="filters">
          <el-select v-model="statusFilter" clearable :placeholder="t('全部状态', 'All statuses')" style="width: 140px" @change="onFilter">
            <el-option v-for="s in ['SUBMITTED', 'APPROVING', 'APPROVED', 'REJECTED']" :key="s"
                       :label="dictLabel('FIN_APPLY_STATUS', s)" :value="s" />
          </el-select>
          <el-button size="small" :loading="loading" @click="load">{{ t('刷新', 'Refresh') }}</el-button>
        </div>
      </div>
      <el-table :data="rows" size="small" stripe v-loading="loading" :empty-text="t('暂无授信申请', 'No applications')">
        <el-table-column prop="apply_no" :label="t('申请编号', 'No.')" width="170">
          <template #default="{ row }"><b class="mono">{{ row.apply_no }}</b></template>
        </el-table-column>
        <el-table-column :label="t('企业', 'Enterprise')" min-width="170">
          <template #default="{ row }">{{ row.org_name }}<span class="dim">{{ row.city ? ' · ' + row.city : '' }}</span></template>
        </el-table-column>
        <el-table-column prop="bank_name" :label="t('合作机构', 'Bank')" min-width="150" />
        <el-table-column :label="t('申请额度(万元)', 'Applied (10k)')" width="130" align="right">
          <template #default="{ row }">{{ Number(row.apply_quota || 0).toLocaleString() }}</template>
        </el-table-column>
        <el-table-column :label="t('批复额度(万元)', 'Approved (10k)')" width="130" align="right">
          <template #default="{ row }"><b v-if="row.approved_quota != null" class="green">{{ Number(row.approved_quota).toLocaleString() }}</b><span v-else>—</span></template>
        </el-table-column>
        <el-table-column prop="purpose" :label="t('用途', 'Purpose')" min-width="120" show-overflow-tooltip />
        <el-table-column :label="t('状态', 'Status')" width="100">
          <template #default="{ row }">
            <el-tooltip v-if="row.review_comment" :content="row.review_comment" placement="top">
              <el-tag size="small" :type="statusTagType('FIN_APPLY_STATUS', row.status)">{{ dictLabel('FIN_APPLY_STATUS', row.status) }}</el-tag>
            </el-tooltip>
            <el-tag v-else size="small" :type="statusTagType('FIN_APPLY_STATUS', row.status)">{{ dictLabel('FIN_APPLY_STATUS', row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('审批时间', 'Reviewed At')" width="160">
          <template #default="{ row }">{{ fmt(row.review_time) }}</template>
        </el-table-column>
        <el-table-column :label="t('操作', 'Actions')" width="150" fixed="right">
          <template #default="{ row }">
            <template v-if="row.status === 'SUBMITTED' || row.status === 'APPROVING'">
              <el-button link type="success" size="small" @click="openApprove(row)">{{ t('通过', 'Approve') }}</el-button>
              <el-button link type="danger" size="small" @click="openReject(row)">{{ t('驳回', 'Reject') }}</el-button>
            </template>
            <span v-else class="dim">{{ t('已处理', 'Done') }}</span>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="total > size" class="pagination" layout="total, prev, pager, next"
                     :total="total" :current-page="page" :page-size="size" @current-change="onPage" />
    </div>

    <el-dialog v-model="approveVisible" :title="t('授信审批通过', 'Approve Credit')" width="480px">
      <el-descriptions :column="1" border size="small" v-if="current">
        <el-descriptions-item :label="t('申请编号', 'No.')">{{ current.apply_no }}</el-descriptions-item>
        <el-descriptions-item :label="t('企业', 'Enterprise')">{{ current.org_name }}</el-descriptions-item>
        <el-descriptions-item :label="t('申请额度', 'Applied')">{{ current.apply_quota }} {{ t('万元', '10k CNY') }}</el-descriptions-item>
      </el-descriptions>
      <el-form label-width="110px" class="mt12">
        <el-form-item :label="t('批复额度(万元)', 'Approved (10k)')">
          <el-input-number v-model="approvedQuota" :min="0.01" :step="100" :precision="2" style="width: 60%" />
        </el-form-item>
        <el-form-item :label="t('审批意见', 'Comment')">
          <el-input v-model="reviewComment" type="textarea" :rows="2" :placeholder="t('可选', 'Optional')" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="approveVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="success" :loading="submitting" @click="submitApprove">{{ t('确认通过', 'Confirm Approve') }}</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="rejectVisible" :title="t('授信审批驳回', 'Reject Credit')" width="460px">
      <el-input v-model="reviewComment" type="textarea" :rows="3" :placeholder="t('请填写驳回原因', 'Enter rejection reason')" />
      <template #footer>
        <el-button @click="rejectVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="danger" :loading="submitting" @click="submitReject">{{ t('确认驳回', 'Confirm Reject') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'
import { t } from '@/utils/i18n'
import { dictLabel, statusTagType } from '@/utils/statusDict'
import { errorMessage } from '@/types/api'

interface FinanceApplyRow {
  id: number
  apply_no: string
  org_name: string
  city?: string
  bank_name?: string
  apply_quota?: number
  approved_quota?: number | null
  purpose?: string
  status: string
  review_comment?: string
  review_time?: string
}

interface ListResp {
  data?: FinanceApplyRow[]
  total?: number
}
interface ActionResp {
  code?: number
  msg?: string
  data?: { approved?: boolean; rejected?: boolean; already?: boolean; blockSeq?: number }
}

const rows = ref<FinanceApplyRow[]>([])
const loading = ref(false)
const loadError = ref('')
const statusFilter = ref('')
const page = ref(1)
const size = ref(10)
const total = ref(0)
const submitting = ref(false)
const approveVisible = ref(false)
const rejectVisible = ref(false)
const current = ref<FinanceApplyRow | null>(null)
const approvedQuota = ref<number>(0)
const reviewComment = ref('')

function fmt(value?: string | null) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '—'
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const res = await request.get('/v1/admin/finance/applications', {
      params: { status: statusFilter.value || undefined, page: page.value, size: size.value }
    }) as ListResp
    const data = res?.data
    if (!Array.isArray(data)) throw new Error(t('审批列表响应格式不正确', 'Invalid list response'))
    rows.value = data
    total.value = Number(res?.total ?? data.length)
  } catch (e) {
    rows.value = []
    total.value = 0
    loadError.value = t('授信申请加载失败：', 'Failed to load applications: ') + errorMessage(e, t('请稍后重试', 'Please try again later'))
  } finally {
    loading.value = false
  }
}

function onFilter() {
  page.value = 1
  void load()
}
function onPage(next: number) {
  page.value = next
  void load()
}

function openApprove(row: FinanceApplyRow) {
  current.value = row
  approvedQuota.value = Number(row.apply_quota || 0)
  reviewComment.value = ''
  approveVisible.value = true
}
function openReject(row: FinanceApplyRow) {
  current.value = row
  reviewComment.value = ''
  rejectVisible.value = true
}

async function submitApprove() {
  if (!current.value) return
  if (!approvedQuota.value || approvedQuota.value <= 0) {
    ElMessage.warning(t('批复额度必须大于 0', 'Approved quota must be > 0'))
    return
  }
  submitting.value = true
  try {
    const res = await request.post(`/v1/admin/finance/applications/${current.value.id}/approve`, {
      approvedQuota: approvedQuota.value,
      comment: reviewComment.value || undefined
    }) as ActionResp
    if (res?.code !== 0 || !res?.data?.approved) throw new Error(res?.msg || t('后端未确认审批结果', 'Backend did not confirm approval'))
    ElMessage.success(res.data.already
      ? t('该申请已审批通过', 'Already approved')
      : t('已批复 {quota} 万元并回写信誉档案（区块 #{seq}）', 'Approved {quota} (10k CNY), profile updated (block #{seq})')
          .replace('{quota}', String(approvedQuota.value)).replace('{seq}', String(res.data.blockSeq ?? '—')))
    approveVisible.value = false
    await load()
  } catch (e) {
    ElMessage.error(t('审批失败：', 'Approval failed: ') + errorMessage(e, t('请稍后重试', 'Please try again later')))
  } finally {
    submitting.value = false
  }
}

async function submitReject() {
  if (!current.value) return
  if (!reviewComment.value.trim()) {
    ElMessage.warning(t('请填写驳回原因', 'Enter rejection reason'))
    return
  }
  submitting.value = true
  try {
    const res = await request.post(`/v1/admin/finance/applications/${current.value.id}/reject`, {
      comment: reviewComment.value.trim()
    }) as ActionResp
    if (res?.code !== 0 || !res?.data?.rejected) throw new Error(res?.msg || t('后端未确认驳回结果', 'Backend did not confirm rejection'))
    ElMessage.success(t('申请已驳回', 'Application rejected'))
    rejectVisible.value = false
    await load()
  } catch (e) {
    ElMessage.error(t('驳回失败：', 'Rejection failed: ') + errorMessage(e, t('请稍后重试', 'Please try again later')))
  } finally {
    submitting.value = false
  }
}

onMounted(load)
</script>

<style scoped lang="scss">
.load-error { margin-bottom: 14px; }
.filters { display: flex; gap: 10px; align-items: center; }
.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12px; }
.green { color: var(--qn-primary); }
.dim { color: var(--qn-text-3); font-size: 12px; }
.mt12 { margin-top: 12px; }
.pagination { margin-top: 14px; justify-content: flex-end; }
</style>
