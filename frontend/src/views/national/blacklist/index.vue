<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">黑名单通报系统</div>
      <div class="sub">涉嫌数据造假、违规核算的企业纳入全国黑名单；名单与处置状态均来自后端接口</div>
      <div class="banner-actions">
        <el-button type="danger" :icon="Plus" @click="openAdd">新增通报</el-button>
        <el-button :icon="Refresh" :loading="loading" @click="load">刷新名单</el-button>
      </div>
    </div>

    <div class="stat-grid">
      <StatCard label="已冻结企业" :value="stat.frozen" icon="Lock" tint="#ff5f56" suffix=" 家" extra="当前名单" :animated="false" />
      <StatCard label="观察期企业" :value="stat.observing" icon="View" tint="#ffb020" suffix=" 家" extra="限期整改跟踪" :animated="false" />
      <StatCard label="已通报" :value="stat.notified" icon="BellFilled" tint="#00d1ff" suffix=" 家" extra="当前名单" :animated="false" />
    </div>

    <div class="page-card">
      <el-table :data="list" size="small" v-loading="loading" empty-text="暂无黑名单通报记录">
        <el-table-column label="违规企业" min-width="190">
          <template #default="{ row }">
            <div class="ent-cell">
              <el-avatar :size="28" class="ent-avatar">{{ row.entName?.slice(0, 1) || '?' }}</el-avatar>
              <div>
                <div class="ent-name">{{ row.entName || '—' }}</div>
                <div class="dim mono">{{ row.evidenceNo || '暂无证据编号' }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column prop="reason" label="违规事项" min-width="250" show-overflow-tooltip />
        <el-table-column label="严重级别" width="110">
          <template #default="{ row }">
            <el-tag :type="row.severity === 'HIGH' ? 'danger' : 'warning'" size="small" round effect="dark">{{ row.severity === 'HIGH' ? '重大违规' : '一般违规' }}</el-tag>
          </template>
        </el-table-column>
        <el-table-column label="处置状态" width="120">
          <template #default="{ row }"><el-tag :type="statusType(row.penaltyStatus)" size="small" round>{{ statusText(row.penaltyStatus) }}</el-tag></template>
        </el-table-column>
        <el-table-column prop="source" label="证据来源" width="110"><template #default="{ row }"><span class="dim">{{ row.source || '—' }}</span></template></el-table-column>
        <el-table-column label="通报时间" width="150"><template #default="{ row }">{{ fmt(row.createTime) }}</template></el-table-column>
        <el-table-column label="处置操作" width="200" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.penaltyStatus !== 'FROZEN'" link type="danger" size="small" @click="freeze(row)">冻结权限</el-button>
            <el-button v-else link type="success" size="small" @click="release(row)">解除冻结</el-button>
            <el-button link type="primary" size="small" @click="detail(row)">通报详情</el-button>
          </template>
        </el-table-column>
      </el-table>
      <div class="note-row">
        <el-icon><Warning /></el-icon>
        <span>冻结与解除冻结以后端返回的操作结果为准；接口失败时不会本地修改处置状态。</span>
      </div>
    </div>

    <el-dialog v-model="addVisible" title="新增全国黑名单通报" width="560px">
      <el-form label-width="100px">
        <el-form-item label="企业名称"><el-input v-model="form.entName" placeholder="请输入企业名称" /></el-form-item>
        <el-form-item label="违规事项"><el-input v-model="form.reason" type="textarea" :rows="3" placeholder="描述违规事实（核算造假 / 数据篡改等）" /></el-form-item>
        <el-form-item label="严重级别">
          <el-radio-group v-model="form.severity">
            <el-radio value="HIGH">重大违规</el-radio>
            <el-radio value="MEDIUM">一般违规</el-radio>
          </el-radio-group>
        </el-form-item>
        <el-form-item label="证据来源">
          <el-select v-model="form.source" style="width: 100%">
            <el-option label="数据核查" value="数据核查" />
            <el-option label="海关协查" value="海关协查" />
            <el-option label="匿名举报" value="匿名举报" />
            <el-option label="第三方审计" value="第三方审计" />
          </el-select>
        </el-form-item>
        <el-form-item label="证据编号"><el-input v-model="form.evidenceNo" placeholder="选填，由后端保存，不自动生成" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="addVisible = false">取消</el-button>
        <el-button type="danger" :loading="submitting" @click="submitAdd">确认通报</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh, Warning } from '@element-plus/icons-vue'
import request, { unwrapData } from '@/utils/request'
import StatCard from '@/components/StatCard.vue'

interface Row {
  id?: number
  entName: string
  reason: string
  severity: string
  penaltyStatus: string
  source: string
  evidenceNo: string
  createTime?: string
}

const list = ref<Row[]>([])
const loading = ref(false)
const addVisible = ref(false)
const submitting = ref(false)
const form = reactive({ entName: '', reason: '', severity: 'HIGH', source: '数据核查', evidenceNo: '' })

const stat = computed(() => ({
  frozen: list.value.filter((row) => row.penaltyStatus === 'FROZEN').length,
  observing: list.value.filter((row) => row.penaltyStatus === 'OBSERVING').length,
  notified: list.value.filter((row) => row.penaltyStatus === 'NOTIFIED').length
}))

function fmt(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '—'
}

function statusType(status: string) {
  return status === 'FROZEN' ? 'danger' as const : status === 'OBSERVING' ? 'warning' as const : 'info' as const
}

function statusText(status: string) {
  return status === 'FROZEN' ? '已冻结' : status === 'OBSERVING' ? '观察期' : status === 'NOTIFIED' ? '已通报' : '未知'
}

async function load() {
  loading.value = true
  try {
    const data = unwrapData<Row[]>(await request.get('/v1/national/blacklist/list'))
    if (!Array.isArray(data)) throw new Error('黑名单响应格式不正确')
    list.value = data
  } catch {
    list.value = []
    ElMessage.error('黑名单加载失败，请稍后重试')
  } finally {
    loading.value = false
  }
}

function openAdd() {
  Object.assign(form, { entName: '', reason: '', severity: 'HIGH', source: '数据核查', evidenceNo: '' })
  addVisible.value = true
}

async function freeze(row: Row) {
  try {
    await ElMessageBox.confirm('冻结后该企业将被禁止提交核算数据，并同步全国 / 省 / 市三级监管端。确认冻结？', '冻结权限', { type: 'warning', confirmButtonText: '确认冻结', cancelButtonText: '取消' })
  } catch {
    return
  }
  try {
    const data = unwrapData<{ frozen?: boolean }>(await request.post('/v1/national/blacklist/freeze', { id: row.id, entName: row.entName }))
    if (!data?.frozen) throw new Error('后端未确认冻结成功')
    row.penaltyStatus = 'FROZEN'
    ElMessage.success('已冻结：' + row.entName)
  } catch (error: any) {
    ElMessage.error('冻结失败：' + (error?.message || '请稍后重试'))
  }
}

async function release(row: Row) {
  try {
    await ElMessageBox.confirm('解除冻结后企业转为观察期，继续接受跟踪核查。确认解除？', '解除冻结', { type: 'info', confirmButtonText: '确认解除', cancelButtonText: '取消' })
  } catch {
    return
  }
  try {
    const data = unwrapData<{ released?: boolean }>(await request.post('/v1/national/blacklist/release', { id: row.id, entName: row.entName }))
    if (!data?.released) throw new Error('后端未确认解除冻结成功')
    row.penaltyStatus = 'OBSERVING'
    ElMessage.success('已解除冻结，转为观察期：' + row.entName)
  } catch (error: any) {
    ElMessage.error('解除失败：' + (error?.message || '请稍后重试'))
  }
}

async function submitAdd() {
  if (!form.entName.trim() || !form.reason.trim()) {
    ElMessage.warning('请填写企业名称与违规事项')
    return
  }
  submitting.value = true
  try {
    await request.post('/v1/national/blacklist/add', {
      entName: form.entName.trim(),
      reason: form.reason.trim(),
      severity: form.severity,
      source: form.source,
      evidenceNo: form.evidenceNo.trim()
    })
    addVisible.value = false
    ElMessage.success('通报已提交后端')
    await load()
  } catch (error: any) {
    ElMessage.error('通报提交失败：' + (error?.message || '请稍后重试'))
  } finally {
    submitting.value = false
  }
}

function detail(row: Row) {
  ElMessage.info('证据链：' + (row.evidenceNo || '暂无编号') + ' · ' + (row.source || '暂无来源'))
}

onMounted(load)
</script>

<style scoped lang="scss">
.banner-actions { margin-top: 16px; display: flex; gap: 12px; }
.stat-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; margin-bottom: 16px; }
.note-row { margin-top: 14px; display: flex; gap: 8px; align-items: center; font-size: 12.5px; color: var(--qn-text-3); }
.mono { font-family: ui-monospace, Consolas, monospace; font-size: 11.5px; }
.dim { color: var(--qn-text-3); font-size: 11.5px; }
.ent-cell { display: flex; align-items: center; gap: 10px; }
.ent-avatar { background: linear-gradient(135deg, #ff5f56, #a06bff); color: #fff; font-size: 13px; flex-shrink: 0; }
.ent-name { font-weight: 600; }
@media (max-width: 900px) { .stat-grid { grid-template-columns: 1fr; } }
</style>
