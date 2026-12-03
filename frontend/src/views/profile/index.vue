<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('个人信息', 'Profile') }}</div>
      <div class="sub">{{ roleLabel }} · {{ user?.orgName }} ｜ {{ t('账号资料与登录安全', 'Account Info & Login Security') }}</div>
    </div>

    <div class="pf-grid">
      <!-- 身份名片 -->
      <div class="pf-card">
        <div class="pf-cover"><span class="pf-cover-mark">QIANNENG · CARBON TRACE</span></div>
        <div class="pf-body">
          <div class="pf-head">
            <div class="pf-avatar">
              <span>{{ initial }}</span>
              <i class="pf-online"></i>
            </div>
            <div class="pf-id">
              <div class="pf-name">{{ user?.realName }}</div>
              <div class="pf-subline">
                <el-tag round size="small" type="success">{{ roleLabel }}</el-tag>
              </div>
            </div>
          </div>

          <div class="pf-rows">
            <div class="pf-row"><span>{{ t('登录账号', 'Account') }}</span><b>{{ user?.username }}</b></div>
            <div class="pf-row"><span>{{ t('所属单位', 'Organization') }}</span><b>{{ user?.orgName }}</b></div>
            <div class="pf-row"><span>{{ t('数据范围', 'Data Scope') }}</span><b>{{ scopeText }}</b></div>
            <div class="pf-row"><span>{{ t('默认工作台', 'Default Workbench') }}</span><b>{{ homeText }}</b></div>
          </div>

          <div class="pf-actions">
            <el-button type="primary" @click="router.push(user?.homePath || '/')">{{ t('返回工作台', 'Back to Workbench') }}</el-button>
            <el-button plain type="danger" @click="onLogout">{{ t('退出登录', 'Sign Out') }}</el-button>
          </div>
        </div>
      </div>

      <div class="pf-side">
        <!-- 账户安全 -->
        <div class="page-card">
          <div class="page-card-title"><h3>{{ t('账户与登录安全', 'Account & Login Security') }}</h3></div>
          <div class="sec-row">
            <div class="sr-main">
              <div class="sr-name">{{ t('登录密码', 'Login Password') }}</div>
              <div class="sr-desc">{{ t('当前环境请联系系统管理员重置密码', 'Please contact admin to reset password') }}</div>
            </div>
            <el-button size="small" plain disabled>{{ t('修改密码', 'Change Password') }}</el-button>
          </div>
          <div class="sec-row">
            <div class="sr-main">
              <div class="sr-name">{{ t('当前登录', 'Current Login') }}</div>
              <div class="sr-desc">{{ t('本机 · 浏览器会话', 'This device · Browser session') }}</div>
            </div>
            <el-tag size="small" type="success" round>{{ t('在线', 'Online') }}</el-tag>
          </div>
          <div class="sec-row">
            <div class="sr-main">
              <div class="sr-name">{{ t('登录凭证', 'Credential') }}</div>
              <div class="sr-desc">{{ t('账号密码登录，签发 JWT；退出后本地凭证即清除', 'Password login issues JWT; cleared after logout') }}</div>
            </div>
            <el-tag size="small" type="info" round>JWT</el-tag>
          </div>
          <div class="sec-note"><el-icon><Lock /></el-icon>{{ t('关键操作（核算、签发、派单）均写入操作审计与哈希链存证。', 'Key ops (accounting, issuance, dispatch) are audit-logged and hash-chained.') }}</div>
        </div>
      </div>
    </div>

  </div>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { useRouter } from 'vue-router'
import { Lock } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { ROLE_MENUS } from '@/config/menus'
import type { RoleKey } from '@/types/auth'
import { t } from '@/utils/i18n'

const router = useRouter()
const auth = useAuthStore()
const user = computed(() => auth.user)

const initial = computed(() => (user.value?.realName || 'Q').slice(0, 1))
const menus = computed(() => ROLE_MENUS[(auth.roleKey as RoleKey) || 'enterprise'] ?? [])
const roleLabels: Record<RoleKey, string> = {
  enterprise: t('企业用户', 'Enterprise'),
  gov: t('省厅监管', 'Provincial Regulator'),
  agency: t('核查机构', 'Verifier Agency'),
  national: t('国家审批', 'National Approver'),
  admin: t('超级管理员', 'Super Admin')
}
const roleLabel = computed(() => roleLabels[auth.roleKey as RoleKey] || t('平台用户', 'Platform User'))
const scopeMap: Record<string, string> = {
  ALL: t('全平台授权范围', 'Full Platform Scope'),
  REGION: t('省级授权范围', 'Provincial Scope'),
  ORG: t('本机构授权范围', 'Organization Scope')
}
const scopeText = computed(() => scopeMap[user.value?.dataScope || ''] || t('按角色授权', 'By Role'))
const homeText = computed(() => {
  const m = menus.value.find((x) => x.path === user.value?.homePath)
  return m?.title ?? user.value?.homePath ?? '-'
})

async function onLogout() {
  await auth.logout()
  router.push('/login')
}

</script>

<style scoped lang="scss">
.pf-grid { display: grid; grid-template-columns: minmax(0, 4fr) minmax(0, 7fr); gap: 16px; align-items: start; }
.pf-side { display: flex; flex-direction: column; gap: 16px; min-width: 0; }

.pf-card {
  min-width: 0;
  background: var(--qn-card);
  border: 1px solid var(--qn-border);
  border-radius: var(--qn-radius);
  box-shadow: var(--qn-shadow);
  overflow: hidden;
}
.pf-cover {
  position: relative;
  height: 108px;
  overflow: hidden;
  background:
    radial-gradient(300px 170px at 88% -40%, rgba(0, 209, 255, 0.36), transparent 66%),
    linear-gradient(118deg, #04222c 0%, #06483e 52%, #05604e 100%);
  &::before {
    content: '';
    position: absolute; inset: 0;
    background-image:
      linear-gradient(rgba(255, 255, 255, 0.05) 1px, transparent 1px),
      linear-gradient(90deg, rgba(255, 255, 255, 0.05) 1px, transparent 1px);
    background-size: 42px 42px;
    mask-image: radial-gradient(ellipse 80% 130% at 72% -10%, #000 15%, transparent 78%);
    -webkit-mask-image: radial-gradient(ellipse 80% 130% at 72% -10%, #000 15%, transparent 78%);
  }
  &::after {
    content: '';
    position: absolute; right: -34px; top: -96px; width: 236px; height: 236px; border-radius: 50%;
    border: 1px solid rgba(126, 240, 194, 0.32);
    box-shadow: inset 0 0 70px rgba(0, 209, 255, 0.14), 0 0 0 24px rgba(126, 240, 194, 0.045);
    animation: pf-halo 9s ease-in-out infinite;
  }
}
@keyframes pf-halo {
  0%, 100% { transform: translateY(0); }
  50% { transform: translateY(-10px); }
}
.pf-cover-mark {
  position: absolute; right: 20px; bottom: 12px; z-index: 1;
  font-size: 9.5px; letter-spacing: 2.5px; color: rgba(190, 255, 232, 0.5);
}
.pf-body {
  position: relative;
  z-index: 1;
  padding: 0 24px 24px;
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 6px;
}
.pf-head {
  width: 100%;
  display: flex;
  align-items: flex-start;
  gap: 18px;
}
.pf-avatar {
  position: relative;
  flex: none;
  margin-top: -46px;
  width: 90px; height: 90px; border-radius: 50%;
  display: flex; align-items: center; justify-content: center;
  border: 4px solid #fff;
  background: linear-gradient(145deg, #00d1ff 0%, #00b581 58%, #008f6b 100%);
  box-shadow: 0 12px 26px rgba(4, 54, 42, 0.22);
  span { font-size: 34px; font-weight: 800; color: #fff; line-height: 1; text-shadow: 0 2px 6px rgba(0, 60, 48, 0.35); }
  .pf-online {
    position: absolute; right: 3px; bottom: 3px; width: 14px; height: 14px; border-radius: 50%;
    background: #2bd8a2; border: 2.5px solid #fff;
  }
}
.pf-id { min-width: 0; padding-bottom: 4px; }
.pf-name { font-size: 22px; font-weight: 700; color: var(--qn-text); letter-spacing: 0.5px; }
.pf-subline { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; margin-top: 6px; }
.pf-title { font-size: 12.5px; color: var(--qn-text-2); }
.pf-rows { width: 100%; margin-top: 14px; border-top: 1px dashed var(--qn-border); }
.pf-row {
  display: flex; justify-content: space-between; gap: 14px;
  padding: 9px 0; border-bottom: 1px dashed var(--qn-border); font-size: 13px;
  span { color: var(--qn-text-3); white-space: nowrap; }
  b { color: var(--qn-text); text-align: right; font-weight: 600; }
}
.pf-actions { width: 100%; margin-top: 18px; display: flex; gap: 10px; }

.sec-row {
  display: flex; align-items: center; justify-content: space-between; gap: 16px;
  padding: 12px 0; border-bottom: 1px dashed var(--qn-border);
  &:last-of-type { border-bottom: none; }
  .sr-name { font-size: 13.5px; font-weight: 600; color: var(--qn-text); }
  .sr-desc { font-size: 11.5px; color: #64748b; margin-top: 3px; }
}
.sec-note {
  margin-top: 10px; padding: 10px 12px; border-radius: 10px;
  display: flex; align-items: center; gap: 8px;
  font-size: 11.5px; color: #64748b;
  background: #f2f5f9; border: 1px dashed var(--qn-border);
}
@media (max-width: 1100px) {
  .pf-grid { grid-template-columns: minmax(0, 1fr); }
}
</style>