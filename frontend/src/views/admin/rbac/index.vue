<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">RBAC 权限控制中心</div>
      <div class="sub">用户、角色与菜单均来自后端接口；用户状态、密码重置和角色绑定直接调用管理端 API</div>
    </div>

    <el-alert v-if="usersError" class="error-alert" title="用户数据加载失败" type="error" show-icon :closable="false" />
    <el-alert v-if="rolesError" class="error-alert" title="角色数据加载失败" type="error" show-icon :closable="false" />
    <el-alert v-if="menusError" class="error-alert" title="菜单数据加载失败" type="error" show-icon :closable="false" />

    <div class="page-card">
      <el-tabs v-model="tab">
        <el-tab-pane label="用户管理" name="users" />
        <el-tab-pane label="角色管理" name="roles" />
        <el-tab-pane label="菜单权限" name="menus" />
      </el-tabs>

      <!-- 用户：后端没有新增/编辑用户接口，因此只保留真实支持的操作 -->
      <div v-if="tab === 'users'" class="pane">
        <div class="pane-toolbar">
          <el-input
            v-model="userKw"
            placeholder="搜索用户姓名"
            clearable
            style="width: 220px"
            :prefix-icon="Search"
            @keyup.enter="searchUsers"
          />
          <el-button :icon="Search" @click="searchUsers">查询</el-button>
          <span class="dim">新增 / 编辑用户接口尚未提供，不在前端本地构造用户数据</span>
        </div>
        <el-table :data="users" size="small" v-loading="usersLoading" empty-text="暂无用户数据">
          <el-table-column prop="realName" label="姓名" width="120" />
          <el-table-column prop="username" label="账号" width="140"><template #default="{ row }"><span class="mono">{{ row.username }}</span></template></el-table-column>
          <el-table-column label="所属组织" min-width="130">
            <template #default="{ row }">{{ row.orgId == null ? '—' : '组织 ID：' + row.orgId }}</template>
          </el-table-column>
          <el-table-column label="数据范围" width="110">
            <template #default="{ row }"><el-tag size="small" type="warning" round effect="plain">{{ scopeOf(row) }}</el-tag></template>
          </el-table-column>
          <el-table-column label="已绑定角色" min-width="180">
            <template #default="{ row }">
              <el-tag v-for="name in row.roleNames" :key="name" size="small" round class="role-tag">{{ name }}</el-tag>
              <span v-if="!row.roleNames.length" class="dim">暂无绑定数据</span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="90">
            <template #default="{ row }"><el-tag size="small" :type="isEnabled(row) ? 'success' : 'info'" round>{{ isEnabled(row) ? '启用' : '停用' }}</el-tag></template>
          </el-table-column>
          <el-table-column label="操作" width="250" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="openBind(row)">绑定角色</el-button>
              <el-button link type="primary" size="small" @click="openInfo(row)">账号信息</el-button>
              <el-button link type="warning" size="small" @click="openReset(row)">重置密码</el-button>
              <el-button link :type="isEnabled(row) ? 'danger' : 'success'" size="small" :loading="statusLoading === row.username" @click="toggleUser(row)">
                {{ isEnabled(row) ? '停用' : '启用' }}
              </el-button>
            </template>
          </el-table-column>
        </el-table>
        <el-pagination
          v-if="usersTotal > 0"
          class="pagination"
          :current-page="page"
          :page-size="size"
          :total="usersTotal"
          :page-sizes="[10, 20, 50, 100]"
          layout="total, sizes, prev, pager, next"
          @current-change="loadUsers"
          @size-change="changeSize"
        />
      </div>

      <!-- 角色：仅展示后端真实字段 -->
      <div v-if="tab === 'roles'" class="pane">
        <div class="pane-toolbar">
          <el-button type="primary" :icon="Plus" @click="openRole">新增角色</el-button>
          <span class="dim">角色状态、权限码和用户数没有对应读取 / 更新接口，不做本地模拟</span>
        </div>
        <div v-if="roles.length" class="role-cards">
          <div v-for="role in roles" :key="role.id" class="role-card">
            <div class="rc-head">
              <span class="rc-icon"><el-icon :size="16"><Lock /></el-icon></span>
              <div><div class="rc-name">{{ role.roleName }}</div><div class="rc-code">{{ role.roleCode }}</div></div>
              <el-tag size="small" :type="role.status === 'ENABLED' ? 'success' : 'info'" round>{{ role.status || '未知' }}</el-tag>
            </div>
            <div class="role-fields">
              <div><span>角色类型</span><b>{{ role.roleType || '—' }}</b></div>
              <div><span>数据范围</span><b>{{ scopeText(role.dataScope) }}</b></div>
              <div><span>当前页绑定用户</span><b>{{ usersOfRole(role.id).length }} 人</b></div>
            </div>
            <div class="role-remark">{{ role.remark || '暂无角色说明' }}</div>
            <el-button link type="primary" size="small" @click="openRoleDetail(role)">查看当前页绑定用户</el-button>
          </div>
        </div>
        <el-empty v-else description="暂无角色数据" :image-size="80" />
      </div>

      <!-- 菜单：/menus 只提供清单读取，未提供角色-菜单写入接口 -->
      <div v-if="tab === 'menus'" class="pane">
        <div class="menu-tree-row">
          <div class="page-card menu-card">
            <div class="page-card-title"><h3>后端菜单清单</h3><el-tag size="small" round type="info">只读</el-tag></div>
            <el-table :data="menus" size="small" empty-text="暂无菜单数据">
              <el-table-column prop="label" label="菜单名称" min-width="220" />
              <el-table-column prop="id" label="菜单标识" min-width="220"><template #default="{ row }"><span class="mono">{{ row.id }}</span></template></el-table-column>
            </el-table>
          </div>
          <div class="page-card menu-card">
            <div class="page-card-title"><h3>接口能力说明</h3></div>
            <ul class="explain">
              <li>用户列表、状态变更、密码重置、角色绑定与新增角色均调用 <span class="mono">/api/v1/admin/rbac</span>。</li>
              <li>菜单清单来自 <span class="mono">GET /api/v1/admin/rbac/menus</span>。</li>
              <li>后端暂未提供角色-菜单绑定写入接口，因此不在浏览器本地保存授权树。</li>
              <li>后端暂未提供用户新增和基本资料编辑接口，因此不在浏览器本地构造用户。</li>
            </ul>
          </div>
        </div>
      </div>
    </div>

    <!-- 角色绑定 -->
    <el-dialog v-model="bindVisible" :title="'绑定角色 · ' + (bindingRow?.username ?? '')" width="520px">
      <el-form label-width="90px">
        <el-form-item label="选择角色">
          <el-select v-model="bindingRoleIds" multiple style="width: 100%" placeholder="选择角色（可多选）">
            <el-option v-for="role in roles" :key="role.id" :label="role.roleName + '（' + role.roleCode + '）'" :value="role.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="bindVisible = false">取消</el-button>
        <el-button type="primary" :loading="bindLoading" @click="saveBindings">保存绑定</el-button>
      </template>
    </el-dialog>

    <!-- 新增角色 -->
    <el-dialog v-model="roleDlg" title="新增角色" width="520px">
      <el-form :model="roleForm" label-width="100px">
        <el-form-item label="角色名称"><el-input v-model="roleForm.roleName" placeholder="如 数据报送员" /></el-form-item>
        <el-form-item label="角色码"><el-input v-model="roleForm.roleCode" placeholder="如 ROLE_DATA_SUBMITTER" /></el-form-item>
        <el-form-item label="角色类型"><el-input v-model="roleForm.roleType" placeholder="如 CUSTOM" /></el-form-item>
        <el-form-item label="数据范围">
          <el-select v-model="roleForm.dataScope" style="width: 100%">
            <el-option label="全部（ALL）" value="ALL" />
            <el-option label="本市（REGION）" value="REGION" />
            <el-option label="本企业（ORG）" value="ORG" />
            <el-option label="本人（SELF）" value="SELF" />
          </el-select>
        </el-form-item>
        <el-form-item label="说明"><el-input v-model="roleForm.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="roleDlg = false">取消</el-button>
        <el-button type="primary" :loading="roleSaving" @click="saveRole">保存角色</el-button>
      </template>
    </el-dialog>

    <!-- 角色绑定用户 -->
    <el-dialog v-model="roleDetailVisible" :title="'当前页绑定用户 · ' + (roleDetail?.roleName ?? '')" width="620px">
      <el-table :data="roleDetail ? usersOfRole(roleDetail.id) : []" size="small" empty-text="当前页暂无该角色的绑定用户">
        <el-table-column prop="username" label="账号" width="150"><template #default="{ row }"><span class="mono">{{ row.username }}</span></template></el-table-column>
        <el-table-column prop="realName" label="姓名" width="120" />
        <el-table-column label="组织" min-width="130"><template #default="{ row }">{{ row.orgId == null ? '—' : 'ID ' + row.orgId }}</template></el-table-column>
        <el-table-column label="状态" width="90"><template #default="{ row }"><el-tag size="small" :type="isEnabled(row) ? 'success' : 'info'">{{ isEnabled(row) ? '启用' : '停用' }}</el-tag></template></el-table-column>
      </el-table>
      <div class="info-note">用户列表为分页数据，此处仅统计当前已加载页的绑定结果。</div>
      <template #footer><el-button type="primary" @click="roleDetailVisible = false">关闭</el-button></template>
    </el-dialog>

    <!-- 账号信息 -->
    <el-dialog v-model="infoVisible" :title="'账号信息 · ' + (infoRow?.username ?? '')" width="620px">
      <template v-if="infoRow">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item label="登录账号"><span class="mono">{{ infoRow.username }}</span></el-descriptions-item>
          <el-descriptions-item label="姓名">{{ infoRow.realName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="用户类型">{{ infoRow.userType || '—' }}</el-descriptions-item>
          <el-descriptions-item label="账号状态">{{ isEnabled(infoRow) ? '启用' : '停用' }}</el-descriptions-item>
          <el-descriptions-item label="所属组织" :span="2">{{ infoRow.orgId == null ? '—' : '组织 ID：' + infoRow.orgId }}</el-descriptions-item>
          <el-descriptions-item label="手机号">{{ infoRow.phone || '—' }}</el-descriptions-item>
          <el-descriptions-item label="邮箱">{{ infoRow.email || '—' }}</el-descriptions-item>
          <el-descriptions-item label="岗位" :span="2">{{ infoRow.position || '—' }}</el-descriptions-item>
          <el-descriptions-item label="绑定角色" :span="2">
            <el-tag v-for="name in infoRow.roleNames" :key="name" size="small" round class="role-tag">{{ name }}</el-tag>
            <span v-if="!infoRow.roleNames.length" class="dim">暂无绑定数据</span>
          </el-descriptions-item>
          <el-descriptions-item label="创建时间">{{ fmt(infoRow.createTime) }}</el-descriptions-item>
          <el-descriptions-item label="最近登录">{{ fmt(infoRow.lastLoginTime) }}</el-descriptions-item>
        </el-descriptions>
        <div class="info-note">密码不以明文展示；重置密码通过后端管理接口执行，不在前端保存密码覆盖值。</div>
      </template>
      <template #footer>
        <el-button type="warning" plain @click="openReset(infoRow!)">重置密码</el-button>
        <el-button type="primary" @click="infoVisible = false">关闭</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码 -->
    <el-dialog v-model="resetVisible" :title="'重置密码 · ' + (resetRow?.username ?? '')" width="480px">
      <el-alert type="warning" :closable="false" show-icon class="reset-alert"
        :title="'为账号「' + (resetRow?.username ?? '') + '」设置新密码，重置后立即生效，请通知用户尽快登录并自行修改。'" />
      <el-form label-width="90px" style="margin-top: 16px">
        <el-form-item label="新密码"><el-input v-model="resetForm.pwd" show-password placeholder="至少 6 位" /></el-form-item>
        <el-form-item label="确认密码"><el-input v-model="resetForm.pwd2" show-password placeholder="再次输入新密码" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="resetVisible = false">取消</el-button>
        <el-button type="primary" :loading="resetLoading" @click="doReset">确认重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Lock, Plus, Search } from '@element-plus/icons-vue'
import request, { unwrapData } from '@/utils/request'

interface UserRow {
  id: number
  username: string
  realName: string
  orgId?: number | null
  phone?: string
  email?: string
  userType?: string
  position?: string
  status: string
  createTime?: string
  lastLoginTime?: string
  roleIds: number[]
  roleNames: string[]
}

interface Role {
  id: number
  roleCode: string
  roleName: string
  roleType?: string
  dataScope?: string
  remark?: string
  status: string
}

interface MenuItem {
  id: string
  label: string
}

interface UserPage {
  total: number
  records: UserRow[]
}

const tab = ref('users')
const users = ref<UserRow[]>([])
const roles = ref<Role[]>([])
const menus = ref<MenuItem[]>([])
const usersTotal = ref(0)
const page = ref(1)
const size = ref(10)
const userKw = ref('')
const usersLoading = ref(false)
const usersError = ref(false)
const rolesError = ref(false)
const menusError = ref(false)
const statusLoading = ref('')

const bindVisible = ref(false)
const bindingRow = ref<UserRow | null>(null)
const bindingRoleIds = ref<number[]>([])
const bindLoading = ref(false)

const roleDlg = ref(false)
const roleSaving = ref(false)
const roleForm = reactive({ roleName: '', roleCode: '', roleType: 'CUSTOM', dataScope: 'ALL', remark: '' })
const roleDetailVisible = ref(false)
const roleDetail = ref<Role | null>(null)

const infoVisible = ref(false)
const infoRow = ref<UserRow | null>(null)
const resetVisible = ref(false)
const resetRow = ref<UserRow | null>(null)
const resetLoading = ref(false)
const resetForm = reactive({ pwd: '', pwd2: '' })

function fmt(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '—'
}

function isEnabled(row: UserRow) {
  return row.status === 'ENABLED'
}

function scopeText(value?: string) {
  const map: Record<string, string> = { ALL: '全部', REGION: '本市', ORG: '本企业', SELF: '本人' }
  return value ? map[value] || value : '—'
}

function scopeOf(row: UserRow) {
  const role = roles.value.find((item) => row.roleIds.includes(item.id))
  return scopeText(role?.dataScope)
}

function usersOfRole(roleId: number) {
  return users.value.filter((row) => row.roleIds.includes(roleId))
}

async function loadUsers() {
  usersLoading.value = true
  usersError.value = false
  try {
    const data = unwrapData<UserPage>(await request.get('/v1/admin/rbac/users', {
      params: { page: page.value, size: size.value, kw: userKw.value.trim() || undefined }
    }))
    if (!data || !Array.isArray(data.records)) throw new Error('用户响应格式不正确')
    usersTotal.value = Number(data.total) || 0
    users.value = data.records.map((row) => ({
      id: Number(row.id),
      username: row.username || '',
      realName: row.realName || '',
      orgId: row.orgId,
      phone: row.phone,
      email: row.email,
      userType: row.userType,
      position: row.position,
      status: row.status || '',
      createTime: row.createTime,
      lastLoginTime: row.lastLoginTime,
      roleIds: Array.isArray(row.roleIds) ? row.roleIds.map(Number) : [],
      roleNames: Array.isArray(row.roleNames) ? row.roleNames : []
    }))
  } catch {
    users.value = []
    usersTotal.value = 0
    usersError.value = true
  } finally {
    usersLoading.value = false
  }
}

async function loadRoles() {
  rolesError.value = false
  try {
    const data = unwrapData<Role[]>(await request.get('/v1/admin/rbac/roles'))
    if (!Array.isArray(data)) throw new Error('角色响应格式不正确')
    roles.value = data.map((role) => ({ ...role, id: Number(role.id), status: role.status || '' }))
  } catch {
    roles.value = []
    rolesError.value = true
  }
}

async function loadMenus() {
  menusError.value = false
  try {
    const data = unwrapData<MenuItem[]>(await request.get('/v1/admin/rbac/menus'))
    if (!Array.isArray(data)) throw new Error('菜单响应格式不正确')
    menus.value = data
  } catch {
    menus.value = []
    menusError.value = true
  }
}

function searchUsers() {
  page.value = 1
  loadUsers()
}

function changeSize(value: number) {
  size.value = value
  page.value = 1
  loadUsers()
}

function openBind(row: UserRow) {
  bindingRow.value = row
  bindingRoleIds.value = [...row.roleIds]
  bindVisible.value = true
}

async function saveBindings() {
  if (!bindingRow.value) return
  bindLoading.value = true
  try {
    const data = unwrapData<{ roles?: number[] }>(await request.post(`/v1/admin/rbac/users/${bindingRow.value.id}/roles`, bindingRoleIds.value))
    const roleIds = Array.isArray(data?.roles) ? data.roles.map(Number) : [...bindingRoleIds.value]
    bindingRow.value.roleIds = roleIds
    bindingRow.value.roleNames = roleIds
      .map((id) => roles.value.find((role) => role.id === id)?.roleName)
      .filter((name): name is string => !!name)
    bindVisible.value = false
    ElMessage.success('角色绑定已提交后端')
  } catch {
    ElMessage.error('角色绑定失败，请稍后重试')
  } finally {
    bindLoading.value = false
  }
}

async function toggleUser(row: UserRow) {
  const nextStatus = isEnabled(row) ? 'DISABLED' : 'ENABLED'
  try {
    await ElMessageBox.confirm(`确认${nextStatus === 'ENABLED' ? '启用' : '停用'}账号「${row.username}」？`, '账号状态', { type: 'warning' })
  } catch {
    return
  }
  statusLoading.value = row.username
  try {
    await request.put(`/v1/admin/rbac/users/${row.id}/status`, { status: nextStatus })
    await loadUsers()
    const updated = users.value.find((item) => item.id === row.id)
    if (!updated || updated.status !== nextStatus) {
      throw new Error('后端未确认账号状态已更新')
    }
    ElMessage.success('账号状态已更新')
  } catch {
    ElMessage.error('账号状态更新失败')
  } finally {
    statusLoading.value = ''
  }
}

function openRole() {
  Object.assign(roleForm, { roleName: '', roleCode: '', roleType: 'CUSTOM', dataScope: 'ALL', remark: '' })
  roleDlg.value = true
}

async function saveRole() {
  if (!roleForm.roleName.trim() || !roleForm.roleCode.trim()) {
    ElMessage.warning('请填写角色名称与角色码')
    return
  }
  if (roles.value.some((role) => role.roleCode === roleForm.roleCode.trim())) {
    ElMessage.warning('角色码已存在')
    return
  }
  roleSaving.value = true
  try {
    const roleCode = roleForm.roleCode.trim()
    await request.post('/v1/admin/rbac/roles', {
      roleName: roleForm.roleName.trim(),
      roleCode,
      roleType: roleForm.roleType.trim(),
      dataScope: roleForm.dataScope,
      remark: roleForm.remark.trim()
    })
    await loadRoles()
    if (!roles.value.some((role) => role.roleCode === roleCode)) {
      throw new Error('后端未确认角色已保存')
    }
    roleDlg.value = false
    ElMessage.success('角色已由后端保存')
  } catch {
    ElMessage.error('角色保存失败，请稍后重试')
  } finally {
    roleSaving.value = false
  }
}

function openRoleDetail(role: Role) {
  roleDetail.value = role
  roleDetailVisible.value = true
}

function openInfo(row: UserRow) {
  infoRow.value = row
  infoVisible.value = true
}

function openReset(row: UserRow) {
  infoVisible.value = false
  resetRow.value = row
  Object.assign(resetForm, { pwd: '', pwd2: '' })
  resetVisible.value = true
}

async function doReset() {
  if (!resetRow.value) return
  if (resetForm.pwd.length < 6) {
    ElMessage.warning('新密码至少 6 位')
    return
  }
  if (resetForm.pwd !== resetForm.pwd2) {
    ElMessage.warning('两次输入的密码不一致')
    return
  }
  resetLoading.value = true
  try {
    await request.post(`/v1/admin/rbac/users/${encodeURIComponent(resetRow.value.username)}/reset-password`, {
      password: resetForm.pwd
    })
    resetVisible.value = false
    ElMessage.success('密码已由后端重置')
  } catch {
    ElMessage.error('密码重置失败，请稍后重试')
  } finally {
    resetLoading.value = false
  }
}

onMounted(() => {
  loadUsers()
  loadRoles()
  loadMenus()
})
</script>

<style scoped lang="scss">
.pane { padding-top: 8px; }
.pane-toolbar { display: flex; gap: 10px; margin-bottom: 14px; align-items: center; flex-wrap: wrap; .dim { font-size: 11.5px; color: var(--qn-text-3); } }
.pagination { margin-top: 14px; justify-content: flex-end; }
.role-tag { margin-right: 6px; }
.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12px; }
.role-cards { display: grid; grid-template-columns: repeat(2, 1fr); gap: 14px; }
.role-card { border: 1px solid var(--qn-border); border-radius: 12px; padding: 16px; background: #fbfcfe; transition: all .2s;
  &:hover { border-color: var(--qn-primary); box-shadow: var(--qn-shadow); } }
.rc-head { display: flex; align-items: center; gap: 10px; margin-bottom: 12px;
  .rc-icon { width: 34px; height: 34px; border-radius: 9px; color: #fff; display: flex; align-items: center; justify-content: center; background: linear-gradient(135deg, #00b581, #00d1ff); }
  .rc-name { font-size: 14px; font-weight: 600; color: var(--qn-text); }
  .rc-code { font-size: 11px; color: var(--qn-text-3); font-family: monospace; }
  .el-tag { margin-left: auto; } }
.role-fields { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; margin-bottom: 10px;
  div { padding: 8px; border-radius: 8px; background: #f3f7fb; span { display: block; font-size: 10.5px; color: var(--qn-text-3); } b { display: block; margin-top: 3px; font-size: 12px; color: var(--qn-text); } } }
.role-remark { min-height: 36px; font-size: 12px; color: var(--qn-text-2); line-height: 1.6; margin-bottom: 6px; }
.menu-tree-row { display: flex; gap: 16px; }
.menu-card { flex: 1; }
.explain { padding-left: 18px; font-size: 13px; color: var(--qn-text-2); line-height: 2.1; }
.info-note { margin-top: 12px; font-size: 12px; color: var(--qn-text-3); line-height: 1.6; }
.reset-alert { margin-bottom: 4px; }
.error-alert { margin-bottom: 14px; }
.dim { color: var(--qn-text-3); font-size: 12px; }
@media (max-width: 1100px) { .role-cards, .menu-tree-row { grid-template-columns: 1fr; flex-direction: column; } }
</style>
