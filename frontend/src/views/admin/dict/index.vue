<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">系统数据字典与基础配置</div>
      <div class="sub">统一维护行业分类、物料分类、核算方法等基础字典，以及平台级运行参数；所有改动实时写入数据库，供各业务规则直接读取</div>
    </div>

    <div class="layout">
      <!-- 左：字典分类（数据库） -->
      <div class="page-card side">
        <div class="page-card-title"><h3>字典分类</h3><el-button link type="primary" size="small" :icon="Plus" @click="openCat">新增</el-button></div>
        <div class="dict-nav" v-loading="loadingTypes">
          <div v-for="d in types" :key="d.dictCode" class="nav-item" :class="{ active: curCode === d.dictCode }" @click="curCode = d.dictCode">
            <el-icon :size="15"><component :is="iconOf(d.dictCode)" /></el-icon>
            <span class="nav-name">{{ d.dictName }}</span>
            <span class="nav-count">{{ countOf(d.dictCode) }}</span>
          </div>
          <el-empty v-if="!types.length" description="暂无字典分类" :image-size="60" />
        </div>
        <div class="side-tip"><el-icon><InfoFilled /></el-icon>字典项按分类维护，保存后立即写入数据库并生效</div>
      </div>

      <!-- 右：字典项 -->
      <div class="page-card main">
        <div class="page-card-title">
          <h3>{{ curType?.dictName || '—' }}<span class="code">（{{ curCode }}）</span></h3>
          <div class="toolbar">
            <el-input v-model="kw" placeholder="搜索名称 / 编码" clearable style="width: 190px" :prefix-icon="Search" />
            <el-button type="primary" :icon="Plus" :disabled="!curCode" @click="openAdd">新增字典项</el-button>
          </div>
        </div>
        <el-table :data="filtered" size="small" stripe v-loading="loadingItems" max-height="430" empty-text="暂无字典项">
          <el-table-column prop="itemValue" label="字典编码" width="130">
            <template #default="{ row }"><span class="mono">{{ row.itemValue }}</span></template>
          </el-table-column>
          <el-table-column prop="itemLabel" label="名称" min-width="120" show-overflow-tooltip />
          <el-table-column prop="sort" label="排序" width="56" align="center" />
          <el-table-column label="状态" width="72">
            <template #default="{ row }">
              <el-tag size="small" :type="row.enabled ? 'success' : 'info'" round>{{ row.enabled ? '启用' : '停用' }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="120">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="openEdit(row)">编辑</el-button>
              <el-button link :type="row.enabled ? 'warning' : 'success'" size="small" @click="toggleItem(row)">{{ row.enabled ? '停用' : '启用' }}</el-button>
              <el-button link type="danger" size="small" @click="removeItem(row)">删除</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <!-- 平台配置（sys_config，读库） -->
    <div class="page-card config-card">
      <div class="page-card-title"><h3>平台基础配置（sys_config）</h3><el-button size="small" @click="loadConfig">刷新</el-button></div>
      <el-table :data="configs" size="small" stripe v-loading="loadingConfig" empty-text="暂无配置项">
        <el-table-column prop="configKey" label="配置键" width="190">
          <template #default="{ row }"><span class="mono">{{ row.configKey }}</span></template>
        </el-table-column>
        <el-table-column prop="configDesc" label="说明" min-width="120" show-overflow-tooltip />
        <el-table-column label="值" min-width="150">
          <template #default="{ row }">
            <el-input v-model="row.configValue" size="small" :type="row.isSecret ? 'password' : 'text'" :show-password="!!row.isSecret" />
          </template>
        </el-table-column>
        <el-table-column label="敏感" width="56" align="center">
          <template #default="{ row }">{{ row.isSecret ? '是' : '否' }}</template>
        </el-table-column>
        <el-table-column label="操作" width="64">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="saveConfigRow(row)">保存</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 字典项弹窗 -->
    <el-dialog v-model="dlg" :title="editing ? '编辑字典项' : '新增字典项 · ' + (curType?.dictName || '')" width="460px">
      <el-form label-width="90px">
        <el-form-item label="字典编码"><el-input v-model="form.itemValue" placeholder="如 IND-COAL" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="form.itemLabel" /></el-form-item>
        <el-form-item label="排序"><el-input-number v-model="form.sort" :min="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dlg = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="saveItem">确定</el-button>
      </template>
    </el-dialog>

    <!-- 新增分类弹窗 -->
    <el-dialog v-model="catDlg" title="新增字典分类" width="440px">
      <el-form label-width="90px">
        <el-form-item label="分类名称"><el-input v-model="catForm.dictName" placeholder="如 温室气体类型" /></el-form-item>
        <el-form-item label="分类编码"><el-input v-model="catForm.dictCode" placeholder="如 GHG_TYPE" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="catDlg = false">取消</el-button>
        <el-button type="primary" :loading="savingCat" @click="saveCat">确定</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search, InfoFilled } from '@element-plus/icons-vue'
import request from '@/utils/request'

interface DictType { id?: number; dictCode: string; dictName: string; status?: string; remark?: string }
interface DictItem { id?: number; dictCode: string; itemLabel: string; itemValue: string; sort: number; enabled: number }
interface ConfigRow { id?: number; configKey: string; configValue: string; configDesc?: string; isSecret?: number }

const types = ref<DictType[]>([])
const items = ref<DictItem[]>([])
const configs = ref<ConfigRow[]>([])
const curCode = ref('')
const kw = ref('')
const loadingTypes = ref(false)
const loadingItems = ref(false)
const loadingConfig = ref(false)
const saving = ref(false)
const savingCat = ref(false)
const dlg = ref(false)
const editing = ref(false)
const catDlg = ref(false)
const form = reactive<DictItem>({ dictCode: '', itemLabel: '', itemValue: '', sort: 1, enabled: 1 })
const catForm = reactive({ dictName: '', dictCode: '' })

const curType = computed(() => types.value.find((t) => t.dictCode === curCode.value))
const filtered = computed(() => {
  const list = items.value.filter((i) => i.dictCode === curCode.value)
  const k = kw.value.trim().toLowerCase()
  return k ? list.filter((i) => i.itemLabel.toLowerCase().includes(k) || i.itemValue.toLowerCase().includes(k)) : list
})
const iconMap: Record<string, string> = {
  INDUSTRY_TYPE: 'Grid', PRODUCT_CATEGORY: 'Box', ACTIVITY_TYPE: 'Odometer', CALC_METHOD: 'TrendCharts',
  ENERGY_TYPE: 'Lightning', TRANSPORT_MODE: 'Van', COAL_QUALITY_LIMIT: 'Collection', GB21522_THRESHOLD: 'Warning', CBAM_FACTOR_YEAR: 'Ship'
}
function iconOf(code: string) { return iconMap[code] || 'Menu' }
function countOf(code: string) { return items.value.filter((i) => i.dictCode === code).length }

async function loadTypes() {
  loadingTypes.value = true
  try {
    const r: any = await request.get('/v1/admin/dict/types')
    types.value = Array.isArray(r?.data) ? r.data : []
    if (!curCode.value && types.value.length) curCode.value = types.value[0].dictCode
  } catch (e: any) {
    ElMessage.error('字典分类加载失败：' + (e?.message || '请稍后重试'))
  } finally { loadingTypes.value = false }
}
async function loadItems() {
  loadingItems.value = true
  try {
    const r: any = await request.get('/v1/admin/dict/items')
    items.value = Array.isArray(r?.data) ? r.data : []
  } catch (e: any) {
    ElMessage.error('字典项加载失败：' + (e?.message || '请稍后重试'))
  } finally { loadingItems.value = false }
}
async function loadConfig() {
  loadingConfig.value = true
  try {
    const r: any = await request.get('/v1/admin/dict/config')
    configs.value = Array.isArray(r?.data) ? r.data : []
  } catch (e: any) {
    ElMessage.error('配置加载失败：' + (e?.message || '请稍后重试'))
  } finally { loadingConfig.value = false }
}

function openAdd() {
  editing.value = false
  Object.assign(form, { id: undefined, dictCode: curCode.value, itemLabel: '', itemValue: '', sort: items.value.filter((i) => i.dictCode === curCode.value).length + 1, enabled: 1 })
  dlg.value = true
}
function openEdit(row: DictItem) {
  editing.value = true
  Object.assign(form, { ...row })
  dlg.value = true
}
async function saveItem() {
  if (!form.itemValue.trim() || !form.itemLabel.trim()) { ElMessage.warning('请填写编码与名称'); return }
  saving.value = true
  try {
    if (editing.value && form.id) {
      await request.put('/v1/admin/dict/items/' + form.id, { itemLabel: form.itemLabel, itemValue: form.itemValue, sort: form.sort, enabled: form.enabled })
    } else {
      await request.post('/v1/admin/dict/types/' + curCode.value + '/items', { itemLabel: form.itemLabel, itemValue: form.itemValue, sort: form.sort, enabled: 1 })
    }
    ElMessage.success('已保存：' + form.itemLabel)
    dlg.value = false
    await loadItems()
  } catch (e: any) {
    ElMessage.error('保存失败：' + (e?.message || '请稍后重试'))
  } finally { saving.value = false }
}
async function toggleItem(row: DictItem) {
  try {
    await request.put('/v1/admin/dict/items/' + row.id, { enabled: row.enabled ? 0 : 1 })
    ElMessage.success('状态已更新')
    await loadItems()
  } catch (e: any) {
    ElMessage.error('更新失败：' + (e?.message || '请稍后重试'))
  }
}
async function removeItem(row: DictItem) {
  try {
    await ElMessageBox.confirm('确认删除字典项「' + row.itemLabel + '」？', '删除确认', { type: 'warning' })
  } catch { return }
  try {
    await request.delete('/v1/admin/dict/items/' + row.id)
    ElMessage.success('已删除')
    await loadItems()
  } catch (e: any) {
    ElMessage.error('删除失败：' + (e?.message || '请稍后重试'))
  }
}
function openCat() { Object.assign(catForm, { dictName: '', dictCode: '' }); catDlg.value = true }
async function saveCat() {
  if (!catForm.dictName.trim() || !catForm.dictCode.trim()) { ElMessage.warning('请填写分类名称与编码'); return }
  savingCat.value = true
  try {
    await request.post('/v1/admin/dict/types', { dictName: catForm.dictName, dictCode: catForm.dictCode.toUpperCase(), status: 'ENABLED' })
    ElMessage.success('字典分类已创建')
    catDlg.value = false
    await loadTypes()
    curCode.value = catForm.dictCode.toUpperCase()
  } catch (e: any) {
    ElMessage.error('创建失败：' + (e?.message || '编码可能已存在'))
  } finally { savingCat.value = false }
}
async function saveConfigRow(row: ConfigRow) {
  try {
    await request.put('/v1/admin/dict/config', { id: row.id, configKey: row.configKey, configValue: row.configValue, configDesc: row.configDesc, isSecret: row.isSecret })
    ElMessage.success('配置已保存：' + row.configKey)
  } catch (e: any) {
    ElMessage.error('保存失败：' + (e?.message || '请稍后重试'))
  }
}

onMounted(async () => {
  await Promise.all([loadTypes(), loadItems(), loadConfig()])
})
</script>

<style scoped lang="scss">
.layout { display: grid; grid-template-columns: 248px minmax(0, 1fr); gap: 16px; align-items: start; }
.side { padding: 16px; min-width: 0; }
.main { min-width: 0; overflow: hidden; }
.dict-nav { display: flex; flex-direction: column; gap: 4px; max-height: 430px; overflow-y: auto; }
@media (max-width: 1280px) {
  .layout { grid-template-columns: 1fr; }
  .dict-nav { flex-direction: row; flex-wrap: wrap; max-height: none; overflow: visible; }
  .nav-item { padding: 7px 11px; }
  .nav-name { max-width: 150px; }
}
.nav-item { display: flex; align-items: center; gap: 9px; padding: 9px 11px; border-radius: 9px; cursor: pointer; color: var(--qn-text-2); font-size: 13px; transition: all .18s;
  &:hover { background: #f0f6f3; color: var(--qn-primary); }
  &.active { background: linear-gradient(90deg, rgba(0,181,129,0.12), rgba(0,209,255,0.06)); color: var(--qn-primary); font-weight: 600; box-shadow: inset 3px 0 0 var(--qn-primary); } }
.nav-name { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.nav-count { margin-left: auto; flex-shrink: 0; font-size: 11px; color: var(--qn-text-3); background: #eef2f7; border-radius: 10px; padding: 1px 8px;
  .active & { background: rgba(0,181,129,0.16); color: var(--qn-primary); } }
.side-tip { margin-top: 12px; font-size: 11px; color: var(--qn-text-3); line-height: 1.6; display: flex; gap: 6px; }
.toolbar { display: flex; gap: 10px; flex-wrap: wrap; }
.code { font-size: 12px; font-weight: 400; color: var(--qn-text-3); }
.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12px; color: #4d6c89; }
.config-card { margin-top: 16px; }
:deep(.el-table th), :deep(.el-table td) { padding: 7px 0; }
@media (max-width: 900px) { .layout { grid-template-columns: 1fr; } }
</style>
