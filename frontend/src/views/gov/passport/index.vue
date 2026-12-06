<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('护照申请初审', 'Passport Application Review') }}</div>
      <div class="sub">{{ t('省厅对 PENDING_GOV 的护照申请做初审；通过后生成核查任务，退回后企业需重新提交。', 'Provincial review for passport applications in PENDING_GOV. Approval creates a verifier task; rejection returns the application.') }}</div>
    </div>

    <el-alert v-if="loadError" type="error" :closable="false" show-icon :title="loadError" class="load-error" />

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('待初审护照申请', 'Pending Passport Applications') }}（{{ total }}）</h3>
        <el-button size="small" :loading="loading" @click="load">{{ t('刷新', 'Refresh') }}</el-button>
      </div>
      <el-table :data="rows" size="small" v-loading="loading" :empty-text="t('暂无待初审护照申请', 'No pending passport applications')">
        <el-table-column prop="applicationNo" :label="t('申请编号', 'Application No.')" width="170">
          <template #default="{ row }"><span class="mono">{{ row.applicationNo }}</span></template>
        </el-table-column>
        <el-table-column prop="entName" :label="t('申请企业', 'Enterprise')" min-width="180" />
        <el-table-column prop="productName" :label="t('产品', 'Product')" min-width="150" />
        <el-table-column prop="standard" :label="t('适用标准', 'Standard')" width="130" />
        <el-table-column prop="submitTime" :label="t('提交时间', 'Submitted')" width="170">
          <template #default="{ row }">{{ formatTime(row.submitTime) }}</template>
        </el-table-column>
        <el-table-column :label="t('操作', 'Actions')" width="180" fixed="right">
          <template #default="{ row }">
            <el-button link type="success" size="small" :loading="acting === row.applicationNo" @click="decide(row, true)">{{ t('初审通过', 'Approve') }}</el-button>
            <el-button link type="danger" size="small" :loading="acting === row.applicationNo" @click="decide(row, false)">{{ t('退回', 'Reject') }}</el-button>
          </template>
        </el-table-column>
      </el-table>
      <el-pagination v-if="total > pageSize" class="pagination" layout="total, prev, pager, next"
                     :total="total" :current-page="page" :page-size="pageSize"
                     @current-change="onPageChange" />
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request from '@/utils/request'
import { t } from '@/utils/i18n'

interface PendingRow {
  applicationNo: string
  entName: string
  productName: string
  standard: string
  submitTime: string
}

const rows = ref<PendingRow[]>([])
const loading = ref(false)
const acting = ref('')
const loadError = ref('')
const page = ref(1)
const pageSize = ref(20)
const total = ref(0)

function formatTime(value: unknown) {
  if (!value) return '—'
  return String(value).slice(0, 16).replace('T', ' ')
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const res: any = await request.get('/v1/gov/passport/pending', {
      params: { page: page.value, size: pageSize.value }
    })
    const list = Array.isArray(res?.data) ? res.data : []
    rows.value = list
    total.value = Number(res?.total ?? list.length)
  } catch (error: any) {
    rows.value = []
    total.value = 0
    loadError.value = t('护照申请加载失败：', 'Failed to load passport applications: ') + (error?.message || t('请稍后重试', 'Please try again later'))
  } finally {
    loading.value = false
  }
}

function onPageChange(next: number) {
  page.value = next
  void load()
}

async function decide(row: PendingRow, pass: boolean) {
  const title = pass ? t('护照初审通过', 'Approve Passport Application') : t('退回护照申请', 'Reject Passport Application')
  try {
    const prompt = await ElMessageBox.prompt(
      pass ? t('通过后生成核查任务，是否继续？', 'A verifier task will be created. Continue?') : t('请填写退回原因', 'Please enter the rejection reason'),
      title,
      {
        confirmButtonText: pass ? t('通过', 'Approve') : t('退回', 'Reject'),
        cancelButtonText: t('取消', 'Cancel'),
        inputType: 'textarea',
        inputPlaceholder: t('请填写初审意见', 'Enter review comment'),
        inputValidator: (value: string) => (value && value.trim() ? true : t('请填写初审意见', 'Please enter review comment'))
      }
    )
    acting.value = row.applicationNo
    const res: any = await request.post(`/v1/gov/passport/${encodeURIComponent(row.applicationNo)}/decide`, {
      decision: pass ? 'PASS' : 'REJECT',
      comment: prompt.value.trim()
    })
    if (res?.code !== 0) throw new Error(res?.msg || t('操作失败', 'Operation failed'))
    ElMessage.success(pass ? t('初审通过，已生成核查任务', 'Approved; verifier task created') : t('申请已退回', 'Application rejected'))
    if (rows.value.length <= 1 && page.value > 1) page.value--
    await load()
  } catch (error: any) {
    if (error === 'cancel' || error === 'close') return
    ElMessage.error(t('操作失败：', 'Operation failed: ') + (error?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    acting.value = ''
  }
}

onMounted(load)
</script>

<style scoped lang="scss">
.load-error { margin-bottom: 16px; }
.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12px; }
.pagination { margin-top: 14px; justify-content: flex-end; }
</style>
