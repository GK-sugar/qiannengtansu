import { describe, expect, it } from 'vitest'
import evidenceSource from '../../views/enterprise/evidence/index.vue?raw'
import loginSource from '../../views/login/index.vue?raw'
import exportSource from '../../views/enterprise/export/index.vue?raw'
import profileSource from '../../views/profile/index.vue?raw'
import verificationSource from '../../views/gov/verification/index.vue?raw'
import mainSource from '../../main.ts?raw'

/**
 * ISSUE-44 回归：取消确认不抛错、记住我生效、历史包可下载、死控件移除、多 tab 会话同步。
 */
describe('interaction regression guards', () => {
  it('cancel on confirm is caught and ignored', () => {
    expect(evidenceSource).toContain('await ElMessageBox.confirm')
    expect(evidenceSource.replace(/\r\n/g, '\n')).toContain('} catch {\n    return')
  })

  it('remember-me persists the username', () => {
    expect(loginSource).toContain("qnct_login_username")
    expect(loginSource).toContain('localStorage.setItem(REMEMBER_KEY')
  })

  it('historical package download is not disabled when fileId exists', () => {
    expect(exportSource).toContain(':disabled="!row.fileId && !row.file"')
  })

  it('dead controls are removed or replaced', () => {
    expect(profileSource).not.toContain("t('修改密码', 'Change Password')")
    expect(profileSource).toContain('由管理员重置')
    expect(verificationSource).not.toContain("row.epd_status === 'VERIFIED'\" link type=\"primary\"")
  })

  it('auth state is synchronized across tabs', () => {
    expect(mainSource).toContain("addEventListener('storage'")
    expect(mainSource).toContain('syncFromStorage')
  })
})
