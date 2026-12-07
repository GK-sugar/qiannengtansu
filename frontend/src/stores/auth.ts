import { defineStore } from 'pinia'
import request from '@/utils/request'
import { loadDictsFromBackend } from '@/utils/statusDict'
import { t } from '@/utils/i18n'
import type { AuthUser, RoleKey } from '@/types/auth'

const TOKEN_KEY = 'qnct_token'
const USER_KEY = 'qnct_user'
const ROLE_KEYS: RoleKey[] = ['enterprise', 'gov', 'agency', 'national', 'admin']

interface AuthState {
  token: string
  user: AuthUser | null
}

function isRoleKey(value: unknown): value is RoleKey {
  return typeof value === 'string' && ROLE_KEYS.includes(value as RoleKey)
}

function readStoredUser(): AuthUser | null {
  try {
    const raw = JSON.parse(localStorage.getItem(USER_KEY) || 'null')
    if (!raw || !isRoleKey(raw.key)) return null
    return {
      key: raw.key,
      id: raw.id,
      username: raw.username || '',
      realName: raw.realName || raw.username || '',
      orgId: raw.orgId,
      orgName: raw.orgName || '',
      dataScope: raw.dataScope,
      homePath: raw.homePath || '/',
      permissions: Array.isArray(raw.permissions) ? raw.permissions : undefined,
      menuPaths: Array.isArray(raw.menuPaths) ? raw.menuPaths : undefined
    }
  } catch {
    return null
  }
}

export const useAuthStore = defineStore('auth', {
  state: (): AuthState => {
    localStorage.removeItem('qnct_pwd_overrides')
    return {
      token: localStorage.getItem(TOKEN_KEY) || '',
      user: readStoredUser()
    }
  },
  getters: {
    isLoggedIn: (s) => !!s.token && !!s.user,
    roleKey: (s): RoleKey | '' => s.user?.key ?? ''
  },
  actions: {
    async login(username: string, password: string) {

      return this.realLogin(username, password)
    },
    async realLogin(username: string, password: string) {
      const response = await request.post('/v1/auth/login', { username, password }) as any
      const result = response?.data ?? response
      if (!result?.token) throw new Error(t('登录失败：未获取到令牌', 'Sign-in failed: no token returned'))
      const raw = result?.user ?? result?.info ?? {}
      if (!isRoleKey(raw.roleKey)) throw new Error(t('登录失败：用户角色无效', 'Sign-in failed: invalid user role'))
      const user: AuthUser = {
        key: raw.roleKey,
        id: raw.id,
        username: raw.username || username,
        realName: raw.realName || username,
        orgId: raw.orgId,
        orgName: raw.orgName || '',
        dataScope: raw.dataScope,
        homePath: raw.homePath || '/',
        permissions: Array.isArray(raw.permissions) ? raw.permissions : undefined,
        menuPaths: Array.isArray(raw.menuPaths) ? raw.menuPaths : undefined
      }
      this.setSession(result.token, user)
      void loadDictsFromBackend()
      return user
    },
    syncFromStorage() {
      this.token = localStorage.getItem(TOKEN_KEY) || ''
      this.user = this.token ? readStoredUser() : null
    },
    setSession(token: string, user: AuthUser) {
      this.token = token
      this.user = user
      localStorage.setItem(TOKEN_KEY, token)
      localStorage.setItem(USER_KEY, JSON.stringify(user))
    },
    async logout() {
      this.token = ''
      this.user = null
      localStorage.removeItem(TOKEN_KEY)
      localStorage.removeItem(USER_KEY)
    }
  }
})
