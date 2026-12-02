<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">开放 API 管理</div>
      <div class="sub">API Key 仅存 SHA-256 哈希，不存明文；按接口 scope 校验并按分钟限流；明文密钥只在签发时显示一次</div>
    </div>

    <el-alert v-if="loadError" type="error" :closable="false" show-icon title="API Key 列表加载失败" class="err" />

    <div class="page-card">
      <div class="toolbar">
        <el-button type="primary" @click="openCreate">签发 API Key</el-button>
        <el-button :loading="loading" @click="load">刷新</el-button>
        <span class="dim">开放接口前缀 /api/v1/open/**，请求头 X-API-Key</span>
      </div>
      <el-table :data="rows" size="small" v-loading="loading" empty-text="暂无 API Key">
        <el-table-column prop="keyName" label="名称" min-width="150" />
        <el-table-column prop="orgId" label="归属机构" width="100" />
        <el-table-column prop="roleKey" label="角色" width="100" />
        <el-table-column prop="scope" label="Scope" min-width="200" />
        <el-table-column prop="rateLimitPerMin" label="限流/分钟" width="100" />
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small" round>
              {{ row.status === 'ACTIVE' ? '有效' : row.status === 'DISABLED' ? '已停用' : row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="160">
          <template #default="{ row }">{{ fmt(row.createTime) }}</template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 'ACTIVE'" link type="danger" size="small" @click="revoke(row)">吊销</el-button>
            <span v-else class="dim">—</span>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="createVisible" title="签发 API Key" width="520px">
      <el-form label-width="110px" label-position="left">
        <el-form-item label="密钥名称"><el-input v-model="form.keyName" placeholder="如：贵州银行对接" /></el-form-item>
        <el-form-item label="归属机构 ID"><el-input-number v-model="form.orgId" :min="1" style="width: 100%" /></el-form-item>
        <el-form-item label="角色">
          <el-select v-model="form.roleKey" style="width: 100%">
            <el-option label="企业 enterprise" value="enterprise" />
            <el-option label="核查机构 agency" value="agency" />
            <el-option label="省厅 gov" value="gov" />
            <el-option label="国家 national" value="national" />
          </el-select>
        </el-form-item>
        <el-form-item label="Scope">
          <el-input v-model="form.scope" placeholder="open:read,open:passport,open:verify" />
        </el-form-item>
        <el-form-item label="限流/分钟"><el-input-number v-model="form.rateLimitPerMin" :min="1" :max="6000" /></el-form-item>
        <el-form-item label="备注"><el-input v-model="form.remark" placeholder="可选" /></el-form-item>
      </el-form>
      <div class="hint">scope 说明：open:read 基础只读；open:passport 护照查询；open:verify 验真类接口。</div>
      <template #footer>
        <el-button @click="createVisible = false">取消</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">签发</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="keyVisible" title="API Key 已生成（仅显示一次）" width="560px">
      <el-alert type="warning" :closable="false" show-icon title="请立即复制保存；关闭后无法再次查看明文，只能吊销后重新签发" class="err" />
      <div class="key-box">
        <code>{{ newKey }}</code>
        <el-button size="small" @click="copyKey">复制</el-button>
      </div>
      <template #footer>
        <el-button type="primary" @click="keyVisible = false">我已保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request, { unwrapData } from '@/utils/request'

interface KeyRow {
  id: number
  keyName: string
  orgId: number
  roleKey: string
  scope: string
  rateLimitPerMin: number
  status: string
  remark?: string
  createTime?: string
}

const rows = ref<KeyRow[]>([])
const loading = ref(false)
const loadError = ref('')
const createVisible = ref(false)
const creating = ref(false)
const keyVisible = ref(false)
const newKey = ref('')
const form = reactive({
  keyName: '',
  orgId: 1001,
  roleKey: 'enterprise',
  scope: 'open:read,open:verify',
  rateLimitPerMin: 600,
  remark: ''
})

function fmt(v?: string) {
  return v ? String(v).replace('T', ' ').slice(0, 19) : '—'
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const data = unwrapData<KeyRow[]>(await request.get('/v1/admin/api-key'))
    if (!Array.isArray(data)) throw new Error('响应格式不正确')
    rows.value = data
  } catch (e: any) {
    rows.value = []
    loadError.value = 'API Key 列表加载失败：' + (e?.message || '请稍后重试')
  } finally {
    loading.value = false
  }
}

function openCreate() {
  form.keyName = ''
  form.remark = ''
  createVisible.value = true
}

async function submitCreate() {
  if (!form.keyName.trim()) { ElMessage.warning('请填写密钥名称'); return }
  creating.value = true
  try {
    const res: any = await request.post('/v1/admin/api-key', { ...form, keyName: form.keyName.trim() })
    if (res?.code !== 0 || !res.data?.apiKey) throw new Error(res?.message || '签发生成失败')
    newKey.value = res.data.apiKey
    createVisible.value = false
    keyVisible.value = true
    await load()
  } catch (e: any) {
    ElMessage.error('签发失败：' + (e?.message || '请稍后重试'))
  } finally {
    creating.value = false
  }
}

async function copyKey() {
  try {
    await navigator.clipboard.writeText(newKey.value)
    ElMessage.success('已复制到剪贴板')
  } catch {
    ElMessage.info('复制失败，请手动选中复制')
  }
}

async function revoke(row: KeyRow) {
  try {
    await ElMessageBox.confirm(`确认吊销「${row.keyName}」？吊销后该 Key 立即失效。`, '吊销 API Key', { type: 'warning' })
  } catch {
    return
  }
  try {
    const res: any = await request.post(`/v1/admin/api-key/${row.id}/revoke`, { reason: '管理员吊销' })
    if (res?.code !== 0) throw new Error(res?.message || '吊销失败')
    ElMessage.success('已吊销')
    await load()
  } catch (e: any) {
    ElMessage.error('吊销失败：' + (e?.message || '请稍后重试'))
  }
}

onMounted(load)
</script>

<style scoped lang="scss">
.err { margin-bottom: 14px; }
.toolbar { display: flex; align-items: center; gap: 10px; margin-bottom: 12px; }
.dim { font-size: 12px; color: var(--qn-text-3); }
.hint { font-size: 11.5px; color: var(--qn-text-3); margin: -4px 0 8px; }
.key-box { display: flex; align-items: center; gap: 10px; margin-top: 12px; padding: 12px 14px; border-radius: 10px;
  background: #f5f8fb; border: 1px dashed var(--qn-border);
  code { flex: 1; font-family: ui-monospace, Consolas, monospace; font-size: 13px; word-break: break-all; color: #0f2744; } }
</style>
