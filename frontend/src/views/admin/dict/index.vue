<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('系统数据字典与基础配置', 'System Data Dictionary & Basic Configuration') }}</div>
      <div class="sub">{{ t('统一维护行业分类、物料分类、核算方法等基础字典，以及平台级运行参数；所有改动实时写入数据库，供各业务规则直接读取', 'Unified maintenance of industry classification, material classification, accounting method dictionaries and platform-level runtime params. All changes written to DB in real time for business rules to read directly.') }}</div>
    </div>

    <div class="layout">
      <!-- 左：字典分类（数据库） -->
      <div class="page-card side">
        <div class="page-card-title"><h3>{{ t('字典分类', 'Dictionary Categories') }}</h3><el-button link type="primary" size="small" :icon="Plus" @click="openCat">{{ t('新增', 'Add') }}</el-button></div>
        <div class="dict-nav" v-loading="loadingTypes">
          <div v-for="d in types" :key="d.dictCode" class="nav-item" :class="{ active: curCode === d.dictCode }" @click="curCode = d.dictCode">
            <el-icon :size="15"><component :is="iconOf(d.dictCode)" /></el-icon>
            <span class="nav-name">{{ d.dictName }}</span>
            <span class="nav-count">{{ countOf(d.dictCode) }}</span>
          </div>
          <el-empty v-if="!types.length" :description="t('暂无字典分类', 'No dictionary categories')" :image-size="60" />
        </div>
        <div class="side-tip"><el-icon><InfoFilled /></el-icon>{{ t('字典项按分类维护，保存后立即写入数据库并生效', 'Dictionary items are maintained by category. Saved items are immediately written to DB and take effect.') }}</div>
      </div>

      <!-- 右：字典项 -->
      <div class="page-card main">
        <div class="page-card-title">
          <h3>{{ curType?.dictName || '—' }}<span class="code">（{{ curCode }}）</span></h3>
          <div class="toolbar">
            <el-input v-model="kw" :placeholder="t('搜索名称 / 编码', 'Search name / code')" clearable style="width: 190px" :prefix-icon="Search" />
            <el-button type="primary" :icon="Plus" :disabled="!curCode" @click="openAdd">{{ t('新增字典项', 'Add Dictionary Item') }}</el-button>
          </div>
        </div>
        <el-table :data="filtered" size="small" stripe v-loading="loadingItems" max-height="430" :empty-text="t('暂无字典项', 'No dictionary items')">
          <el-table-column prop="itemValue" :label="t('字典编码', 'Dict Code')" width="130">
            <template #default="{ row }"><span class="mono">{{ row.itemValue }}</span></template>
          </el-table-column>
          <el-table-column prop="itemLabel" :label="t('名称', 'Name')" min-width="120" show-overflow-tooltip />
          <el-table-column prop="sort" :label="t('排序', 'Sort')" width="56" align="center" />
          <el-table-column :label="t('状态', 'Status')" width="72">
            <template #default="{ row }">
              <el-tag size="small" :type="row.enabled ? 'success' : 'info'" round>{{ row.enabled ? t('启用', 'Enabled') : t('停用', 'Disabled') }}</el-tag>
            </template>
          </el-table-column>
          <el-table-column :label="t('操作', 'Actions')" width="120">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="openEdit(row)">{{ t('编辑', 'Edit') }}</el-button>
              <el-button link :type="row.enabled ? 'warning' : 'success'" size="small" @click="toggleItem(row)">{{ row.enabled ? t('停用', 'Disable') : t('启用', 'Enable') }}</el-button>
              <el-button link type="danger" size="small" @click="removeItem(row)">{{ t('删除', 'Delete') }}</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <!-- 平台配置（sys_config，读库） -->
    <div class="page-card config-card">
      <div class="page-card-title"><h3>{{ t('平台基础配置（sys_config）', 'Platform Basic Configuration (sys_config)') }}</h3><el-button size="small" @click="loadConfig">{{ t('刷新', 'Refresh') }}</el-button></div>
      <el-table :data="configs" size="small" stripe v-loading="loadingConfig" :empty-text="t('暂无配置项', 'No config items')">
        <el-table-column prop="configKey" :label="t('配置键', 'Config Key')" width="190">
          <template #default="{ row }"><span class="mono">{{ row.configKey }}</span></template>
        </el-table-column>
        <el-table-column prop="configDesc" :label="t('说明', 'Description')" min-width="120" show-overflow-tooltip />
        <el-table-column :label="t('值', 'Value')" min-width="150">
          <template #default="{ row }">
            <el-input v-model="row.configValue" size="small" :type="row.isSecret ? 'password' : 'text'" :show-password="!!row.isSecret" />
          </template>
        </el-table-column>
        <el-table-column :label="t('敏感', 'Sensitive')" width="56" align="center">
          <template #default="{ row }">{{ row.isSecret ? t('是', 'Yes') : t('否', 'No') }}</template>
        </el-table-column>
        <el-table-column :label="t('操作', 'Actions')" width="64">
          <template #default="{ row }">
            <el-button link type="primary" size="small" @click="saveConfigRow(row)">{{ t('保存', 'Save') }}</el-button>
          </template>
        </el-table-column>
      </el-table>
    </div>

    <!-- 字典项弹窗 -->
    <el-dialog v-model="dlg" :title="editing ? t('编辑字典项', 'Edit Dictionary Item') : t('新增字典项', 'Add Dictionary Item') + ' · ' + (curType?.dictName || '')" width="460px">
      <el-form label-width="90px">
        <el-form-item :label="t('字典编码', 'Dict Code')"><el-input v-model="form.itemValue" :placeholder="t('如 IND-COAL', 'e.g.: IND-COAL')" /></el-form-item>
        <el-form-item :label="t('名称', 'Name')"><el-input v-model="form.itemLabel" /></el-form-item>
        <el-form-item :label="t('排序', 'Sort')"><el-input-number v-model="form.sort" :min="0" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dlg = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="saving" @click="saveItem">{{ t('确定', 'OK') }}</el-button>
      </template>
    </el-dialog>

    <!-- 新增分类弹窗 -->
    <el-dialog v-model="catDlg" :title="t('新增字典分类', 'Add Dictionary Category')" width="440px">
      <el-form label-width="90px">
        <el-form-item :label="t('分类名称', 'Category Name')"><el-input v-model="catForm.dictName" :placeholder="t('如 温室气体类型', 'e.g.: GHG Type')" /></el-form-item>
        <el-form-item :label="t('分类编码', 'Category Code')"><el-input v-model="catForm.dictCode" :placeholder="t('如 GHG_TYPE', 'e.g.: GHG_TYPE')" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="catDlg = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="savingCat" @click="saveCat">{{ t('确定', 'OK') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Search, InfoFilled } from '@element-plus/icons-vue'
import request from '@/utils/request'
import { t } from '@/utils/i18n'
import type { ApiResult } from '@/types/api'
import { errorMessage } from '@/types/api'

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
    const r = await request.get('/v1/admin/dict/types') as ApiResult<DictType[]>
    types.value = Array.isArray(r?.data) ? r.data : []
    if (!curCode.value && types.value.length) curCode.value = types.value[0].dictCode
  } catch (e) {
    ElMessage.error(t('字典分类加载失败', 'Failed to load dict categories') + '：' + errorMessage(e, t('请稍后重试', 'Please try again later')))
  } finally { loadingTypes.value = false }
}
async function loadItems() {
  loadingItems.value = true
  try {
    const r = await request.get('/v1/admin/dict/items') as ApiResult<DictItem[]>
    items.value = Array.isArray(r?.data) ? r.data : []
  } catch (e) {
    ElMessage.error(t('字典项加载失败', 'Failed to load dict items') + '：' + errorMessage(e, t('请稍后重试', 'Please try again later')))
  } finally { loadingItems.value = false }
}
async function loadConfig() {
  loadingConfig.value = true
  try {
    const r = await request.get('/v1/admin/dict/config') as ApiResult<ConfigRow[]>
    configs.value = Array.isArray(r?.data) ? r.data : []
  } catch (e) {
    ElMessage.error(t('配置加载失败', 'Failed to load config') + '：' + errorMessage(e, t('请稍后重试', 'Please try again later')))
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
  if (!form.itemValue.trim() || !form.itemLabel.trim()) { ElMessage.warning(t('请填写编码与名称', 'Please fill in code and name')); return }
  saving.value = true
  try {
    if (editing.value && form.id) {
      await request.put('/v1/admin/dict/items/' + form.id, { itemLabel: form.itemLabel, itemValue: form.itemValue, sort: form.sort, enabled: form.enabled })
    } else {
      await request.post('/v1/admin/dict/types/' + curCode.value + '/items', { itemLabel: form.itemLabel, itemValue: form.itemValue, sort: form.sort, enabled: 1 })
    }
    ElMessage.success(t('已保存', 'Saved') + '：' + form.itemLabel)
    dlg.value = false
    await loadItems()
  } catch (e) {
    ElMessage.error(t('保存失败', 'Save failed') + '：' + errorMessage(e, t('请稍后重试', 'Please try again later')))
  } finally { saving.value = false }
}
async function toggleItem(row: DictItem) {
  try {
    await request.put('/v1/admin/dict/items/' + row.id, { enabled: row.enabled ? 0 : 1 })
    ElMessage.success(t('状态已更新', 'Status updated'))
    await loadItems()
  } catch (e) {
    ElMessage.error(t('更新失败', 'Update failed') + '：' + errorMessage(e, t('请稍后重试', 'Please try again later')))
  }
}
async function removeItem(row: DictItem) {
  try {
    await ElMessageBox.confirm(t('确认删除字典项「{label}」？', 'Confirm delete dict item "{label}"?').replace('{label}', row.itemLabel), t('删除确认', 'Delete Confirmation'), { type: 'warning' })
  } catch { return }
  try {
    await request.delete('/v1/admin/dict/items/' + row.id)
    ElMessage.success(t('已删除', 'Deleted'))
    await loadItems()
  } catch (e) {
    ElMessage.error(t('删除失败', 'Delete failed') + '：' + errorMessage(e, t('请稍后重试', 'Please try again later')))
  }
}
function openCat() { Object.assign(catForm, { dictName: '', dictCode: '' }); catDlg.value = true }
async function saveCat() {
  if (!catForm.dictName.trim() || !catForm.dictCode.trim()) { ElMessage.warning(t('请填写分类名称与编码', 'Please fill in category name and code')); return }
  savingCat.value = true
  try {
    await request.post('/v1/admin/dict/types', { dictName: catForm.dictName, dictCode: catForm.dictCode.toUpperCase(), status: 'ENABLED' })
    ElMessage.success(t('字典分类已创建', 'Dict category created'))
    catDlg.value = false
    await loadTypes()
    curCode.value = catForm.dictCode.toUpperCase()
  } catch (e) {
    ElMessage.error(t('创建失败', 'Create failed') + '：' + errorMessage(e, t('编码可能已存在', 'Code may already exist')))
  } finally { savingCat.value = false }
}
async function saveConfigRow(row: ConfigRow) {
  try {
    await request.put('/v1/admin/dict/config', { id: row.id, configKey: row.configKey, configValue: row.configValue, configDesc: row.configDesc, isSecret: row.isSecret })
    ElMessage.success(t('配置已保存', 'Config saved') + '：' + row.configKey)
  } catch (e) {
    ElMessage.error(t('保存失败', 'Save failed') + '：' + errorMessage(e, t('请稍后重试', 'Please try again later')))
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
