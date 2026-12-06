<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('供应链协同', 'Supply Chain') }}</div>
      <div class="sub">{{ t('登记上游供应商资质与联系信息，查看后端返回的关联物料流转', 'Register upstream supplier profiles and view the material flows returned by the backend') }}</div>
    </div>

    <el-alert v-if="loadError" class="error-alert" type="error" :closable="false" show-icon
      :title="loadError" />

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('伙伴档案', 'Partner Profiles') }}</h3>
        <div class="toolbar">
          <el-input v-model="keyword" :placeholder="t('搜索伙伴 / 信用代码', 'Search partner / credit code')" clearable style="width: 230px" :prefix-icon="Search" />
          <el-select v-model="statusFilter" style="width: 120px" clearable :placeholder="t('全部状态', 'All Statuses')">
            <el-option :label="t('合作中', 'Active')" value="合作中" /><el-option :label="t('停用', 'Inactive')" value="停用" />
          </el-select>
          <el-button type="primary" :icon="Plus" @click="openAdd">{{ t('新增伙伴', 'Add Partner') }}</el-button>
        </div>
      </div>

      <el-table :data="filtered" size="small" v-loading="loading">
        <el-table-column prop="name" :label="t('伙伴', 'Partner')" min-width="170">
          <template #default="{ row }">
            <div class="sup-cell">
              <span class="sup-avatar" :style="{ background: row.color }">{{ row.name.slice(0, 1) }}</span>
              <div>
                <div class="sup-name">{{ row.name }}</div>
                <div class="sup-dim">{{ typeText(row.type) }}<template v-if="row.region"> · {{ row.region }}</template></div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="cert" :label="t('信用代码 / 资质', 'Credit Code / Cert')" min-width="180" />
        <el-table-column :label="t('联系人', 'Contact')" width="130">
          <template #default="{ row }">
            <div class="sup-name">{{ row.contactName || '—' }}</div>
            <div class="sup-dim">{{ row.contactPhone || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column prop="scope" :label="t('供应 / 采购品类', 'Scope')" min-width="130" />
        <el-table-column :label="t('状态', 'Status')" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === '合作中' ? 'success' : 'info'" size="small" round>{{ statusText(row.status) }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('操作', 'Actions')" width="130">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="onDetail(row)">{{ t('详情', 'Detail') }}</el-button>
            <el-button link type="warning" size="small" @click="onWarn(row)">{{ t('资质提醒', 'Cert Reminder') }}</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <EmptyState :type="keyword || statusFilter ? 'search' : 'default'"
            :title="keyword || statusFilter ? t('未找到匹配伙伴', 'No matching partner') : t('暂无伙伴档案', 'No partner profiles')"
            :desc="keyword || statusFilter ? t('请调整搜索关键词或状态筛选', 'Adjust the keyword or status filter') : t('登记供应链伙伴后，档案将在这里展示', 'Registered partners appear here')" />
        </template>
      </el-table>
    </div>

    <el-dialog v-model="editVisible" :title="t('新增供应链伙伴', 'Add Supply Chain Partner')" width="560px" @closed="resetForm">
      <el-form :label-width="locale === 'zh' ? '90px' : '140px'">
        <el-form-item :label="t('伙伴名称', 'Partner Name')"><el-input v-model="newSup.name" :placeholder="t('企业全称', 'Full company name')" /></el-form-item>
        <el-form-item :label="t('伙伴类型', 'Partner Type')">
          <el-radio-group v-model="newSup.partnerType">
            <el-radio value="SUPPLIER">{{ t('供应商', 'Supplier') }}</el-radio>
            <el-radio value="CUSTOMER">{{ t('客户', 'Customer') }}</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item :label="t('供应品类', 'Scope')"><el-input v-model="newSup.scope" :placeholder="t('如：原煤 / 电力 / 公路运输', 'e.g. raw coal / power / road freight')" /></el-form-item>
        <el-form-item :label="t('信用代码', 'Credit Code')"><el-input v-model="newSup.cert" :placeholder="t('统一社会信用代码或资质编号', 'Unified social credit code or certificate no.')" /></el-form-item>
        <el-form-item :label="t('联系人', 'Contact')"><el-input v-model="newSup.contactName" /></el-form-item>
        <el-form-item :label="t('联系电话', 'Phone')"><el-input v-model="newSup.contactPhone" /></el-form-item>
        <el-form-item :label="t('所在地', 'Region')"><el-input v-model="newSup.region" :placeholder="t('如：贵州贵阳', 'e.g. Guiyang, Guizhou')" /></el-form-item>
      </el-form>
      <el-alert class="form-note" type="info" :closable="false" show-icon
        :title="t('当前接口仅支持伙伴档案登记，附件上传与哈希归档尚未接入。', 'This API only registers partner profiles; attachment upload and hash notarization are not wired yet.')" />
      <template #footer>
        <el-button @click="editVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="submitting" @click="onAdd">{{ t('登记入库', 'Register') }}</el-button>
      </template>
    </el-dialog>

    <!-- 伙伴档案详情弹窗 -->
    <el-dialog v-model="detailVisible" :title="t('伙伴档案 · ', 'Partner Profile · ') + (detailRow?.name ?? '')" width="680px">
      <template v-if="detailRow">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item :label="t('伙伴名称', 'Partner Name')">{{ detailRow.name }}</el-descriptions-item>
          <el-descriptions-item :label="t('合作状态', 'Status')">
            <el-tag :type="detailRow.status === '合作中' ? 'success' : 'info'" size="small" round>{{ statusText(detailRow.status) }}</el-tag>
          </el-descriptions-item>
          <el-descriptions-item :label="t('伙伴类型', 'Partner Type')">{{ typeText(detailRow.type) }}</el-descriptions-item>
          <el-descriptions-item :label="t('所在地', 'Region')">{{ detailRow.region || '—' }}</el-descriptions-item>
          <el-descriptions-item :label="t('供应品类', 'Scope')">{{ detailRow.scope }}</el-descriptions-item>
          <el-descriptions-item :label="t('信用代码 / 资质', 'Credit Code / Cert')">{{ detailRow.cert }}</el-descriptions-item>
          <el-descriptions-item :label="t('联系人', 'Contact')">{{ detailRow.contactName || '—' }}</el-descriptions-item>
          <el-descriptions-item :label="t('联系电话', 'Phone')">{{ detailRow.contactPhone || '—' }}</el-descriptions-item>
        </el-descriptions>

        <div class="flow-title">{{ t('关联物料流转', 'Linked Material Flows') }}</div>
        <el-table :data="detailFlows" size="small" border>
          <el-table-column prop="material" :label="t('物料', 'Material')" min-width="120" />
          <el-table-column prop="period" :label="t('周期', 'Period')" width="90" />
          <el-table-column :label="t('数量', 'Quantity')" width="110" align="right">
            <template #default="{ row }">{{ row.quantity }} {{ row.unit }}</template>
          </el-table-column>
          <el-table-column :label="t('运输', 'Transport')" width="80">
            <template #default="{ row }">{{ $dict('TRANSPORT_MODE', row.transportMode) }}</template>
          </el-table-column>
          <el-table-column :label="t('分配排放(tCO₂e)', 'Allocated (tCO₂e)')" min-width="120" align="right">
            <template #default="{ row }">{{ row.allocatedEmission ?? '—' }}</template>
          </el-table-column>
          <template #empty>
            <EmptyState :title="t('暂无关联物料流转', 'No material flows')" :desc="t('后端暂未返回该伙伴的流转记录', 'Backend returned no flows for this partner')" />
          </template>
        </el-table>
      </template>
      <template #footer><el-button type="primary" @click="detailVisible = false">{{ t('关闭', 'Close') }}</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Plus, Search } from '@element-plus/icons-vue'
import request from '@/utils/request'
import EmptyState from '@/components/EmptyState.vue'
import { locale, t } from '@/utils/i18n'

interface Supplier {
  id?: number
  name: string
  partnerType?: string
  type: string
  creditCode?: string
  cert: string
  contactName?: string
  contactPhone?: string
  scope: string
  region?: string
  status: string
  statusCode?: string
  color: string
}

interface Flow {
  id?: number
  partnerId?: number
  partner?: string
  material: string
  quantity: number
  unit: string
  period: string
  transportMode?: string
  allocatedEmission?: number
}

const palette = ['#00b581', '#00d1ff', '#a06bff', '#4da3ff', '#f59e0b']

function typeText(v?: string) {
  if (v === '供应商') return t('供应商', 'Supplier')
  if (v === '客户') return t('客户', 'Customer')
  return v || '—'
}
function statusText(v?: string) {
  if (v === '合作中') return t('合作中', 'Active')
  if (v === '停用') return t('停用', 'Inactive')
  return v || '—'
}
const loading = ref(false)
const submitting = ref(false)
const loadError = ref('')
const keyword = ref('')
const statusFilter = ref('')
const editVisible = ref(false)
const list = ref<Supplier[]>([])
const flows = ref<Flow[]>([])

const newSup = reactive({ name: '', partnerType: 'SUPPLIER', scope: '', cert: '', contactName: '', contactPhone: '', region: '' })

function normalize(rows: any[]): Supplier[] {
  return rows.map((row, index) => ({
    ...row,
    type: row.type || (row.partnerType === 'CUSTOMER' ? '客户' : '供应商'),
    cert: row.creditCode || row.cert || '—',
    scope: row.scope || '—',
    status: row.status || (row.statusCode === 'ENABLED' ? '合作中' : '停用'),
    color: palette[index % palette.length]
  }))
}

async function loadSuppliers() {
  loading.value = true
  try {
    const response: any = await request.get('/v1/enterprise/supply/suppliers')
    const rows: any[] = Array.isArray(response?.data) ? response.data : []
    // 后端演示降级记录没有持久化 id，不作为真实伙伴档案展示。
    list.value = normalize(rows.filter((row) => row.id != null))
  } catch (error: any) {
    list.value = []
    loadError.value = t('伙伴档案加载失败：', 'Failed to load partners: ') + (error?.message || t('请稍后重试', 'Please try again later'))
  } finally {
    loading.value = false
  }
}

async function loadFlows() {
  try {
    const response: any = await request.get('/v1/enterprise/supply/flows')
    const rows: Flow[] = Array.isArray(response?.data) ? response.data : []
    flows.value = rows.filter((row) => row.id != null)
  } catch (error: any) {
    flows.value = []
    loadError.value = t('物料流转加载失败：', 'Failed to load material flows: ') + (error?.message || t('请稍后重试', 'Please try again later'))
  }
}

const filtered = computed(() =>
  list.value.filter(
    (row) =>
      (!keyword.value || row.name.includes(keyword.value) || row.cert.includes(keyword.value)) &&
      (!statusFilter.value || row.status === statusFilter.value)
  )
)

function openAdd() {
  editVisible.value = true
}

function resetForm() {
  Object.assign(newSup, { name: '', partnerType: 'SUPPLIER', scope: '', cert: '', contactName: '', contactPhone: '', region: '' })
}

async function onAdd() {
  if (!newSup.name.trim()) {
    ElMessage.warning(t('请填写伙伴名称', 'Please enter partner name'))
    return
  }
  submitting.value = true
  try {
    const response: any = await request.post('/v1/enterprise/supply/suppliers', {
      name: newSup.name.trim(),
      partnerType: newSup.partnerType,
      scope: newSup.scope.trim(),
      creditCode: newSup.cert.trim(),
      contactName: newSup.contactName.trim(),
      contactPhone: newSup.contactPhone.trim(),
      region: newSup.region.trim()
    })
    if (!response?.data?.saved || response.data.id == null) {
      throw new Error(t('后端未返回已持久化的伙伴档案', 'Backend did not confirm save'))
    }
    ElMessage.success(t('伙伴「', 'Partner "') + newSup.name + t('」已登记入库', '" registered'))
    editVisible.value = false
    await Promise.all([loadSuppliers(), loadFlows()])
  } catch (error: any) {
    ElMessage.error(t('登记失败：', 'Registration failed: ') + (error?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    submitting.value = false
  }
}

async function onWarn(row: Supplier) {
  try {
    const response: any = await request.post('/v1/enterprise/supply/tasks', {
      partnerId: row.id,
      taskType: 'DATA_COLLECT',
      title: t('资质更新提醒：', 'Qualification update reminder: ') + row.name,
      content: t('请更新资质证照、合同附件与本期物料流转数据。', 'Please update qualification certificates, contract attachments and material flow data for this period.')
    })
    if (!response?.data?.saved || response.data.id == null) {
      throw new Error(t('后端未返回已持久化的协同任务', 'Backend did not confirm task'))
    }
    ElMessage.warning(row.name + t(' 已生成资质更新协同任务', ': compliance task created'))
  } catch (error: any) {
    ElMessage.error(t('协同任务创建失败：', 'Task creation failed: ') + (error?.message || t('请稍后重试', 'Please try again later')))
  }
}

const detailVisible = ref(false)
const detailRow = ref<Supplier | null>(null)
const detailFlows = computed(() => {
  const partnerId = detailRow.value?.id
  return partnerId ? flows.value.filter((flow) => flow.partnerId === partnerId) : []
})

function onDetail(row: Supplier) {
  detailRow.value = row
  detailVisible.value = true
}

onMounted(async () => {
  loadError.value = ''
  await Promise.all([loadSuppliers(), loadFlows()])
})
</script>

<style scoped lang="scss">
.error-alert { margin-bottom: 16px; }
.form-note { margin-top: 8px; }
.toolbar { display: flex; gap: 10px; }
.sup-cell { display: flex; align-items: center; gap: 10px; }
.sup-avatar { width: 34px; height: 34px; border-radius: 9px; color: #fff; display: flex; align-items: center; justify-content: center; font-size: 15px; font-weight: 600; }
.sup-name { font-size: 13px; color: var(--qn-text); }
.sup-dim { font-size: 11.5px; color: var(--qn-text-3); margin-top: 1px; }
.flow-title { margin: 16px 0 8px; font-size: 13px; font-weight: 600; color: var(--qn-text-2); }
@media (max-width: 1100px) { .toolbar { flex-wrap: wrap; } }
</style>
