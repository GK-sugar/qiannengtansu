<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('RBAC 权限控制中心', 'RBAC Permission Control Center') }}</div>
      <div class="sub">{{ t('用户、角色与菜单均来自后端接口；用户状态、密码重置和角色绑定直接调用管理端 API', 'Users, roles and menus all come from backend APIs. User status, password reset and role binding directly call admin APIs.') }}</div>
    </div>

    <el-alert v-if="usersError" class="error-alert" :title="t('用户数据加载失败', 'Failed to load user data')" type="error" show-icon :closable="false" />
    <el-alert v-if="rolesError" class="error-alert" :title="t('角色数据加载失败', 'Failed to load role data')" type="error" show-icon :closable="false" />
    <el-alert v-if="menusError" class="error-alert" :title="t('菜单数据加载失败', 'Failed to load menu data')" type="error" show-icon :closable="false" />

    <div class="page-card">
      <el-tabs v-model="tab">
        <el-tab-pane :label="t('用户管理', 'User Management')" name="users" />
        <el-tab-pane :label="t('角色管理', 'Role Management')" name="roles" />
        <el-tab-pane :label="t('菜单权限', 'Menu Permissions')" name="menus" />
      </el-tabs>

      <!-- 用户 -->
      <div v-if="tab === 'users'" class="pane">
        <div class="pane-toolbar">
          <el-input
            v-model="userKw"
            :placeholder="t('搜索用户姓名', 'Search user name')"
            clearable
            style="width: 220px"
            :prefix-icon="Search"
            @keyup.enter="searchUsers"
          />
          <el-button :icon="Search" @click="searchUsers">{{ t('查询', 'Search') }}</el-button>
          <el-button type="primary" :icon="Plus" @click="openUser()">{{ t('新增用户', 'Add User') }}</el-button>
        </div>
        <el-table :data="users" size="small" v-loading="usersLoading" :empty-text="t('暂无用户数据', 'No user data')">
          <el-table-column prop="realName" :label="t('姓名', 'Name')" width="120" />
          <el-table-column prop="username" :label="t('账号', 'Account')" width="140"><template #default="{ row }"><span class="mono">{{ row.username }}</span></template></el-table-column>
          <el-table-column :label="t('所属组织', 'Organization')" min-width="130">
            <template #default="{ row }">{{ row.orgId == null ? '—' : t('组织 ID', 'Org ID') + '：' + row.orgId }}</template>
          </el-table-column>
          <el-table-column :label="t('数据范围', 'Data Scope')" width="110">
            <template #default="{ row }"><el-tag size="small" type="warning" round effect="plain">{{ scopeOf(row) }}</el-tag></template>
          </el-table-column>
          <el-table-column :label="t('已绑定角色', 'Bound Roles')" min-width="180">
            <template #default="{ row }">
              <el-tag v-for="name in row.roleNames" :key="name" size="small" round class="role-tag">{{ name }}</el-tag>
              <span v-if="!row.roleNames.length" class="dim">{{ t('暂无绑定数据', 'No binding data') }}</span>
            </template>
          </el-table-column>
          <el-table-column :label="t('状态', 'Status')" width="90">
            <template #default="{ row }"><el-tag size="small" :type="isEnabled(row) ? 'success' : 'info'" round>{{ isEnabled(row) ? t('启用', 'Enabled') : t('停用', 'Disabled') }}</el-tag></template>
          </el-table-column>
          <el-table-column :label="t('操作', 'Actions')" width="330" fixed="right">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="openUser(row)">{{ t('编辑', 'Edit') }}</el-button>
              <el-button link type="primary" size="small" @click="openBind(row)">{{ t('绑定角色', 'Bind Roles') }}</el-button>
              <el-button link type="primary" size="small" @click="openInfo(row)">{{ t('账号信息', 'Account Info') }}</el-button>
              <el-button link type="warning" size="small" @click="openReset(row)">{{ t('重置密码', 'Reset Password') }}</el-button>
              <el-button link :type="isEnabled(row) ? 'danger' : 'success'" size="small" :loading="statusLoading === row.username" @click="toggleUser(row)">
                {{ isEnabled(row) ? t('停用', 'Disable') : t('启用', 'Enable') }}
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

      <!-- 角色 -->
      <div v-if="tab === 'roles'" class="pane">
        <div class="pane-toolbar">
          <el-button type="primary" :icon="Plus" @click="openRole">{{ t('新增角色', 'Add Role') }}</el-button>
          <span class="dim">{{ t('角色状态与绑定用户数/权限项数由后端汇总；停用后该角色不再获得新授权。', 'Role status, bound user count and permission count are aggregated by backend.') }}</span>
        </div>
        <div v-if="roles.length" class="role-cards">
          <div v-for="role in roles" :key="role.id" class="role-card">
            <div class="rc-head">
              <span class="rc-icon"><el-icon :size="16"><Lock /></el-icon></span>
              <div><div class="rc-name">{{ role.roleName }}</div><div class="rc-code">{{ role.roleCode }}</div></div>
              <el-tag size="small" :type="role.status === 'ENABLED' ? 'success' : 'info'" round>{{ role.status || t('未知', 'Unknown') }}</el-tag>
            </div>
            <div class="role-fields">
              <div><span>{{ t('角色类型', 'Role Type') }}</span><b>{{ role.roleType || '—' }}</b></div>
              <div><span>{{ t('数据范围', 'Data Scope') }}</span><b>{{ scopeText(role.dataScope) }}</b></div>
              <div><span>{{ t('绑定用户', 'Bound Users') }}</span><b>{{ role.userCount ?? 0 }} {{ t('人', 'users') }}</b></div>
              <div><span>{{ t('权限项', 'Permissions') }}</span><b>{{ role.permCount ?? 0 }}</b></div>
            </div>
            <div class="role-remark">{{ role.remark || t('暂无角色说明', 'No role description') }}</div>
            <el-button link type="primary" size="small" @click="openRolePermissions(role)">{{ t('配置菜单/接口权限', 'Configure Permissions') }}</el-button>
            <el-button link type="primary" size="small" @click="openRoleDetail(role)">{{ t('查看当前页绑定用户', 'View Bound Users on This Page') }}</el-button>
            <el-button v-if="role.roleCode !== 'SUPER_ADMIN'" link :type="role.status === 'ENABLED' ? 'danger' : 'success'" size="small" @click="toggleRole(role)">
              {{ role.status === 'ENABLED' ? t('停用', 'Disable') : t('启用', 'Enable') }}
            </el-button>
          </div>
        </div>
        <el-empty v-else :description="t('暂无角色数据', 'No role data')" :image-size="80" />
      </div>

      <!-- 菜单 -->
      <!-- 菜单 / 接口权限 -->
      <div v-if="tab === 'menus'" class="pane">
        <div class="pane-toolbar">
          <span class="dim">{{ t('选择角色', 'Select Role') }}</span>
          <el-select v-model="permRoleId" style="width: 280px" @change="loadRolePermissions">
            <el-option v-for="role in roles" :key="role.id" :label="role.roleName + '（' + role.roleCode + '）'" :value="role.id" />
          </el-select>
          <el-button type="primary" :loading="permSaving" :disabled="!permRoleId" @click="saveRolePermissions">{{ t('保存权限', 'Save Permissions') }}</el-button>
          <span class="dim">{{ t('勾选菜单/按钮/接口权限，保存后立即生效（当前用户下次请求重新加载）。', 'Check menu/button/API permissions. Changes take effect immediately on the next request.') }}</span>
        </div>
        <el-alert v-if="menusError" class="error-alert" :title="t('权限树加载失败', 'Failed to load permission tree')" type="error" show-icon :closable="false" />
        <el-tree
          ref="permTreeRef"
          v-loading="permLoading"
          :data="permTree"
          node-key="id"
          show-checkbox
          check-strictly
          default-expand-all
          :props="{ label: 'permName', children: 'children' }"
          class="perm-tree"
        >
          <template #default="{ data }">
            <span class="perm-node">
              <el-tag size="small" round :type="permTypeTag(data.permType)">{{ data.permType }}</el-tag>
              <span class="perm-name">{{ data.permName }}</span>
              <span class="mono dim">{{ data.permCode }}</span>
              <span v-if="data.routePath" class="mono dim perm-path">{{ data.routePath }}</span>
            </span>
          </template>
        </el-tree>
        <div class="info-note">{{ t('说明：菜单权限控制侧边栏/路由可见性；接口权限由后端 PermissionInterceptor 校验；共享接口权限（认证、文件、通知、标准库、能效、AI）已默认授予所有角色。', 'Menu permissions control sidebar/route visibility; API permissions are enforced by backend PermissionInterceptor; shared API permissions (auth, files, notify, standards, energy, AI) are granted to all roles by default.') }}</div>
      </div>
    </div>

    <!-- 新增 / 编辑用户 -->
    <el-dialog v-model="userDlg" :title="userEditing ? t('编辑用户', 'Edit User') : t('新增用户', 'Add User')" width="560px">
      <el-form :model="userForm" label-width="100px">
        <el-form-item :label="t('登录账号', 'Username')">
          <el-input v-model="userForm.username" :disabled="userEditing" :placeholder="t('字母/数字/._-，3-64 位', '3-64 letters/numbers/._-')" />
        </el-form-item>
        <el-form-item :label="userEditing ? t('重置密码', 'Reset Password') : t('初始密码', 'Initial Password')">
          <el-input v-model="userForm.password" show-password :placeholder="userEditing ? t('留空则不修改', 'Leave blank to keep') : t('至少 6 位', 'At least 6 chars')" />
        </el-form-item>
        <el-form-item :label="t('姓名', 'Name')"><el-input v-model="userForm.realName" /></el-form-item>
        <el-form-item :label="t('所属组织 ID', 'Org ID')"><el-input-number v-model="userForm.orgId" :min="1" :controls="false" style="width: 50%" /></el-form-item>
        <el-form-item :label="t('用户类型', 'User Type')">
          <el-select v-model="userForm.userType" style="width: 60%">
            <el-option label="ADMIN" value="ADMIN" /><el-option label="GOV" value="GOV" />
            <el-option label="AGENCY" value="AGENCY" /><el-option label="ENTERPRISE" value="ENTERPRISE" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('手机号', 'Phone')"><el-input v-model="userForm.phone" /></el-form-item>
        <el-form-item :label="t('邮箱', 'Email')"><el-input v-model="userForm.email" /></el-form-item>
        <el-form-item :label="t('岗位', 'Position')"><el-input v-model="userForm.position" /></el-form-item>
        <el-form-item v-if="!userEditing" :label="t('绑定角色', 'Roles')">
          <el-select v-model="userForm.roleIds" multiple style="width: 100%" :placeholder="t('至少选择一个角色', 'Select at least one role')">
            <el-option v-for="role in roles" :key="role.id" :label="role.roleName + '（' + role.roleCode + '）'" :value="role.id" :disabled="role.status === 'DISABLED'" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="userDlg = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="userSaving" @click="saveUser">{{ t('保存', 'Save') }}</el-button>
      </template>
    </el-dialog>

    <!-- 角色绑定 -->
    <el-dialog v-model="bindVisible" :title="t('绑定角色', 'Bind Roles') + ' · ' + (bindingRow?.username ?? '')" width="520px">
      <el-form label-width="90px">
        <el-form-item :label="t('选择角色', 'Select Roles')">
          <el-select v-model="bindingRoleIds" multiple style="width: 100%" :placeholder="t('选择角色（可多选）', 'Select roles (multiple)')">
            <el-option v-for="role in roles" :key="role.id" :label="role.roleName + '（' + role.roleCode + '）'" :value="role.id" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="bindVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="bindLoading" @click="saveBindings">{{ t('保存绑定', 'Save Bindings') }}</el-button>
      </template>
    </el-dialog>

    <!-- 新增角色 -->
    <el-dialog v-model="roleDlg" :title="t('新增角色', 'Add Role')" width="520px">
      <el-form :model="roleForm" label-width="100px">
        <el-form-item :label="t('角色名称', 'Role Name')"><el-input v-model="roleForm.roleName" :placeholder="t('如 数据报送员', 'e.g.: Data Reporter')" /></el-form-item>
        <el-form-item :label="t('角色码', 'Role Code')"><el-input v-model="roleForm.roleCode" :placeholder="t('如 ROLE_DATA_SUBMITTER', 'e.g.: ROLE_DATA_SUBMITTER')" /></el-form-item>
        <el-form-item :label="t('角色类型', 'Role Type')"><el-input v-model="roleForm.roleType" :placeholder="t('如 CUSTOM', 'e.g.: CUSTOM')" /></el-form-item>
        <el-form-item :label="t('数据范围', 'Data Scope')">
          <el-select v-model="roleForm.dataScope" style="width: 100%">
            <el-option :label="t('全部（ALL）', 'All (ALL)')" value="ALL" />
            <el-option :label="t('本市（REGION）', 'City (REGION)')" value="REGION" />
            <el-option :label="t('本企业（ORG）', 'Enterprise (ORG)')" value="ORG" />
            <el-option :label="t('本人（SELF）', 'Self (SELF)')" value="SELF" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('说明', 'Remark')"><el-input v-model="roleForm.remark" type="textarea" :rows="2" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="roleDlg = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="roleSaving" @click="saveRole">{{ t('保存角色', 'Save Role') }}</el-button>
      </template>
    </el-dialog>

    <!-- 角色绑定用户 -->
    <el-dialog v-model="roleDetailVisible" :title="t('当前页绑定用户', 'Bound Users (This Page)') + ' · ' + (roleDetail?.roleName ?? '')" width="620px">
      <el-table :data="roleDetail ? usersOfRole(roleDetail.id) : []" size="small" :empty-text="t('当前页暂无该角色的绑定用户', 'No bound users for this role on current page')">
        <el-table-column prop="username" :label="t('账号', 'Account')" width="150"><template #default="{ row }"><span class="mono">{{ row.username }}</span></template></el-table-column>
        <el-table-column prop="realName" :label="t('姓名', 'Name')" width="120" />
        <el-table-column :label="t('组织', 'Organization')" min-width="130"><template #default="{ row }">{{ row.orgId == null ? '—' : 'ID ' + row.orgId }}</template></el-table-column>
        <el-table-column :label="t('状态', 'Status')" width="90"><template #default="{ row }"><el-tag size="small" :type="isEnabled(row) ? 'success' : 'info'">{{ isEnabled(row) ? t('启用', 'Enabled') : t('停用', 'Disabled') }}</el-tag></template></el-table-column>
      </el-table>
      <div class="info-note">{{ t('用户列表为分页数据，此处仅统计当前已加载页的绑定结果。', 'User list is paginated. Only counts bindings from the currently loaded page.') }}</div>
      <template #footer><el-button type="primary" @click="roleDetailVisible = false">{{ t('关闭', 'Close') }}</el-button></template>
    </el-dialog>

    <!-- 账号信息 -->
    <el-dialog v-model="infoVisible" :title="t('账号信息', 'Account Info') + ' · ' + (infoRow?.username ?? '')" width="620px">
      <template v-if="infoRow">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item :label="t('登录账号', 'Login Account')"><span class="mono">{{ infoRow.username }}</span></el-descriptions-item>
          <el-descriptions-item :label="t('姓名', 'Name')">{{ infoRow.realName || '—' }}</el-descriptions-item>
          <el-descriptions-item :label="t('用户类型', 'User Type')">{{ infoRow.userType || '—' }}</el-descriptions-item>
          <el-descriptions-item :label="t('账号状态', 'Account Status')">{{ isEnabled(infoRow) ? t('启用', 'Enabled') : t('停用', 'Disabled') }}</el-descriptions-item>
          <el-descriptions-item :label="t('所属组织', 'Organization')" :span="2">{{ infoRow.orgId == null ? '—' : t('组织 ID', 'Org ID') + '：' + infoRow.orgId }}</el-descriptions-item>
          <el-descriptions-item :label="t('手机号', 'Phone')">{{ infoRow.phone || '—' }}</el-descriptions-item>
          <el-descriptions-item :label="t('邮箱', 'Email')">{{ infoRow.email || '—' }}</el-descriptions-item>
          <el-descriptions-item :label="t('岗位', 'Position')" :span="2">{{ infoRow.position || '—' }}</el-descriptions-item>
          <el-descriptions-item :label="t('绑定角色', 'Bound Roles')" :span="2">
            <el-tag v-for="name in infoRow.roleNames" :key="name" size="small" round class="role-tag">{{ name }}</el-tag>
            <span v-if="!infoRow.roleNames.length" class="dim">{{ t('暂无绑定数据', 'No binding data') }}</span>
          </el-descriptions-item>
          <el-descriptions-item :label="t('创建时间', 'Created At')">{{ fmt(infoRow.createTime) }}</el-descriptions-item>
          <el-descriptions-item :label="t('最近登录', 'Last Login')">{{ fmt(infoRow.lastLoginTime) }}</el-descriptions-item>
        </el-descriptions>
        <div class="info-note">{{ t('密码不以明文展示；重置密码通过后端管理接口执行，不在前端保存密码覆盖值。', 'Password is not shown in plaintext. Reset via backend admin API, no password override saved on frontend.') }}</div>
      </template>
      <template #footer>
        <el-button type="warning" plain @click="openReset(infoRow!)">{{ t('重置密码', 'Reset Password') }}</el-button>
        <el-button type="primary" @click="infoVisible = false">{{ t('关闭', 'Close') }}</el-button>
      </template>
    </el-dialog>

    <!-- 重置密码 -->
    <el-dialog v-model="resetVisible" :title="resetDialogTitle" width="480px">
      <el-alert type="warning" :closable="false" show-icon class="reset-alert" :title="resetAlertTitle" />
      <el-form label-width="90px" style="margin-top: 16px">
        <el-form-item :label="t('新密码', 'New Password')"><el-input v-model="resetForm.pwd" show-password :placeholder="t('至少 6 位', 'At least 6 chars')" /></el-form-item>
        <el-form-item :label="t('确认密码', 'Confirm Password')"><el-input v-model="resetForm.pwd2" show-password :placeholder="t('再次输入新密码', 'Re-enter new password')" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="resetVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="resetLoading" @click="doReset">{{ t('确认重置', 'Confirm Reset') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Lock, Plus, Search } from '@element-plus/icons-vue'
import request, { unwrapData } from '@/utils/request'
import { t } from '@/utils/i18n'
import { errorMessage } from '@/types/api'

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
  userCount?: number
  permCount?: number
}

interface PermRow {
  id: number
  parentId: number
  permType: string
  permCode: string
  permName: string
  routePath?: string
  status?: string
}

interface UserPage {
  total: number
  records: UserRow[]
}

const tab = ref('users')
const users = ref<UserRow[]>([])
const roles = ref<Role[]>([])
const permRows = ref<PermRow[]>([])
const permRoleId = ref<number | null>(null)
const permTreeRef = ref<any>()
const permLoading = ref(false)
const permSaving = ref(false)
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

const userDlg = ref(false)
const userEditing = ref(false)
const userSaving = ref(false)
const userEditId = ref<number | null>(null)
const userForm = reactive({
  username: '',
  password: '',
  realName: '',
  orgId: undefined as number | undefined,
  userType: 'ENTERPRISE',
  phone: '',
  email: '',
  position: '',
  roleIds: [] as number[]
})

function openUser(row?: UserRow) {
  userEditing.value = !!row
  userEditId.value = row?.id ?? null
  Object.assign(userForm, {
    username: row?.username ?? '',
    password: '',
    realName: row?.realName ?? '',
    orgId: row?.orgId ?? undefined,
    userType: row?.userType ?? 'ENTERPRISE',
    phone: row?.phone ?? '',
    email: row?.email ?? '',
    position: row?.position ?? '',
    roleIds: row ? [...row.roleIds] : []
  })
  userDlg.value = true
}

async function saveUser() {
  if (!userForm.realName.trim()) { ElMessage.warning(t('请填写姓名', 'Enter name')); return }
  if (!userForm.orgId) { ElMessage.warning(t('请填写所属组织 ID', 'Enter org ID')); return }
  if (!userEditing.value && !/^[A-Za-z0-9_.-]{3,64}$/.test(userForm.username)) {
    ElMessage.warning(t('用户名 3-64 位，仅允许字母/数字/._-', 'Username must be 3-64 chars')); return
  }
  if (!userEditing.value && userForm.password.length < 6) {
    ElMessage.warning(t('初始密码至少 6 位', 'Initial password needs 6+ chars')); return
  }
  if (userEditing.value && userForm.password && userForm.password.length < 6) {
    ElMessage.warning(t('新密码至少 6 位', 'New password needs 6+ chars')); return
  }
  if (!userEditing.value && !userForm.roleIds.length) {
    ElMessage.warning(t('至少绑定一个角色', 'Select at least one role')); return
  }
  userSaving.value = true
  try {
    if (userEditing.value && userEditId.value) {
      const res = await request.put(`/v1/admin/rbac/users/${userEditId.value}`, {
        realName: userForm.realName.trim(),
        phone: userForm.phone || undefined,
        email: userForm.email || undefined,
        position: userForm.position || undefined,
        userType: userForm.userType,
        orgId: userForm.orgId,
        password: userForm.password || undefined
      }) as { code?: number; msg?: string }
      if (res?.code !== 0) throw new Error(res?.msg || t('后端未确认保存结果', 'Backend did not confirm save'))
    } else {
      const res = await request.post('/v1/admin/rbac/users', {
        username: userForm.username.trim(),
        password: userForm.password,
        realName: userForm.realName.trim(),
        orgId: userForm.orgId,
        userType: userForm.userType,
        phone: userForm.phone || undefined,
        email: userForm.email || undefined,
        position: userForm.position || undefined,
        roleIds: userForm.roleIds
      }) as { code?: number; msg?: string; data?: { saved?: boolean } }
      if (res?.code !== 0 || !res?.data?.saved) throw new Error(res?.msg || t('后端未确认保存结果', 'Backend did not confirm save'))
    }
    ElMessage.success(userEditing.value ? t('用户已更新', 'User updated') : t('用户已创建', 'User created'))
    userDlg.value = false
    await Promise.all([loadUsers(), loadRoles()])
  } catch (error) {
    ElMessage.error(t('保存失败', 'Save failed') + '：' + errorMessage(error, t('请稍后重试', 'Retry later')))
  } finally {
    userSaving.value = false
  }
}

async function toggleRole(role: Role) {
  const nextStatus = role.status === 'ENABLED' ? 'DISABLED' : 'ENABLED'
  try {
    await ElMessageBox.confirm(
      t('确认{action}角色「{name}」？', 'Confirm {action} role "{name}"?')
        .replace('{action}', nextStatus === 'ENABLED' ? t('启用', 'enable') : t('停用', 'disable'))
        .replace('{name}', role.roleName),
      t('角色状态', 'Role Status'),
      { type: 'warning' }
    )
  } catch {
    return
  }
  try {
    const res = await request.put(`/v1/admin/rbac/roles/${role.id}/status`, { status: nextStatus }) as { code?: number; msg?: string }
    if (res?.code !== 0) throw new Error(res?.msg || t('后端未确认角色状态', 'Backend did not confirm role status'))
    ElMessage.success(t('角色状态已更新', 'Role status updated'))
    await loadRoles()
  } catch (error) {
    ElMessage.error(t('角色状态更新失败', 'Role status update failed') + '：' + errorMessage(error, t('请稍后重试', 'Retry later')))
  }
}

const infoVisible = ref(false)
const infoRow = ref<UserRow | null>(null)
const resetVisible = ref(false)
const resetRow = ref<UserRow | null>(null)
const resetLoading = ref(false)
const resetForm = reactive({ pwd: '', pwd2: '' })
const resetDialogTitle = computed(() => t('重置密码', 'Reset Password') + ' · ' + (resetRow.value?.username ?? ''))
const resetAlertTitle = computed(() => {
  const u = resetRow.value?.username ?? ''
  return t(`为账号「${u}」设置新密码，重置后立即生效，请通知用户尽快登录并自行修改。`, `Set new password for account "${u}". Takes effect immediately. Please notify user to log in and change it.`)
})

function fmt(value?: string) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '—'
}

function isEnabled(row: UserRow) {
  return row.status === 'ENABLED'
}

function scopeText(value?: string) {
  const map: Record<string, string> = { ALL: t('全部', 'All'), REGION: t('本市', 'City'), ORG: t('本企业', 'Enterprise'), SELF: t('本人', 'Self') }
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
    if (!data || !Array.isArray(data.records)) throw new Error(t('用户响应格式不正确', 'User response format is incorrect'))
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
    if (!Array.isArray(data)) throw new Error(t('角色响应格式不正确', 'Role response format is incorrect'))
    roles.value = data.map((role) => ({ ...role, id: Number(role.id), status: role.status || '' }))
    if (!permRoleId.value && roles.value.length) {
      permRoleId.value = roles.value[0].id
      if (permRows.value.length) void loadRolePermissions()
    }
  } catch {
    roles.value = []
    rolesError.value = true
  }
}

function buildPermTree(rows: PermRow[]) {
  const map = new Map<number, any>()
  rows.forEach((row) => map.set(row.id, { ...row, children: [] }))
  const roots: any[] = []
  rows.forEach((row) => {
    const node = map.get(row.id)
    if (row.parentId && map.has(row.parentId)) map.get(row.parentId).children.push(node)
    else roots.push(node)
  })
  return roots
}
const permTree = computed(() => buildPermTree(permRows.value))

function permTypeTag(type: string) {
  if (type === 'MENU') return 'success'
  if (type === 'API') return 'warning'
  return 'info'
}

async function loadPermissions() {
  menusError.value = false
  permLoading.value = true
  try {
    const data = unwrapData<PermRow[]>(await request.get('/v1/admin/rbac/permissions'))
    if (!Array.isArray(data)) throw new Error(t('权限响应格式不正确', 'Permission response format is incorrect'))
    permRows.value = data.map((row) => ({
      id: Number(row.id),
      parentId: Number(row.parentId) || 0,
      permType: row.permType || '',
      permCode: row.permCode || '',
      permName: row.permName || '',
      routePath: row.routePath,
      status: row.status
    }))
    await nextTick()
    if (permRoleId.value) await loadRolePermissions()
  } catch {
    permRows.value = []
    menusError.value = true
  } finally {
    permLoading.value = false
  }
}

async function loadRolePermissions() {
  if (!permRoleId.value) return
  permLoading.value = true
  try {
    const ids = unwrapData<number[]>(await request.get(`/v1/admin/rbac/roles/${permRoleId.value}/permissions`))
    await nextTick()
    permTreeRef.value?.setCheckedKeys(Array.isArray(ids) ? ids.map(Number) : [])
  } catch {
    permTreeRef.value?.setCheckedKeys([])
  } finally {
    permLoading.value = false
  }
}

function openRolePermissions(role: Role) {
  tab.value = 'menus'
  permRoleId.value = role.id
  nextTick(() => loadRolePermissions())
}

watch(tab, (value) => {
  if (value === 'menus' && permRoleId.value) nextTick(() => loadRolePermissions())
})

async function saveRolePermissions() {
  if (!permRoleId.value || permSaving.value) return
  const ids = (permTreeRef.value?.getCheckedKeys(false) ?? []).map(Number)
  permSaving.value = true
  try {
    await request.post(`/v1/admin/rbac/roles/${permRoleId.value}/permissions`, ids)
    ElMessage.success(t('角色权限已保存', 'Role permissions saved'))
    await loadRolePermissions()
  } catch (error: any) {
    ElMessage.error(error instanceof Error ? error.message : t('权限保存失败', 'Failed to save permissions'))
  } finally {
    permSaving.value = false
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
    ElMessage.success(t('角色绑定已提交后端', 'Role binding submitted to backend'))
  } catch {
    ElMessage.error(t('角色绑定失败，请稍后重试', 'Role binding failed, please try again later'))
  } finally {
    bindLoading.value = false
  }
}

async function toggleUser(row: UserRow) {
  const nextStatus = isEnabled(row) ? 'DISABLED' : 'ENABLED'
  try {
    await ElMessageBox.confirm(
      t('确认{action}账号「{user}」？', 'Confirm {action} account "{user}"?').replace('{action}', nextStatus === 'ENABLED' ? t('启用', 'enable') : t('停用', 'disable')).replace('{user}', row.username),
      t('账号状态', 'Account Status'),
      { type: 'warning' }
    )
  } catch {
    return
  }
  statusLoading.value = row.username
  try {
    await request.put(`/v1/admin/rbac/users/${row.id}/status`, { status: nextStatus })
    await loadUsers()
    const updated = users.value.find((item) => item.id === row.id)
    if (!updated || updated.status !== nextStatus) {
      throw new Error(t('后端未确认账号状态已更新', 'Backend did not confirm account status updated'))
    }
    ElMessage.success(t('账号状态已更新', 'Account status updated'))
  } catch {
    ElMessage.error(t('账号状态更新失败', 'Account status update failed'))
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
    ElMessage.warning(t('请填写角色名称与角色码', 'Please fill in role name and role code'))
    return
  }
  if (roles.value.some((role) => role.roleCode === roleForm.roleCode.trim())) {
    ElMessage.warning(t('角色码已存在', 'Role code already exists'))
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
      throw new Error(t('后端未确认角色已保存', 'Backend did not confirm role saved'))
    }
    roleDlg.value = false
    ElMessage.success(t('角色已由后端保存', 'Role saved by backend'))
  } catch {
    ElMessage.error(t('角色保存失败，请稍后重试', 'Role save failed, please try again later'))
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
    ElMessage.warning(t('新密码至少 6 位', 'New password must be at least 6 chars'))
    return
  }
  if (resetForm.pwd !== resetForm.pwd2) {
    ElMessage.warning(t('两次输入的密码不一致', 'Two passwords do not match'))
    return
  }
  resetLoading.value = true
  try {
    await request.post(`/v1/admin/rbac/users/${encodeURIComponent(resetRow.value.username)}/reset-password`, {
      password: resetForm.pwd
    })
    resetVisible.value = false
    ElMessage.success(t('密码已由后端重置', 'Password reset by backend'))
  } catch {
    ElMessage.error(t('密码重置失败，请稍后重试', 'Password reset failed, please try again later'))
  } finally {
    resetLoading.value = false
  }
}

onMounted(() => {
  loadUsers()
  loadRoles()
  loadPermissions()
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
.perm-tree { border: 1px solid var(--qn-border); border-radius: 10px; padding: 10px 12px; max-height: 560px; overflow: auto; background: #fbfcfe; }
.perm-node { display: inline-flex; align-items: center; gap: 8px; flex-wrap: wrap; padding: 2px 0; }
.perm-name { font-size: 13px; color: var(--qn-text); }
.perm-path { color: var(--qn-text-3); }
.explain { padding-left: 18px; font-size: 13px; color: var(--qn-text-2); line-height: 2.1; }
.info-note { margin-top: 12px; font-size: 12px; color: var(--qn-text-3); line-height: 1.6; }
.reset-alert { margin-bottom: 4px; }
.error-alert { margin-bottom: 14px; }
.dim { color: var(--qn-text-3); font-size: 12px; }
@media (max-width: 1100px) { .role-cards, .menu-tree-row { grid-template-columns: 1fr; flex-direction: column; } }
</style>
