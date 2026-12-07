import { createRouter, createWebHistory } from 'vue-router'
import type { RouteLocationNormalized, RouteRecordRaw } from 'vue-router'
import { watch } from 'vue'
import { useAuthStore } from '@/stores/auth'
import { locale } from '@/utils/i18n'
import { documentTitleFor } from '@/utils/docTitle'

/**
 * 路由设计（五端 + 公开页）
 * - 需要登录：/enterprise、/gov、/agency、/admin（守卫校验 Token 与角色）
 * - 免登录：/login、/verify/:token（公开验真页）
 * - /checkin/:taskId 属移动执法 H5，需 gov 登录后访问（未登录跳登录并回跳）
 */
const routes: RouteRecordRaw[] = [
  {
    path: '/',
    redirect: '/login'
  },
  {
    path: '/login',
    name: 'Login',
    component: () => import('@/views/login/index.vue'),
    meta: { public: true, title: '登录', titleEn: 'Sign in' }
  },
  // 公开注册页：企业 / 核查机构申请须省级初审 + 国家终审（省/国家级账号不开放注册）
  {
    path: '/register',
    name: 'Register',
    component: () => import('@/views/register/index.vue'),
    meta: { public: true, title: '机构注册', titleEn: 'Register' }
  },
  // 公开验真页（扫码 /verify/:token 免登录进入）
  {
    path: '/verify/:token',
    name: 'Verify',
    component: () => import('@/views/verify/index.vue'),
    meta: { public: true, title: '碳足迹护照 · 验真', titleEn: 'Carbon Footprint Passport · Verification', wide: true }
  },
  // CBAM 证书公开验真（编号 + 验真码）
  {
    path: '/verify-cert',
    name: 'VerifyCert',
    component: () => import('@/views/verify-cert/index.vue'),
    meta: { public: true, title: 'CBAM 证书验真', titleEn: 'CBAM Certificate Verification' }
  },
  // 移动执法 H5 打卡（核查员手机打开；接口在 /api/v1/gov 下，需 gov 登录）
  {
    path: '/checkin/:taskId',
    name: 'Checkin',
    component: () => import('@/views/checkin/index.vue'),
    meta: { roles: ['gov', 'admin'], title: '执法打卡', titleEn: 'Inspection Check-in', wide: true }
  },
  // ============ 企业端 ============
  {
    path: '/enterprise',
    component: () => import('@/layout/MainLayout.vue'),
    meta: { roles: ['enterprise'] },
    children: [
      { path: 'dashboard', name: 'EntDashboard', component: () => import('@/views/enterprise/dashboard/index.vue'), meta: { title: '数据看板' } },
      { path: 'data-entry', name: 'EntDataEntry', component: () => import('@/views/enterprise/data-entry/index.vue'), meta: { title: '碳数据填报' } },
      { path: 'lab-report', name: 'EntLabReport', component: () => import('@/views/enterprise/lab-report/index.vue'), meta: { title: '化验单识别' } },
      { path: 'calc-report', name: 'EntCalcReport', component: () => import('@/views/enterprise/calc-report/index.vue'), meta: { title: '碳排核算与报告' } },
      { path: 'rectify', name: 'EntRectify', component: () => import('@/views/enterprise/rectify/index.vue'), meta: { title: '整改计划与预算' } },
      { path: 'vam', name: 'EntVam', component: () => import('@/views/enterprise/vam/index.vue'), meta: { title: '瓦斯与合规' } },
      { path: 'carbon-account', name: 'EntCarbonAccount', component: () => import('@/views/enterprise/carbon-account/index.vue'), meta: { title: '碳账户与履约' } },
      { path: 'footprint', name: 'EntFootprint', component: () => import('@/views/enterprise/footprint/index.vue'), meta: { title: '产品碳足迹' } },
      { path: 'cbam', name: 'EntCbam', component: () => import('@/views/enterprise/cbam/index.vue'), meta: { title: 'CBAM 申报' } },
      { path: 'ai', name: 'EntAi', component: () => import('@/views/enterprise/ai/index.vue'), meta: { title: 'AI 碳管家' } },
      { path: 'passport', name: 'EntPassport', component: () => import('@/views/enterprise/passport/index.vue'), meta: { title: '护照申请' } },
      { path: 'supply', name: 'EntSupply', component: () => import('@/views/enterprise/supply/index.vue'), meta: { title: '供应链协同' } },
      { path: 'scope3', name: 'EntScope3', component: () => import('@/views/enterprise/scope3/index.vue'), meta: { title: 'Scope 3 分摊' } },
      { path: 'logistics', name: 'EntLogistics', component: () => import('@/views/enterprise/logistics/index.vue'), meta: { title: '物流追踪' } },
      { path: 'finance', name: 'EntFinance', component: () => import('@/views/enterprise/finance/index.vue'), meta: { title: '绿色金融' } },
      { path: 'esg', name: 'EntEsg', component: () => import('@/views/enterprise/esg/index.vue'), meta: { title: 'ESG 披露' } },
      { path: 'export', name: 'EntExport', component: () => import('@/views/enterprise/export/index.vue'), meta: { title: '出海数据包' } },
      { path: 'evidence', name: 'EntEvidence', component: () => import('@/views/enterprise/evidence/index.vue'), meta: { title: '证据链管理' } },
      { path: 'benchmark', name: 'EntBenchmark', component: () => import('@/views/agency/benchmark/index.vue'), meta: { title: '能效对标' } },
      { path: 'standards', name: 'EntStandards', component: () => import('@/views/standards/index.vue'), meta: { title: '标准与政策库' } }
    ]
  },
  // ============ 省厅监管端 ============
  {
    path: '/gov',
    component: () => import('@/layout/MainLayout.vue'),
    meta: { roles: ['gov'] },
    children: [
      { path: 'dashboard', name: 'GovDashboard', component: () => import('@/views/gov/dashboard/index.vue'), meta: { title: '监管工作台' } },
      { path: 'review', name: 'GovReview', component: () => import('@/views/gov/review/index.vue'), meta: { title: '智能初审台' } },
      { path: 'passport', name: 'GovPassport', component: () => import('@/views/gov/passport/index.vue'), meta: { title: '护照初审' } },
      { path: 'register', name: 'GovRegister', component: () => import('@/views/gov/register/index.vue'), meta: { title: '注册审批' } },
      { path: 'dispatch', name: 'GovDispatch', component: () => import('@/views/gov/dispatch/index.vue'), meta: { title: '核查派单' } },
      { path: 'verification', name: 'GovVerification', component: () => import('@/views/gov/verification/index.vue'), meta: { title: '核查工作台' } },
      { path: 'factors', name: 'GovFactors', component: () => import('@/views/gov/factors/index.vue'), meta: { title: '因子库管理' } },
      { path: 'seal', name: 'GovSeal', component: () => import('@/views/gov/seal/index.vue'), meta: { title: '意见书回传' } },
      { path: 'standards', name: 'GovStandards', component: () => import('@/views/standards/index.vue'), meta: { title: '标准与政策库' } },
      { path: 'city/:name', name: 'GovCityDetail', component: () => import('@/views/gov/city-detail/index.vue'), meta: { title: '市州碳排放详情', titleEn: 'City Emission Details' } }
    ]
  },
  // 态势大屏：独立全屏路由（无侧边栏）
  {
    path: '/gov/big-screen',
    name: 'GovBigScreen',
    component: () => import('@/views/gov/big-screen/index.vue'),
    meta: { roles: ['gov'], title: '贵州省碳排放态势感知大屏', fullscreen: true }
  },
  // ============ 核查机构端 ============
  {
    path: '/agency',
    component: () => import('@/layout/MainLayout.vue'),
    meta: { roles: ['agency'] },
    children: [
      { path: 'dashboard', name: 'AgeDashboard', component: () => import('@/views/agency/dashboard/index.vue'), meta: { title: '数据包接收' } },
      { path: 'review', name: 'AgeReview', component: () => import('@/views/agency/review/index.vue'), meta: { title: '国际标准复核' } },
      { path: 'passport', name: 'AgePassport', component: () => import('@/views/agency/passport/index.vue'), meta: { title: '护照签发' } },
      { path: 'benchmark', name: 'AgeBenchmark', component: () => import('@/views/agency/benchmark/index.vue'), meta: { title: '能效对标' } }
    ]
  },
  // ============ 超级管理员端 ============
  // ============ 国家级审批部门端（终审发证 · 宏观监管） ============
  {
    path: '/national',
    component: () => import('@/layout/MainLayout.vue'),
    meta: { roles: ['national'] },
    children: [
      { path: 'issuance', name: 'NatIssuance', component: () => import('@/views/national/issuance/index.vue'), meta: { title: '终审与发证中心' } },
      { path: 'register', name: 'NatRegister', component: () => import('@/views/national/register/index.vue'), meta: { title: '注册终审' } },
      { path: 'monitor', name: 'NatMonitor', component: () => import('@/views/national/monitor/index.vue'), meta: { title: '跨国互认监控' } },
      { path: 'forecast', name: 'NatForecast', component: () => import('@/views/national/forecast/index.vue'), meta: { title: '宏观预测驾驶舱' } },
      { path: 'tariff', name: 'NatTariff', component: () => import('@/views/national/tariff/index.vue'), meta: { title: '国际关税预警' } },
      { path: 'blacklist', name: 'NatBlacklist', component: () => import('@/views/national/blacklist/index.vue'), meta: { title: '黑名单通报系统' } },
      { path: 'standards', name: 'NatStandards', component: () => import('@/views/standards/index.vue'), meta: { title: '标准与政策库' } }
    ]
  },  {
    path: '/admin',
    component: () => import('@/layout/MainLayout.vue'),
    meta: { roles: ['admin'] },
    children: [
      { path: 'dashboard', name: 'AdmDashboard', component: () => import('@/views/admin/dashboard/index.vue'), meta: { title: '系统监控看板' } },
      { path: 'rbac', name: 'AdmRbac', component: () => import('@/views/admin/rbac/index.vue'), meta: { title: 'RBAC 权限控制中心' } },
      { path: 'audit-center', name: 'AdmAuditCenter', component: () => import('@/views/admin/audit-center/index.vue'), meta: { title: '全链路操作审计与可信存证中心' } },
      { path: 'dict', name: 'AdmDict', component: () => import('@/views/admin/dict/index.vue'), meta: { title: '数据字典与基础配置' } },
      { path: 'api-key', name: 'AdmApiKey', component: () => import('@/views/admin/api-key/index.vue'), meta: { title: '开放 API 管理' } },
      { path: 'finance', name: 'AdmFinance', component: () => import('@/views/admin/finance/index.vue'), meta: { title: '绿色金融审批' } },
      { path: 'monitor', name: 'AdmMonitor', component: () => import('@/views/admin/monitor/index.vue'), meta: { title: '系统运行与接口监控' } }
    ]
  },
  // ============ 个人信息（五端通用） ============
  {
    path: '/profile',
    component: () => import('@/layout/MainLayout.vue'),
    meta: { roles: ['enterprise', 'gov', 'agency', 'national', 'admin'], title: '个人信息', titleEn: 'Profile' },
    children: [
      { path: '', name: 'Profile', component: () => import('@/views/profile/index.vue'), meta: { title: '个人信息', titleEn: 'Profile' } }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/login' }
]

const router = createRouter({
  history: createWebHistory(),
  routes,
  scrollBehavior: () => ({ top: 0 })
})

// 全局守卫：未登录 → 登录页；角色不符 → 登录页（演示模式按 localStorage 用户判断）
function applyDocumentTitle(to: RouteLocationNormalized) {
  const meta = to.meta as { title?: string; titleEn?: string }
  document.title = documentTitleFor(to.path, meta)
}

router.beforeEach((to) => {
  applyDocumentTitle(to)
  const auth = useAuthStore()
  if (to.meta.public) return true
  if (!auth.isLoggedIn) {
    return { path: '/login', query: { redirect: to.fullPath } }
  }
  const roles = to.matched.flatMap((r) => (r.meta?.roles as string[]) ?? [])
  if (roles.length && !roles.includes(auth.user?.key ?? '')) {
    // 角色无权访问：跳回该用户自己的首页
    return { path: auth.user?.homePath || '/login' }
  }
  const menuPaths = auth.user?.menuPaths
  if (Array.isArray(menuPaths)) {
    const path = to.path
    const alwaysAllowed = path === '/profile' || path.startsWith('/gov/city/') || path.startsWith('/checkin/')
    if (!alwaysAllowed && !menuPaths.includes(path)) {
      const home = auth.user?.homePath
      return { path: home && menuPaths.includes(home) ? home : '/profile' }
    }
  }
  return true
})

// 语言切换不重新导航时，同步刷新已渲染页面的浏览器标题
watch(locale, () => {
  const current = router.currentRoute.value
  if (current?.matched?.length) applyDocumentTitle(current)
})

export default router