<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('开放 API 管理', 'Open API Management') }}</div>
      <div class="sub">{{ t('API Key 仅存 SHA-256 哈希，不存明文；按接口 scope 校验并按分钟限流；明文密钥只在签发时显示一次', 'API Keys only store SHA-256 hash, never plaintext. Verified by API scope and rate-limited per minute. Plaintext key shown only once at issuance.') }}</div>
    </div>

    <el-alert v-if="loadError" type="error" :closable="false" show-icon :title="t('API Key 列表加载失败', 'Failed to load API Key list')" class="err" />

    <div class="page-card">
      <div class="toolbar">
        <el-button type="primary" @click="openCreate">{{ t('签发 API Key', 'Issue API Key') }}</el-button>
        <el-button :loading="loading" @click="load">{{ t('刷新', 'Refresh') }}</el-button>
        <span class="dim">{{ t('开放接口前缀 /api/v1/open/**，请求头 X-API-Key', 'Open API prefix /api/v1/open/**, header X-API-Key') }}</span>
      </div>
      <el-table :data="rows" size="small" v-loading="loading" :empty-text="t('暂无 API Key', 'No API Keys')">
        <el-table-column prop="keyName" :label="t('名称', 'Name')" min-width="150" />
        <el-table-column prop="orgId" :label="t('归属机构', 'Owner Org')" width="100" />
        <el-table-column prop="roleKey" :label="t('角色', 'Role')" width="100" />
        <el-table-column prop="scope" label="Scope" min-width="200" />
        <el-table-column prop="rateLimitPerMin" :label="t('限流/分钟', 'Rate Limit/min')" width="100" />
        <el-table-column :label="t('状态', 'Status')" width="90">
          <template #default="{ row }">
            <el-tag :type="row.status === 'ACTIVE' ? 'success' : 'info'" size="small" round>
              {{ row.status === 'ACTIVE' ? t('有效', 'Active') : row.status === 'DISABLED' ? t('已停用', 'Disabled') : row.status }}
            </el-tag>
          </template>
        </el-table-column>
        <el-table-column :label="t('创建时间', 'Created At')" width="160">
          <template #default="{ row }">{{ fmt(row.createTime) }}</template>
        </el-table-column>
        <el-table-column :label="t('操作', 'Actions')" width="100" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 'ACTIVE'" link type="danger" size="small" @click="revoke(row)">{{ t('吊销', 'Revoke') }}</el-button>
            <span v-else class="dim">—</span>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <el-dialog v-model="createVisible" :title="t('签发 API Key', 'Issue API Key')" width="520px">
      <el-form label-width="110px" label-position="left">
        <el-form-item :label="t('密钥名称', 'Key Name')"><el-input v-model="form.keyName" :placeholder="t('如：贵州银行对接', 'e.g.: Guizhou Bank Integration')" /></el-form-item>
        <el-form-item :label="t('归属机构 ID', 'Owner Org ID')"><el-input-number v-model="form.orgId" :min="1" style="width: 100%" /></el-form-item>
        <el-form-item :label="t('角色', 'Role')">
          <el-select v-model="form.roleKey" style="width: 100%">
            <el-option label="enterprise" value="enterprise" />
            <el-option label="agency" value="agency" />
            <el-option label="gov" value="gov" />
            <el-option label="national" value="national" />
          </el-select>
        </el-form-item>
        <el-form-item label="Scope">
          <el-input v-model="form.scope" :placeholder="t('open:read,open:passport,open:verify', 'open:read,open:passport,open:verify')" />
        </el-form-item>
        <el-form-item :label="t('限流/分钟', 'Rate Limit/min')"><el-input-number v-model="form.rateLimitPerMin" :min="1" :max="6000" /></el-form-item>
        <el-form-item :label="t('备注', 'Remark')"><el-input v-model="form.remark" :placeholder="t('可选', 'Optional')" /></el-form-item>
      </el-form>
      <div class="hint">scope {{ t('说明', 'note') }}：open:read {{ t('基础只读', 'basic read') }}；open:passport {{ t('护照查询', 'passport query') }}；open:verify {{ t('验真类接口', 'verify APIs') }}。</div>
      <template #footer>
        <el-button @click="createVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="creating" @click="submitCreate">{{ t('签发', 'Issue') }}</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="keyVisible" :title="t('API Key 已生成（仅显示一次）', 'API Key Generated (Shown Only Once)')" width="560px">
      <el-alert type="warning" :closable="false" show-icon :title="t('请立即复制保存；关闭后无法再次查看明文，只能吊销后重新签发', 'Copy and save immediately. Plaintext cannot be viewed again after close. Can only revoke and reissue.')" class="err" />
      <div class="key-box">
        <code>{{ newKey }}</code>
        <el-button size="small" @click="copyKey">{{ t('复制', 'Copy') }}</el-button>
      </div>
      <template #footer>
        <el-button type="primary" @click="keyVisible = false">{{ t('我已保存', 'I Have Saved It') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import request, { unwrapData } from '@/utils/request'
import { t } from '@/utils/i18n'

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
    if (!Array.isArray(data)) throw new Error(t('响应格式不正确', 'Response format is incorrect'))
    rows.value = data
  } catch (e: any) {
    rows.value = []
    loadError.value = t('API Key 列表加载失败', 'Failed to load API Key list') + '：' + (e?.message || t('请稍后重试', 'Please try again later'))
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
  if (!form.keyName.trim()) { ElMessage.warning(t('请填写密钥名称', 'Please fill in key name')); return }
  creating.value = true
  try {
    const res: any = await request.post('/v1/admin/api-key', { ...form, keyName: form.keyName.trim() })
    if (res?.code !== 0 || !res.data?.apiKey) throw new Error(res?.message || t('签发生成失败', 'Issue generation failed'))
    newKey.value = res.data.apiKey
    createVisible.value = false
    keyVisible.value = true
    await load()
  } catch (e: any) {
    ElMessage.error(t('签发失败', 'Issue failed') + '：' + (e?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    creating.value = false
  }
}

async function copyKey() {
  try {
    await navigator.clipboard.writeText(newKey.value)
    ElMessage.success(t('已复制到剪贴板', 'Copied to clipboard'))
  } catch {
    ElMessage.info(t('复制失败，请手动选中复制', 'Copy failed, please select and copy manually'))
  }
}

async function revoke(row: KeyRow) {
  try {
    await ElMessageBox.confirm(
      t('确认吊销「{name}」？吊销后该 Key 立即失效。', 'Confirm revoke "{name}"? Key will be disabled immediately.').replace('{name}', row.keyName),
      t('吊销 API Key', 'Revoke API Key'),
      { type: 'warning' }
    )
  } catch {
    return
  }
  try {
    const res: any = await request.post(`/v1/admin/api-key/${row.id}/revoke`, { reason: t('管理员吊销', 'Admin Revoke') })
    if (res?.code !== 0) throw new Error(res?.message || t('吊销失败', 'Revoke failed'))
    ElMessage.success(t('已吊销', 'Revoked'))
    await load()
  } catch (e: any) {
    ElMessage.error(t('吊销失败', 'Revoke failed') + '：' + (e?.message || t('请稍后重试', 'Please try again later')))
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
