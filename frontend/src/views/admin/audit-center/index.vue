<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('全链路操作审计与可信存证中心', 'Full-chain Operation Audit & Trusted Notarization Center') }}</div>
      <div class="sub">{{ t('操作日志、变更快照与哈希存证均从后端读取；验链由后端重算，前端不生成哈希或模拟篡改', 'Operation logs, change snapshots and hash notarization are all read from backend. Chain verification is recalculated by backend. Frontend does not generate hash or simulate tampering.') }}</div>
    </div>

    <div v-if="logsLoaded || resourcesLoaded" class="stat-grid">
      <StatCard v-if="logsLoaded" :label="t('操作日志总量', 'Total Operation Logs')" :value="logsTotal" icon="DataLine" tint="#00b581" extra="sys_audit_log" :animated="false" />
      <StatCard v-if="logsLoaded" :label="t('当前页记录', 'Current Page Records')" :value="logRows.length" icon="Document" tint="#4da3ff" :extra="t('第', 'Page') + ' ' + page + ' ' + t('页', '')" :animated="false" />
      <StatCard v-if="resourcesLoaded" :label="t('存证资源', 'Notarized Resources')" :value="resources.length" icon="Link" tint="#a06bff" :extra="t('后端指纹比对结果', 'Backend fingerprint comparison result')" :animated="false" />
      <StatCard v-if="resourcesLoaded" :label="t('哈希异常', 'Hash Anomalies')" :value="alarmCount" icon="Warning" tint="#ff6b6b" :extra="t('链上哈希与现算指纹不一致', 'Chain hash mismatches current fingerprint')" :animated="false" />
    </div>

    <el-alert v-if="logError" class="error-alert" :title="logError" type="error" show-icon :closable="false" />
    <el-alert v-if="hashError" class="error-alert" :title="hashError" type="error" show-icon :closable="false" />

    <div class="page-card">
      <el-tabs v-model="tab">
        <el-tab-pane :label="t('全量操作日志追踪', 'Full Operation Log Tracking')" name="log" />
        <el-tab-pane :label="t('数据变更快照比对', 'Data Change Snapshot Diff')" name="diff" />
        <el-tab-pane :label="'SHA-256 ' + t('哈希校验预警', 'Hash Verification Alert') + (resourcesLoaded ? ' (' + alarmCount + ')' : '')" name="hash" />
      </el-tabs>

      <!-- 操作日志 -->
      <div v-if="tab === 'log'" class="pane">
        <div class="toolbar">
          <el-select v-model="module" :placeholder="t('全部模块', 'All Modules')" clearable style="width: 150px" @change="searchLogs">
            <el-option v-for="item in moduleOptions" :key="item.value" :label="item.label" :value="item.value" />
          </el-select>
          <el-input
            v-model="kw"
            :placeholder="t('搜索操作人 / 对象', 'Search operator / target')"
            clearable
            style="width: 210px"
            :prefix-icon="Search"
            @keyup.enter="searchLogs"
          />
          <el-button :icon="Search" @click="searchLogs">{{ t('查询', 'Search') }}</el-button>
          <el-button plain :icon="Download" :disabled="!logRows.length" @click="exportLog">{{ t('导出当前页', 'Export Current Page') }}</el-button>
        </div>
        <el-table :data="logRows" size="small" v-loading="logsLoading" :empty-text="t('暂无操作审计日志', 'No operation audit logs')">
          <el-table-column prop="time" :label="t('时间', 'Time')" width="150" />
          <el-table-column prop="operator" :label="t('操作人', 'Operator')" width="128">
            <template #default="{ row }">
              <div class="op-cell"><span class="op-avatar">{{ row.operator.charAt(0) }}</span>{{ row.operator }}</div>
            </template>
          </el-table-column>
          <el-table-column prop="module" :label="t('模块', 'Module')" width="100"><template #default="{ row }">{{ $dict('MODULE', row.module) }}</template></el-table-column>
          <el-table-column prop="action" :label="t('操作行为', 'Action')" min-width="180" show-overflow-tooltip />
          <el-table-column :label="t('请求参数', 'Request Params')" min-width="260">
            <template #default="{ row }">
              <el-popover placement="top-start" :width="460" trigger="hover" :show-after="250">
                <template #reference>
                  <span class="req-summary mono" :class="{ dim: row.before === '—' }">
                    {{ formatRequest(row.before) }}
                  </span>
                </template>
                <pre class="json-preview">{{ prettyJson(row.before) }}</pre>
              </el-popover>
            </template>
          </el-table-column>
          <el-table-column :label="t('结果', 'Result')" width="96">
            <template #default="{ row }">
              <el-tag size="small" :type="resultTagType(row.after)" round>{{ row.after }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column prop="ip" label="IP" width="128"><template #default="{ row }"><span class="mono">{{ row.ip }}</span></template></el-table-column>
          <el-table-column :label="t('响应状态', 'Response Status')" width="100">
            <template #default="{ row }">
              <el-tag size="small" :type="statusTagType(row.status)" round>{{ row.status ?? '—' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column :label="t('快照', 'Snapshot')" width="84">
            <template #default="{ row }">
              <el-button v-if="row.id != null" link type="primary" size="small" @click="openDiff(row.id)">
                {{ row.hasSnapshot ? t('比对', 'Diff') : t('查看', 'View') }}
              </el-button>
              <span v-else class="dim">—</span>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination
          v-if="logsTotal > 0"
          class="pagination"
          :current-page="page"
          :page-size="size"
          :total="logsTotal"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadLogs"
          @size-change="changeSize"
        />
      </div>

      <!-- 变更快照 -->
      <div v-if="tab === 'diff'" class="pane">
        <div class="toolbar">
          <span class="dim">{{ t('选择一条审计记录，逐字段对比后端返回的修改前 / 修改后快照：', 'Select an audit record to diff the before / after snapshots returned by backend, field by field:') }}</span>
          <el-select v-model="curChange" :placeholder="t('选择变更记录', 'Select Change Record')" style="width: 440px" @change="loadChange">
            <el-option
              v-for="item in changes"
              :key="item.id"
              :label="item.time + ' · ' + item.operator + ' · ' + item.module + (item.hasSnapshot ? t(' · 有快照', ' · With Snapshot') : t(' · 无快照', ' · No Snapshot'))"
              :value="item.id"
            />
          </el-select>
        </div>
        <el-alert v-if="changeError" :title="changeError" type="error" show-icon :closable="false" />
        <div v-if="changeLoading" class="pane-loading"><el-icon class="is-loading"><Loading /></el-icon>{{ t('正在加载变更快照', 'Loading change snapshot') }}</div>
        <div v-else-if="cur && !cur.snapshotAvailable" class="snapshot-empty">
          <el-empty :description="t('该记录未采集字段级快照', 'This record has no field-level snapshot collected')" :image-size="80" />
          <div class="snapshot-meta">
            <div><span class="f-key">{{ t('操作行为', 'Action') }}</span>{{ cur.action || '—' }}</div>
            <div><span class="f-key">{{ t('执行结果', 'Result') }}</span>{{ cur.result || '—' }} / {{ cur.responseStatus ?? '—' }}</div>
            <div class="req-block-row"><span class="f-key">{{ t('请求参数', 'Request Params') }}</span><pre class="json-block">{{ prettyJson(cur.requestParams) }}</pre></div>
            <div v-if="cur.traceId"><span class="f-key">traceId</span><span class="mono">{{ cur.traceId }}</span></div>
          </div>
          <div class="dim-note"><el-icon><InfoFilled /></el-icon>{{ cur.message || t('历史日志或非变更类操作（登录、导出、扫描等）不产生字段级快照。', 'History logs or non-change operations (login, export, scan etc.) do not produce field-level snapshots.') }}</div>
        </div>
        <div v-else-if="cur" class="snap-grid">
          <div class="snap-card before">
            <div class="sc-head"><el-icon><Clock /></el-icon>{{ t('修改前快照', 'Before Snapshot') }}<span class="sc-tag">before</span></div>
            <div v-for="key in diffKeys" :key="'before-' + key" class="field-row" :class="{ changed: isChanged(key) }">
              <span class="f-key">{{ key }}</span><span class="f-val">{{ formatVal(cur.before?.[key]) }}</span>
              <span v-if="isChanged(key)" class="f-flag">{{ t('已变更', 'Changed') }}</span>
            </div>
            <el-empty v-if="!diffKeys.length" :description="t('暂无修改前字段', 'No before fields')" :image-size="60" />
          </div>
          <div class="snap-arrow"><el-icon :size="22"><Right /></el-icon><span>{{ changedCount }} {{ t('个字段发生变化', ' fields changed') }}</span></div>
          <div class="snap-card after">
            <div class="sc-head"><el-icon><CircleCheck /></el-icon>{{ t('修改后快照', 'After Snapshot') }}<span class="sc-tag">after</span></div>
            <div v-for="key in diffKeys" :key="'after-' + key" class="field-row" :class="{ changed: isChanged(key) }">
              <span class="f-key">{{ key }}</span><span class="f-val">{{ formatVal(cur.after?.[key]) }}</span>
              <span v-if="isChanged(key)" class="f-flag">{{ arrowSign(key) }}</span>
            </div>
            <el-empty v-if="!diffKeys.length" :description="t('暂无修改后字段', 'No after fields')" :image-size="60" />
          </div>
        </div>
        <el-empty v-else-if="!changeLoading && !changeError" :description="t('请选择一条审计记录查看快照', 'Please select an audit record to view snapshot')" :image-size="80" />
        <div class="dim-note"><el-icon><InfoFilled /></el-icon>{{ t('快照由后端 /api/v1/admin/audit-center/changes/{id} 返回，前端不构造 before / after 数据。', 'Snapshots are returned by backend /api/v1/admin/audit-center/changes/{id}. Frontend does not construct before / after data.') }}<span v-if="cur?.hashChainSeq"> · {{ t('关联链块序号', 'Linked block seq') }} <b class="mono">#{{ cur.hashChainSeq }}</b></span></div>
      </div>

      <!-- 哈希资源 -->
      <div v-if="tab === 'hash'" class="pane">
        <div class="alarm-strip" v-if="alarmList.length">
          <div class="alarm-item" v-for="item in alarmList" :key="item.name">
            <el-icon><Warning /></el-icon>
            <b>{{ item.name }}</b> {{ t('哈希指纹与链上存证不一致，请核查后端存证记录', 'Hash fingerprint mismatches chain notarization. Please check backend notarization records.') }}
          </div>
        </div>
        <div v-if="verifyResult" class="verify-summary" :class="{ bad: verifyResult.bad > 0 }">
          {{ t('最近后端验链', 'Latest Backend Verification') }}：{{ t('共', 'total') }} {{ verifyResult.total }} {{ t('条', '') }}，{{ t('异常', 'anomalies') }} {{ verifyResult.bad }} {{ t('条', '') }}，{{ t('时间', 'at') }} {{ formatTime(verifyResult.verifiedAt) }}
        </div>
        <div class="toolbar">
          <el-button type="primary" :loading="checking" @click="verifyChain"><el-icon><Refresh /></el-icon>{{ t('后端全量验链', 'Backend Full Chain Verify') }}</el-button>
          <el-button plain :loading="resourcesLoading" @click="loadResources"><el-icon><Refresh /></el-icon>{{ t('刷新核心资源指纹', 'Refresh Core Resource Fingerprints') }}</el-button>
        </div>
        <el-table :data="resources" size="small" v-loading="resourcesLoading" :empty-text="t('暂无真实哈希存证资源', 'No real hash notarization resources')">
          <el-table-column prop="name" :label="t('核心数据资源', 'Core Data Resource')" min-width="190" />
          <el-table-column prop="snap" :label="t('数据快照摘要', 'Data Snapshot Summary')" min-width="200" show-overflow-tooltip />
          <el-table-column :label="t('链上存证哈希', 'Chain Notarized Hash')" min-width="200">
            <template #default="{ row }"><span class="mono hash-text">{{ shortHash(row.chainHash) }}</span></template>
          </el-table-column>
          <el-table-column :label="t('现算哈希指纹', 'Currently Computed Fingerprint')" min-width="200">
            <template #default="{ row }"><span class="mono hash-text" :class="{ red: row.status === 'bad' }">{{ shortHash(row.nowHash) }}</span></template>
          </el-table-column>
          <el-table-column :label="t('后端比对结果', 'Backend Compare Result')" width="120">
            <template #default="{ row }">
              <el-tag size="small" :type="row.status === 'bad' ? 'danger' : row.status === 'ok' ? 'success' : 'info'" round>
                {{ row.status === 'bad' ? t('异常', 'Anomaly') : row.status === 'ok' ? t('一致', 'Consistent') : t('未知', 'Unknown') }}
              </el-tag>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Search, Download, Right, Clock, CircleCheck, InfoFilled, Warning, Refresh, Loading } from '@element-plus/icons-vue'
import request, { unwrapData } from '@/utils/request'
import StatCard from '@/components/StatCard.vue'
import { t } from '@/utils/i18n'

interface AuditLog {
  id?: number
  realName?: string
  username?: string
  module?: string
  action?: string
  requestParams?: string
  result?: string
  ip?: string
  responseStatus?: number | null
  operateTime?: string
  hasSnapshot?: boolean
}

interface AuditPage {
  total: number
  records: AuditLog[]
}

interface AuditRow {
  id?: number
  time: string
  operator: string
  module: string
  action: string
  before: string
  after: string
  ip: string
  status: number | null
  hasSnapshot: boolean
}

interface ChangeSnapshot {
  id?: number
  module?: string
  action?: string
  operator?: string
  time?: string
  before: Record<string, unknown> | null
  after: Record<string, unknown> | null
  snapshotAvailable?: boolean
  requestParams?: string
  result?: string
  responseStatus?: number | null
  resourceType?: string
  resourceKey?: string
  operation?: string
  traceId?: string
  message?: string
  changedFields?: string[]
  hashChainSeq?: number
}

interface HashResource {
  name: string
  snap: string
  chainHash: string
  nowHash: string
  status: 'ok' | 'bad' | string
}

interface VerifyResult {
  total: number
  bad: number
  verifiedAt?: string
}

const tab = ref('log')
const moduleOptions = computed(() => [
  { value: 'PASSPORT', label: t('护照签发', 'Passport Issue') },
  { value: 'FACTOR', label: t('因子库', 'Factor Library') },
  { value: 'REVIEW', label: t('初审', 'Preliminary Review') },
  { value: 'RBAC', label: 'RBAC' },
  { value: 'AUTH', label: t('登录', 'Login') },
  { value: 'REPORT', label: t('核算', 'Accounting') }
])
const module = ref('')
const kw = ref('')
const page = ref(1)
const size = ref(10)

const logRows = ref<AuditRow[]>([])
const logsTotal = ref(0)
const logsLoaded = ref(false)
const logsLoading = ref(false)
const logError = ref('')

const curChange = ref<number | null>(null)
const cur = ref<ChangeSnapshot | null>(null)
const changeLoading = ref(false)
const changeError = ref('')

const resources = ref<HashResource[]>([])
const resourcesLoaded = ref(false)
const resourcesLoading = ref(false)
const hashError = ref('')
const checking = ref(false)
const verifyResult = ref<VerifyResult | null>(null)

const changes = computed(() => logRows.value.filter((row) => row.id != null))
const alarmList = computed(() => resources.value.filter((row) => row.status === 'bad'))
const alarmCount = computed(() => alarmList.value.length)
const diffKeys = computed(() => {
  if (!cur.value) return []
  return [...new Set([
    ...Object.keys(cur.value.before || {}),
    ...Object.keys(cur.value.after || {}),
    ...(cur.value.changedFields || [])
  ])]
})
const changedCount = computed(() => diffKeys.value.filter(isChanged).length)

function formatTime(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '—'
}

function formatVal(value: unknown) {
  if (value === null || value === undefined || value === '') return '—'
  if (typeof value === 'object') return JSON.stringify(value)
  return String(value)
}

function shortValue(value: unknown) {
  if (value === null || value === undefined) return '—'
  if (typeof value === 'object') {
    const text = JSON.stringify(value)
    return text.length > 48 ? text.slice(0, 48) + '…' : text
  }
  const text = String(value)
  return text.length > 48 ? text.slice(0, 48) + '…' : text
}

function formatRequest(value?: string) {
  if (!value || value === '—') return '—'
  try {
    const parsed = JSON.parse(value)
    if (Array.isArray(parsed)) {
      return parsed.length ? `[${parsed.map(shortValue).join(', ')}]` : '[]'
    }
    if (parsed && typeof parsed === 'object') {
      const entries = Object.entries(parsed)
      return entries.length ? entries.map(([key, val]) => `${key}=${shortValue(val)}`).join(' · ') : '{}'
    }
    return shortValue(parsed)
  } catch {
    return value
  }
}

function prettyJson(value?: string) {
  if (!value || value === '—') return '—'
  try {
    return JSON.stringify(JSON.parse(value), null, 2)
  } catch {
    return value
  }
}

function resultTagType(result: string) {
  if (result === 'SUCCESS') return 'success' as const
  if (result === 'FAIL') return 'danger' as const
  return 'info' as const
}

function statusTagType(status: number | null) {
  if (!status) return 'info' as const
  return status >= 400 ? 'danger' as const : 'success' as const
}

function isChanged(key: string) {
  if (!cur.value) return false
  return JSON.stringify(cur.value.before?.[key]) !== JSON.stringify(cur.value.after?.[key])
}

function arrowSign(key: string) {
  if (!cur.value) return ''
  const before = cur.value.before?.[key]
  const after = cur.value.after?.[key]
  if (typeof before === 'number' && typeof after === 'number') return after >= before ? '↑ ' + t('增加', 'increase') : '↓ ' + t('减少', 'decrease')
  return t('内容修改', 'content modified')
}

function shortHash(value?: string) {
  return value ? '0x' + value.slice(0, 18) + '…' + value.slice(-10) : '—'
}

async function loadLogs() {
  logsLoading.value = true
  logError.value = ''
  try {
    const data = unwrapData<AuditPage>(await request.get('/v1/admin/audit-center/logs', {
      params: {
        page: page.value,
        size: size.value,
        module: module.value || undefined,
        kw: kw.value.trim() || undefined
      }
    }))
    if (!data || !Array.isArray(data.records)) throw new Error(t('审计日志响应格式不正确', 'Audit log response format is incorrect'))
    logsTotal.value = Number(data.total) || 0
    logRows.value = data.records.map((row) => ({
      id: row.id,
      time: formatTime(row.operateTime),
      operator: row.realName || row.username || t('未知操作人', 'Unknown Operator'),
      module: row.module || '—',
      action: row.action || '—',
      before: row.requestParams || '—',
      after: row.result || '—',
      ip: row.ip || '—',
      status: row.responseStatus ?? null,
      hasSnapshot: !!row.hasSnapshot
    }))
    logsLoaded.value = true
  } catch {
    logRows.value = []
    logsTotal.value = 0
    logsLoaded.value = false
    logError.value = t('操作审计日志加载失败', 'Failed to load operation audit logs')
  } finally {
    logsLoading.value = false
  }
}

function searchLogs() {
  page.value = 1
  curChange.value = null
  cur.value = null
  loadLogs()
}

function changeSize(value: number) {
  size.value = value
  page.value = 1
  loadLogs()
}

function exportLog() {
  if (!logRows.value.length) {
    ElMessage.warning(t('当前页暂无可导出的审计日志', 'No audit logs on current page to export'))
    return
  }
  const head = [t('时间', 'Time'), t('操作人', 'Operator'), t('模块', 'Module'), t('操作行为', 'Action'), t('请求参数', 'Request Params'), t('执行结果', 'Result'), 'IP', t('响应状态', 'Response Status')]
  const body = logRows.value.map((row) => [row.time, row.operator, row.module, row.action, row.before, row.after, row.ip, row.status ?? ''])
  const csv = '\uFEFF' + [head, ...body].map((row) => row.map((cell) => `"${String(cell).replace(/"/g, '""')}"`).join(',')).join('\r\n')
  const blob = new Blob([csv], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const anchor = document.createElement('a')
  anchor.href = url
  anchor.download = t('审计日志', 'Audit Logs') + '_第' + page.value + t('页', '') + '_' + new Date().toISOString().slice(0, 10) + '.csv'
  anchor.click()
  URL.revokeObjectURL(url)
  ElMessage.success(t(`已导出当前页 ${logRows.value.length} 条审计日志`, `Exported ${logRows.value.length} audit logs from current page`))
}

function openDiff(id: number) {
  curChange.value = id
  tab.value = 'diff'
  loadChange()
}

async function loadChange() {
  cur.value = null
  changeError.value = ''
  if (curChange.value == null) return
  changeLoading.value = true
  try {
    const data = unwrapData<ChangeSnapshot>(await request.get(`/v1/admin/audit-center/changes/${curChange.value}`))
    if (!data) throw new Error(t('变更快照响应为空', 'Change snapshot response is empty'))
    cur.value = {
      ...data,
      before: data.before && typeof data.before === 'object' ? data.before : null,
      after: data.after && typeof data.after === 'object' ? data.after : null,
      changedFields: Array.isArray(data.changedFields) ? data.changedFields : []
    }
  } catch {
    changeError.value = t('变更快照加载失败', 'Failed to load change snapshot')
  } finally {
    changeLoading.value = false
  }
}

async function loadResources() {
  resourcesLoading.value = true
  hashError.value = ''
  try {
    const data = unwrapData<HashResource[]>(await request.get('/v1/admin/audit-center/hash/resources'))
    if (!Array.isArray(data)) throw new Error(t('哈希资源响应格式不正确', 'Hash resource response format is incorrect'))
    resources.value = data
    resourcesLoaded.value = true
  } catch {
    resources.value = []
    resourcesLoaded.value = false
    hashError.value = t('哈希存证资源加载失败', 'Failed to load hash notarization resources')
  } finally {
    resourcesLoading.value = false
  }
}

async function verifyChain() {
  checking.value = true
  hashError.value = ''
  try {
    const data = unwrapData<VerifyResult>(await request.post('/v1/admin/audit-center/hash/verify'))
    if (!data) throw new Error(t('验链响应为空', 'Chain verification response is empty'))
    verifyResult.value = data
    if (data.bad > 0) ElMessage.warning(t(`后端验链完成：${data.bad} 条异常`, `Backend chain verification complete: ${data.bad} anomalies`))
    else ElMessage.success(t(`后端验链完成：${data.total} 条记录全部一致`, `Backend chain verification complete: all ${data.total} records consistent`))
    await loadResources()
  } catch {
    verifyResult.value = null
    hashError.value = t('后端全量验链失败', 'Backend full chain verification failed')
  } finally {
    checking.value = false
  }
}

onMounted(() => {
  loadLogs()
  loadResources()
})
</script>

<style scoped lang="scss">
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; margin-bottom: 16px; }
.pane { padding-top: 8px; }
.toolbar { display: flex; gap: 10px; align-items: center; flex-wrap: wrap; margin-bottom: 14px;
  .dim { font-size: 11.5px; color: var(--qn-text-3); } }
.pagination { margin-top: 14px; justify-content: flex-end; }
.pane-loading { display: flex; align-items: center; justify-content: center; gap: 8px; min-height: 180px; color: var(--qn-text-3); }
.op-cell { display: flex; align-items: center; gap: 8px; }
.op-avatar { width: 26px; height: 26px; border-radius: 50%; background: linear-gradient(135deg, #00b581, #00d1ff); color: #fff; display: inline-flex; align-items: center; justify-content: center; font-size: 12px; font-weight: 600; }
.diff-cell { display: flex; align-items: center; gap: 6px; font-size: 11.5px;
  .old { color: #f56c6c; background: #fff1f0; padding: 2px 6px; border-radius: 4px; }
  .new { color: #00a97e; background: #eefaf5; padding: 2px 6px; border-radius: 4px; } }
.req-summary { display: block; width: 100%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; font-size: 11.5px; color: #40566d; }
.json-preview { margin: 0; max-height: 320px; overflow: auto; font-size: 11.5px; line-height: 1.55; white-space: pre-wrap; word-break: break-all; }
.json-block { margin: 0; max-height: 220px; overflow: auto; font-size: 11.5px; line-height: 1.55; white-space: pre-wrap; word-break: break-all; background: #f6f8fb; border-radius: 8px; padding: 8px 10px; flex: 1; }
.req-block-row { align-items: flex-start !important; > .f-key { padding-top: 8px; } }
.mono { font-family: ui-monospace, Consolas, monospace; font-size: 11.5px; &.dim { color: var(--qn-text-3); } &.red { color: #e04635; } }
.hash-text { font-size: 11.5px; color: #4d6c89; word-break: break-all; }
.dim { color: var(--qn-text-3); font-size: 12px; }

.snap-grid { display: grid; grid-template-columns: 1fr 130px 1fr; gap: 14px; align-items: center; }
.snap-card { border: 1px solid var(--qn-border); border-radius: 14px; padding: 16px 18px; background: #fbfcfe;
  &.before { border-color: #ffd6d2; background: #fffafa; }
  &.after { border-color: #bfe9da; background: #f8fdfb; } }
.sc-head { display: flex; align-items: center; gap: 8px; font-size: 13.5px; font-weight: 700; color: var(--qn-text); margin-bottom: 12px;
  .before & .el-icon { color: #f56c6c; }
  .after & .el-icon { color: #00b581; } }
.sc-tag { margin-left: auto; font-size: 10.5px; font-family: ui-monospace, monospace; padding: 1px 8px; border-radius: 10px;
  .before & { background: #fff1f0; color: #e04635; }
  .after & { background: #eafaf4; color: #009c6d; } }
.field-row { display: flex; align-items: baseline; gap: 10px; padding: 8px 10px; border-radius: 8px; font-size: 12.5px; margin-bottom: 4px; background: rgba(255,255,255,0.6);
  &.changed { background: rgba(255,205,80,0.16); box-shadow: inset 2px 0 0 #f5a623; } }
.f-key { width: 96px; flex-shrink: 0; color: var(--qn-text-3); font-size: 11.5px; }
.f-val { flex: 1; color: var(--qn-text); font-variant-numeric: tabular-nums; word-break: break-all; }
.f-flag { font-size: 10.5px; padding: 0 8px; border-radius: 8px; background: #fff3df; color: #b8790a; }
.snap-arrow { text-align: center; color: var(--qn-primary); display: flex; flex-direction: column; align-items: center; gap: 6px;
  span { font-size: 11px; color: var(--qn-text-3); } }
.dim-note { margin-top: 12px; font-size: 11px; color: var(--qn-text-3); display: flex; align-items: flex-start; gap: 5px; line-height: 1.6; }
.snapshot-empty { border: 1px dashed var(--qn-border); border-radius: 14px; padding: 10px 18px 16px; background: #fbfcfe; }
.snapshot-meta { display: flex; flex-direction: column; gap: 8px; padding: 4px 12px 8px;
  > div { display: flex; align-items: baseline; gap: 10px; font-size: 12.5px; color: var(--qn-text); word-break: break-all; } }

.alarm-strip { display: flex; flex-direction: column; gap: 8px; margin-bottom: 14px; }
.alarm-item { display: flex; align-items: center; gap: 8px; font-size: 12.5px; color: #e04635; background: #fff5f4; border: 1px solid #ffd6d2; border-radius: 10px; padding: 9px 14px;
  b { color: #b63020; } }
.verify-summary { margin-bottom: 14px; padding: 10px 14px; border-radius: 10px; background: #eefaf5; color: #08775b; font-size: 12.5px;
  &.bad { background: #fff5f4; color: #b63020; } }
.error-alert { margin-bottom: 14px; }
@media (max-width: 1100px) { .stat-grid { grid-template-columns: 1fr 1fr; } .snap-grid { grid-template-columns: 1fr; } }
</style>
