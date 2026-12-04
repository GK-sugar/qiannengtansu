export type RoleKey = 'enterprise' | 'gov' | 'agency' | 'national' | 'admin'

export interface AuthUser {
  key: RoleKey
  id?: number
  username: string
  realName: string
  orgId?: number
  orgName: string
  dataScope?: string
  homePath: string
  permissions?: string[]
  menuPaths?: string[]
}
