<template>
  <div class="qn-layout">
    <!-- ======== 侧边栏：深碳底 + 翡翠绿高亮 ======== -->
    <aside class="qn-aside" :class="{ collapsed: asideCollapsed }">
      <div class="aside-brand" @click="$router.push(user?.homePath || '/')">
        <img src="@/assets/logo/logo-mark.svg" alt="logo" class="brand-logo" />
        <div v-show="!asideCollapsed" class="brand-text">
          <div class="brand-name">{{ UI.brandName() }}</div>
          <div class="brand-sub">{{ UI.brandSub() }}</div>
        </div>
      </div>

      <div class="aside-role" v-show="!asideCollapsed">
        <el-tag type="success" size="small" round>{{ roleLabel }}</el-tag>
        <span class="role-org">{{ user?.orgName }}</span>
      </div>

      <el-scrollbar class="aside-menu">
        <template v-for="m in menus" :key="m.path || m.title">
          <template v-if="m.children && m.children.length">
            <div v-show="!asideCollapsed" class="menu-group"
                 :class="{ collapsed: isGroupCollapsed(m) }"
                 role="button" tabindex="0" :title="menuTitle(m)" :aria-expanded="!isGroupCollapsed(m)"
                 @click="toggleGroup(m)" @keydown.enter.prevent="toggleGroup(m)" @keydown.space.prevent="toggleGroup(m)">
              <span class="group-name">{{ menuTitle(m) }}</span>
              <el-icon class="group-arrow"><ArrowDown /></el-icon>
            </div>
            <el-collapse-transition>
              <div v-show="asideCollapsed || !isGroupCollapsed(m)" class="menu-group-items">
                <div v-for="c in m.children" :key="c.path"
                     class="menu-item sub"
                     role="link" tabindex="0" :aria-label="menuTitle(c)"
                     :class="{ active: isActive(c.path) }"
                     @click="onClickMenu(c)"
                     @keydown.enter.prevent="onClickMenu(c)"
                     @keydown.space.prevent="onClickMenu(c)">
                  <el-icon :size="17"><component :is="c.icon" /></el-icon>
                  <span v-show="!asideCollapsed" class="menu-label">{{ menuTitle(c) }}</span>
                  <span v-show="!asideCollapsed && c.badge" class="menu-badge">{{ c.badge }}</span>
                </div>
              </div>
            </el-collapse-transition>
          </template>
          <div v-else class="menu-item"
               role="link" tabindex="0" :aria-label="menuTitle(m)"
               :class="{ active: isActive(m.path) }"
               @click="onClickMenu(m)"
               @keydown.enter.prevent="onClickMenu(m)"
               @keydown.space.prevent="onClickMenu(m)">
            <el-icon :size="18"><component :is="m.icon" /></el-icon>
            <span v-show="!asideCollapsed" class="menu-label">{{ menuTitle(m) }}</span>
            <span v-show="!asideCollapsed && m.badge" class="menu-badge">{{ m.badge }}</span>
          </div>
        </template>
      </el-scrollbar>

      <div class="aside-footer">
        <div class="user-chip" @click="router.push('/profile')">
          <div class="user-avatar" aria-hidden="true">{{ avatarText }}</div>
          <div v-show="!asideCollapsed" class="user-meta">
            <div class="user-name">{{ user?.realName }}</div>
            <div class="user-title">{{ user?.username }}</div>
          </div>
          <el-dropdown trigger="click" @command="onUserCmd" @click.stop>
            <el-icon class="user-more" :size="16"><MoreFilled /></el-icon>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="profile">{{ UI.dropdownProfile() }}</el-dropdown-item>
                <el-dropdown-item command="logout" divided>{{ UI.dropdownLogout() }}</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </div>
    </aside>

    <!-- ======== 右侧主体 ======== -->
    <div class="qn-main">
      <header class="qn-header">
        <div class="header-left">
          <button
            type="button"
            class="collapse-btn"
            :aria-label="asideCollapsed ? t('展开侧边栏', 'Expand sidebar') : t('折叠侧边栏', 'Collapse sidebar')"
            :title="asideCollapsed ? t('展开侧边栏', 'Expand sidebar') : t('折叠侧边栏', 'Collapse sidebar')"
            @click="asideCollapsed = !asideCollapsed"
          >
            <el-icon :size="18"><Expand v-if="asideCollapsed" /><Fold v-else /></el-icon>
          </button>
          <el-breadcrumb separator="/">
            <el-breadcrumb-item class="crumb-label">{{ roleLabel }}</el-breadcrumb-item>
            <el-breadcrumb-item class="crumb-now">{{ currentTitle }}</el-breadcrumb-item>
          </el-breadcrumb>
        </div>
        <div class="header-right">
          <el-popover placement="bottom-end" :width="360" trigger="click" @show="loadNotifications">
            <template #reference>
              <div class="notify-bell" :title="UI.notify()">
                <el-badge :value="unread" :hidden="unread === 0" :max="99">
                  <el-icon :size="18"><Bell /></el-icon>
                </el-badge>
              </div>
            </template>
            <div class="notify-head">
              <b>{{ UI.notify() }}</b>
              <el-button link type="primary" size="small" :disabled="unread === 0" @click="markAllRead">{{ UI.markAllRead() }}</el-button>
            </div>
            <div v-loading="notifyLoading" class="notify-list">
              <div v-if="!notifications.length" class="notify-empty">{{ UI.noNotify() }}</div>
              <div v-for="n in notifications" :key="n.id" class="notify-item"
                   :class="{ unread: n.readFlag === 0 }" @click="readOne(n)">
                <div class="n-title">{{ n.title }}</div>
                <div class="n-content">{{ n.content }}</div>
                <div class="n-time">{{ fmtNotifyTime(n.createTime) }}</div>
              </div>
            </div>
          </el-popover>
          <FormulaHelp />
          <div class="header-clock">
            <span class="hc-label"><i class="hc-dot"></i>{{ UI.now() }}</span>
            <span class="hc-time">{{ liveTime }}</span>
            <span class="hc-div"></span>
            <span class="hc-date">{{ liveDate }}</span>
          </div>
          <el-button link class="lang-btn" :title="UI.langTitle()" @click="toggleLocale">
            {{ UI.langLabel() }}
          </el-button>
        </div>
      </header>
      <main class="qn-content">
        <router-view v-slot="{ Component }">
          <transition name="fade-slide" mode="out-in">
            <component :is="Component" />
          </transition>
        </router-view>
      </main>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowDown, Bell } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { ROLE_MENUS, findMenuTitle, menuTitle, type MenuItem } from '@/config/menus'
import FormulaHelp from '@/components/FormulaHelp.vue'
import request from '@/utils/request'
import { locale, t, toggleLocale, UI } from '@/utils/i18n'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const asideCollapsed = ref(typeof window !== 'undefined' && window.innerWidth <= 768)
const user = computed(() => auth.user)
const roleLabel = computed(() => {
  locale.value // 依赖 locale 触发重新计算
  return (UI.roleLabel as any)[auth.roleKey]?.() || UI.roleLabel.default()
})
function filterByPermission(items: MenuItem[], allowed: Set<string>): MenuItem[] {
  const result: MenuItem[] = []
  for (const item of items) {
    if (item.children?.length) {
      const children = item.children.filter((child) => allowed.has(child.path))
      if (children.length) result.push({ ...item, children })
    } else if (allowed.has(item.path)) {
      result.push(item)
    }
  }
  return result
}

const menus = computed(() => {
  locale.value // 依赖 locale，切换语言时重新渲染菜单
  const all = ROLE_MENUS[auth.roleKey as keyof typeof ROLE_MENUS] ?? []
  const paths = auth.user?.menuPaths
  if (!Array.isArray(paths)) return all
  return filterByPermission(all, new Set(paths))
})

/* ---------- 侧边栏功能分区折叠 ---------- */
const GROUPS_KEY = 'qnct_menu_groups_collapsed'
function loadCollapsedGroups(): Record<string, boolean> {
  try {
    const raw = JSON.parse(localStorage.getItem(GROUPS_KEY) || '{}')
    return raw && typeof raw === 'object' && !Array.isArray(raw) ? raw : {}
  } catch {
    return {}
  }
}
const collapsedGroups = ref<Record<string, boolean>>(loadCollapsedGroups())
function isGroupCollapsed(m: MenuItem) {
  return !!collapsedGroups.value[m.path]
}
function persistGroupState() {
  try {
    localStorage.setItem(GROUPS_KEY, JSON.stringify(collapsedGroups.value))
  } catch {
    /* 隐私模式下忽略存储失败 */
  }
}
function toggleGroup(m: MenuItem) {
  collapsedGroups.value[m.path] = !collapsedGroups.value[m.path]
  persistGroupState()
}
// 进入某分组内页面时自动展开该分组，避免当前页面被折叠隐藏
watch(() => route.path, (path) => {
  const group = menus.value.find((m) => m.children?.some((c) => path === c.path || path.startsWith(c.path + '/')))
  if (group && collapsedGroups.value[group.path]) {
    collapsedGroups.value[group.path] = false
    persistGroupState()
  }
}, { immediate: true })
const currentTitle = computed(() => findMenuTitle(user.value?.key, route.path) || (route.meta.title as string) || '')
const liveTime = ref('')
const liveDate = ref('')
let clockTimer = 0
function tickLiveClock() {
  const now = new Date()
  const isEn = locale.value === 'en'
  const loc = isEn ? 'en-US' : 'zh-CN'
  liveTime.value = now.toLocaleTimeString(loc, { hour12: false })
  if (isEn) {
    liveDate.value = now.toLocaleDateString('en-US', { month: 'short', day: 'numeric', weekday: 'short' })
  } else {
    liveDate.value = `${now.getMonth() + 1}月${now.getDate()}日 周${'日一二三四五六'[now.getDay()]}`
  }
}
/** 本地首字母头像：不再依赖外部 dicebear 服务，避免内网裂图与外泄姓名 */
const avatarText = computed(() => (user.value?.realName || 'Q').slice(0, 1))

/* ---------- 站内通知中心（全站顶栏铃铛） ---------- */
interface NotifyItem {
  id: number
  bizType: string
  title: string
  content: string
  readFlag: number
  createTime: string
}
const unread = ref(0)
const notifications = ref<NotifyItem[]>([])
const notifyLoading = ref(false)
let notifyTimer: ReturnType<typeof setInterval> | null = null

async function loadUnread() {
  try {
    const res: any = await request.get('/v1/notify/unread-count')
    unread.value = res?.data?.count ?? 0
  } catch {
    unread.value = 0
  }
}
async function loadNotifications() {
  notifyLoading.value = true
  try {
    const res: any = await request.get('/v1/notify/list', { params: { page: 1, size: 8 } })
    notifications.value = res?.data?.records ?? []
    unread.value = notifications.value.filter((n) => n.readFlag === 0).length
  } catch {
    notifications.value = []
  } finally {
    notifyLoading.value = false
  }
}
async function readOne(n: NotifyItem) {
  if (n.readFlag === 1) return
  n.readFlag = 1
  unread.value = Math.max(0, unread.value - 1)
  try {
    await request.post(`/v1/notify/${n.id}/read`)
  } catch {
    /* 已读状态本地先行，失败不打断阅读 */
  }
}
async function markAllRead() {
  notifications.value.forEach((n) => (n.readFlag = 1))
  unread.value = 0
  try {
    await request.post('/v1/notify/read-all')
  } catch {
    /* ignore */
  }
}
function fmtNotifyTime(t?: string) {
  return t ? String(t).replace('T', ' ').slice(0, 16) : ''
}

function isActive(path: string) {
  return route.path === path || route.path.startsWith(path + '/')
}
function closeAsideOnMobile() {
  if (typeof window !== 'undefined' && window.innerWidth <= 768) {
    asideCollapsed.value = true
  }
}
function onClickMenu(m: { path: string; title: string; fullscreen?: boolean }) {
  closeAsideOnMobile()
  if (m.fullscreen) {
    const city = route.query.city
    window.open(m.path + (city ? '?city=' + encodeURIComponent(String(city)) : ''), '_blank')
    return
  }
  router.push(m.path)
}
async function onUserCmd(cmd: string) {
  if (cmd === 'logout') {
    await auth.logout()
    router.push('/login')
  } else if (cmd === 'profile') {
    router.push('/profile')
  }
}

onMounted(() => {
  tickLiveClock()
  clockTimer = window.setInterval(tickLiveClock, 1000)
  loadUnread()
  notifyTimer = setInterval(loadUnread, 60_000)
})
onBeforeUnmount(() => {
  clearInterval(clockTimer)
  if (notifyTimer) clearInterval(notifyTimer)
})
</script>

<style scoped lang="scss">
.qn-layout {
  display: flex;
  min-height: 100vh;
  background: var(--qn-bg);
}
/* ---------- 侧边栏 ---------- */
.qn-aside {
  width: 232px;
  flex-shrink: 0;
  display: flex;
  flex-direction: column;
  color: #c9d4e3;
  background: linear-gradient(180deg, #071222 0%, #060d1b 100%);
  border-right: 1px solid rgba(255, 255, 255, 0.06);
  transition: width 0.25s ease;
  position: sticky;
  top: 0;
  height: 100vh;
  z-index: 10;
  &.collapsed { width: 68px; }
}
.aside-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 18px 16px;
  cursor: pointer;
  .brand-logo { width: 36px; height: 36px; filter: drop-shadow(0 0 10px rgba(0, 181, 129, 0.55)); }
  .brand-name {
    font-size: 18px;
    font-weight: 700;
    letter-spacing: 3px;
    background: linear-gradient(90deg, #2bd8a2, #00d1ff);
    -webkit-background-clip: text;
    background-clip: text;
    color: transparent;
  }
  .brand-sub { font-size: 9px; letter-spacing: 1.5px; color: #4d607a; margin-top: 2px; }
}
.aside-role {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 4px 16px 14px;
  .role-org { font-size: 11px; color: #5c6e8a; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
}
.aside-menu { flex: 1; padding: 0 10px; }
.menu-group {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 16px 12px 4px;
  font-size: 11px;
  font-weight: 600;
  letter-spacing: 2px;
  color: rgba(141, 160, 186, 0.72);
  white-space: nowrap;
  user-select: none;
  cursor: pointer;
  border-radius: 8px;
  transition: color 0.2s ease;
  &:hover { color: #c9e8de; }
  .group-name { flex: 1; overflow: hidden; text-overflow: ellipsis; }
  .group-arrow { flex: none; font-size: 12px; transition: transform 0.2s ease; }
  &.collapsed .group-arrow { transform: rotate(-90deg); }
}
.menu-item.sub {
  height: 40px;
  margin: 2px 0;
  padding-left: 14px;
  font-size: 13px;
}
.menu-item {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 42px;
  padding: 0 12px;
  margin: 4px 0;
  border-radius: 10px;
  cursor: pointer;
  color: #8da0ba;
  font-size: 13.5px;
  transition: all 0.2s ease;
  position: relative;
  &:hover { color: #fff; background: rgba(0, 181, 129, 0.08); }
  &.active {
    color: #fff;
    background: linear-gradient(120deg, rgba(0, 181, 129, 0.22), rgba(0, 209, 255, 0.14));
    box-shadow: inset 0 0 0 1px rgba(0, 209, 255, 0.25);
    &::before {
      content: '';
      position: absolute;
      left: -10px;
      top: 50%;
      transform: translateY(-50%);
      width: 3px;
      height: 20px;
      border-radius: 3px;
      background: var(--qn-gradient);
    }
  }
  .menu-label { flex: 1; white-space: nowrap; }
  .menu-badge {
    min-width: 18px;
    height: 18px;
    line-height: 18px;
    text-align: center;
    font-size: 11px;
    border-radius: 9px;
    color: #fff;
    background: #ff4d4f;
  }
}
.aside-footer { padding: 12px; border-top: 1px solid rgba(255, 255, 255, 0.06); }
.user-chip {
  display: flex;
  align-items: center;
  gap: 10px;
  border-radius: 10px;
  padding: 8px;
  cursor: pointer;
  &:hover { background: rgba(255, 255, 255, 0.04); }
  .user-avatar { width: 34px; height: 34px; border-radius: 50%; border: 1px solid rgba(0, 209, 255, 0.4); flex-shrink: 0;
    display: flex; align-items: center; justify-content: center; font-size: 14px; font-weight: 700; color: #eaf6ff;
    background: linear-gradient(135deg, #0e6e8c, #0b3d52); }
  .user-meta { flex: 1; min-width: 0; }
  .user-name { font-size: 13px; color: #fff; }
  .user-title { font-size: 11px; color: #5c6e8a; }
  .user-more { color: #5c6e8a; }
}
/* ---------- 主体 ---------- */
.qn-main { flex: 1; min-width: 0; display: flex; flex-direction: column; }
.qn-header {
  height: 56px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 24px;
  background: rgba(255, 255, 255, 0.8);
  backdrop-filter: blur(10px);
  border-bottom: 1px solid var(--qn-border);
  position: sticky;
  top: 0;
  z-index: 9;
}
.header-left { display: flex; align-items: center; gap: 14px; }
.collapse-btn {
  display: inline-flex; align-items: center; justify-content: center;
  padding: 0; border: 0; background: transparent; line-height: 1;
  color: var(--qn-text-2); cursor: pointer;
  &:hover { color: var(--qn-primary); }
  &:focus-visible { outline: 2px solid var(--qn-primary); outline-offset: 2px; border-radius: 6px; }
}
.crumb-label { color: var(--qn-text-3); }
.crumb-now { color: var(--qn-text); font-weight: 600; }
.header-right { display: flex; align-items: center; gap: 10px; flex-wrap: nowrap; min-width: 0; }
.header-right > * { flex: none; }
.header-clock {
  display: inline-flex; align-items: center; gap: 10px;
  height: 34px; padding: 0 13px; border-radius: 11px;
  background: linear-gradient(150deg, #0d3040, #08222d);
  border: 1px solid rgba(126, 240, 194, 0.22);
  box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.08), 0 6px 16px rgba(2, 16, 20, 0.16);
  color: #eafff7; white-space: nowrap; font-variant-numeric: tabular-nums;
  .hc-label { display: inline-flex; align-items: center; gap: 5px; font-size: 10px; letter-spacing: 1.5px; color: #8fe5c6; }
  .hc-dot { width: 6px; height: 6px; border-radius: 50%; background: #2bd8a2; animation: env-pulse 2s ease infinite; }
  .hc-time {
    font-family: ui-monospace, Consolas, monospace;
    font-size: 16px; font-weight: 700; letter-spacing: .5px;
    background: linear-gradient(120deg, #ffffff 15%, #b7ffe4 100%);
    -webkit-background-clip: text; background-clip: text; color: transparent;
  }
  .hc-div { width: 1px; height: 16px; background: linear-gradient(180deg, transparent, rgba(126, 240, 194, 0.45), transparent); }
  .hc-date { font-size: 11px; color: #a9d9c8; }
}
.env-pill {
  display: inline-flex; align-items: center; gap: 7px;
  padding: 6px 12px; border-radius: 999px;
  font-size: 12px; font-weight: 700; letter-spacing: .2px;
  color: #00795c; background: linear-gradient(135deg, #e9fbf4, #eefaff);
  border: 1px solid #b8ebd9;
  white-space: nowrap;
  .dot { width: 7px; height: 7px; border-radius: 50%; background: #00b581; box-shadow: 0 0 0 0 rgba(0,181,129,.45); animation: env-pulse 1.8s ease infinite; flex: none; }
}
@keyframes env-pulse { 0%,100% { box-shadow: 0 0 0 0 rgba(0,181,129,.45); } 50% { box-shadow: 0 0 0 5px rgba(0,181,129,0); } }
.notify-bell {
  display: flex; align-items: center; justify-content: center; width: 30px; height: 30px;
  border-radius: 8px; color: var(--qn-text-2); cursor: pointer; transition: background .2s, color .2s;
  &:hover { background: rgba(0, 209, 255, 0.08); color: var(--qn-primary); }
}
.notify-head {
  display: flex; align-items: center; justify-content: space-between; padding-bottom: 8px;
  border-bottom: 1px solid #eef2f7; margin-bottom: 4px; font-size: 13px; color: var(--qn-text);
}
.notify-list { max-height: 360px; overflow-y: auto; }
.notify-empty { padding: 26px 0; text-align: center; font-size: 12.5px; color: var(--qn-text-3); }
.notify-item {
  padding: 10px 8px; border-radius: 8px; cursor: pointer; transition: background .2s;
  &:hover { background: #f5f9fd; }
  &.unread .n-title::before {
    content: ''; display: inline-block; width: 6px; height: 6px; border-radius: 50%;
    background: #00b581; margin-right: 6px; vertical-align: 1px;
  }
  .n-title { font-size: 12.5px; font-weight: 600; color: var(--qn-text); }
  .n-content {
    font-size: 11.5px; color: var(--qn-text-3); margin-top: 3px; line-height: 1.55;
    display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden;
  }
  .n-time { font-size: 10.5px; color: #9aa9bb; margin-top: 4px; }
}
.qn-content { flex: 1; padding: 20px 24px 32px; max-width: 1520px; width: 100%; margin: 0 auto; }
@media (max-width: 1100px) {
  .header-clock .hc-date, .header-clock .hc-div { display: none; }
  .env-pill { display: none; }
}
@media (max-width: 900px) {
  .crumb-label { display: none; }
}
@media (max-width: 768px) {
  /* 窄屏：侧栏收起为抽屉（默认隐藏，点折叠按钮滑出），内容占满屏宽并允许内部横向滚动 */
  .qn-layout { overflow-x: hidden; }
  .qn-aside {
    position: fixed;
    top: 0;
    bottom: 0;
    z-index: 1200;
    width: 232px;
    height: 100vh;
    transform: translateX(0);
    box-shadow: 0 18px 48px rgba(0, 0, 0, 0.45);
    transition: transform 0.25s ease;
    &.collapsed { transform: translateX(-100%); width: 232px; }
  }
  .qn-main { width: 100%; }
  .qn-content { padding: 14px 12px 26px; overflow-x: auto; }
  /* 触控目标 ≥44px */
  :deep(.el-button) { min-height: 44px; }
  :deep(.el-input__wrapper), :deep(.el-select__wrapper) { min-height: 44px; }
  .menu-item, .menu-item.sub { height: 44px; min-height: 44px; }
  .collapse-btn, .notify-bell { width: 44px; height: 44px; display: inline-flex; align-items: center; justify-content: center; }
}
@media (max-width: 700px) {
  .env-pill { display: none; }
  .qn-content { padding: 16px 14px 26px; }
}
@media (max-width: 560px) {
  .header-clock { display: none; }
  .header-right { gap: 8px; }
  :deep(.fh-trigger.el-button) { height: 30px; padding: 0 8px; font-size: 12px; }
  .crumb-label { display: none; }
  .qn-header { padding: 0 14px; }
}
</style>