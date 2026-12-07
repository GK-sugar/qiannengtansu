import type { RoleKey } from '@/types/auth'
import { locale } from '@/utils/i18n'

export interface MenuItem {
  path: string
  title: string
  titleEn?: string
  icon: string
  badge?: number
  fullscreen?: boolean
  children?: MenuItem[]
}

/** 五端侧边导航（由角色驱动，侧边栏 + 面包屑共用；titleEn 支持中英切换） */
export const ROLE_MENUS: Record<RoleKey, MenuItem[]> = {
  enterprise: [
    { path: '/enterprise/dashboard', title: '数据看板', titleEn: 'Dashboard', icon: 'Odometer' },
    {
      path: '#data', title: '数据与核算', titleEn: 'Data & Calculation', icon: 'EditPen',
      children: [
        { path: '/enterprise/data-entry', title: '碳数据填报', titleEn: 'Data Entry', icon: 'EditPen' },
        { path: '/enterprise/lab-report', title: '化验单识别', titleEn: 'Lab Report OCR', icon: 'Camera' },
        { path: '/enterprise/calc-report', title: '碳排核算与报告', titleEn: 'Calculation & Report', icon: 'TrendCharts' },
        { path: '/enterprise/benchmark', title: '能效对标', titleEn: 'Energy Benchmark', icon: 'DataLine' }
      ]
    },
    {
      path: '#compliance', title: '合规与履约', titleEn: 'Compliance', icon: 'DocumentChecked',
      children: [
        { path: '/enterprise/vam', title: '瓦斯与合规', titleEn: 'VAM & Compliance', icon: 'WindPower' },
        { path: '/enterprise/rectify', title: '整改计划与预算', titleEn: 'Rectification Plan', icon: 'DocumentChecked' },
        { path: '/enterprise/carbon-account', title: '碳账户与履约', titleEn: 'Carbon Account', icon: 'Wallet' },
        { path: '/enterprise/evidence', title: '证据链管理', titleEn: 'Evidence Chain', icon: 'Files' }
      ]
    },
    {
      path: '#products', title: '产品与出口', titleEn: 'Products & Export', icon: 'Box',
      children: [
        { path: '/enterprise/footprint', title: '产品碳足迹', titleEn: 'Product Footprint', icon: 'Box' },
        { path: '/enterprise/cbam', title: 'CBAM 申报', titleEn: 'CBAM Declaration', icon: 'Ship' },
        { path: '/enterprise/passport', title: '护照申请', titleEn: 'Passport', icon: 'Stamp' },
        { path: '/enterprise/export', title: '出海数据包', titleEn: 'Export Package', icon: 'Download' }
      ]
    },
    {
      path: '#supply', title: '供应链与物流', titleEn: 'Supply Chain & Logistics', icon: 'Connection',
      children: [
        { path: '/enterprise/supply', title: '供应链协同', titleEn: 'Supply Chain', icon: 'Connection' },
        { path: '/enterprise/scope3', title: 'Scope 3 分摊', titleEn: 'Scope 3 Allocation', icon: 'PieChart' },
        { path: '/enterprise/logistics', title: '物流追踪', titleEn: 'Logistics', icon: 'Van' }
      ]
    },
    {
      path: '#finance', title: '金融与披露', titleEn: 'Finance & Disclosure', icon: 'Money',
      children: [
        { path: '/enterprise/finance', title: '绿色金融', titleEn: 'Green Finance', icon: 'Money' },
        { path: '/enterprise/esg', title: 'ESG 披露', titleEn: 'ESG Disclosure', icon: 'DataAnalysis' }
      ]
    },
    {
      path: '#tools', title: '智能与工具', titleEn: 'Tools', icon: 'ChatDotRound',
      children: [
        { path: '/enterprise/ai', title: 'AI 碳管家', titleEn: 'AI Assistant', icon: 'ChatDotRound' },
        { path: '/enterprise/standards', title: '标准与政策库', titleEn: 'Standards & Policy', icon: 'Reading' }
      ]
    }
  ],
  gov: [
    {
      path: '#gov-overview', title: '态势与监控', titleEn: 'Overview', icon: 'Monitor',
      children: [
        { path: '/gov/dashboard', title: '监管工作台', titleEn: 'Supervision', icon: 'Monitor' },
        { path: '/gov/big-screen', title: '态势感知大屏', titleEn: 'Big Screen', icon: 'DataBoard', fullscreen: true }
      ]
    },
    {
      path: '#gov-inspection', title: '核查与执法', titleEn: 'Inspection & Enforcement', icon: 'Position',
      children: [
        { path: '/gov/review', title: '智能初审台', titleEn: 'Smart Review', icon: 'Warning' },
        { path: '/gov/dispatch', title: '核查派单', titleEn: 'Inspection Dispatch', icon: 'Position' },
        { path: '/gov/verification', title: '核查工作台', titleEn: 'Verification Workbench', icon: 'DocumentChecked' },
        { path: '/gov/seal', title: '意见书回传', titleEn: 'Opinion Letter', icon: 'Stamp' }
      ]
    },
    {
      path: '#gov-admin', title: '注册与工具', titleEn: 'Administration & Tools', icon: 'Collection',
      children: [
        { path: '/gov/passport', title: '护照初审', titleEn: 'Passport Review', icon: 'Stamp' },
        { path: '/gov/register', title: '注册审批', titleEn: 'Registration Review', icon: 'UserFilled' },
        { path: '/gov/factors', title: '因子库管理', titleEn: 'Factor Library', icon: 'Collection' },
        { path: '/gov/standards', title: '标准与政策库', titleEn: 'Standards & Policy', icon: 'Reading' }
      ]
    }
  ],
  agency: [
    {
      path: '#agency-business', title: '核查业务', titleEn: 'Verification', icon: 'Box',
      children: [
        { path: '/agency/dashboard', title: '数据包接收', titleEn: 'Package Inbox', icon: 'Box' },
        { path: '/agency/review', title: '国际标准复核', titleEn: 'International Review', icon: 'Checked' },
        { path: '/agency/passport', title: '护照签发', titleEn: 'Passport Issuing', icon: 'Medal' }
      ]
    },
    {
      path: '#agency-tools', title: '工具', titleEn: 'Tools', icon: 'DataLine',
      children: [
        { path: '/agency/benchmark', title: '能效对标', titleEn: 'Energy Benchmark', icon: 'DataLine' }
      ]
    }
  ],
  national: [
    {
      path: '#nat-approval', title: '审批与注册', titleEn: 'Approval & Registration', icon: 'Medal',
      children: [
        { path: '/national/issuance', title: '终审与发证中心', titleEn: 'Final Review & Issuing', icon: 'Medal' },
        { path: '/national/register', title: '注册终审', titleEn: 'Registration Final Review', icon: 'UserFilled' }
      ]
    },
    {
      path: '#nat-monitor', title: '监测与预警', titleEn: 'Monitoring & Alerts', icon: 'Connection',
      children: [
        { path: '/national/monitor', title: '跨国互认监控', titleEn: 'Mutual Recognition', icon: 'Connection' },
        { path: '/national/forecast', title: '宏观预测驾驶舱', titleEn: 'Forecast Cockpit', icon: 'TrendCharts' },
        { path: '/national/tariff', title: '国际关税预警', titleEn: 'Carbon Tariff Alert', icon: 'Warning' },
        { path: '/national/blacklist', title: '黑名单通报系统', titleEn: 'Blacklist', icon: 'Lock' }
      ]
    },
    {
      path: '#nat-tools', title: '工具', titleEn: 'Tools', icon: 'Reading',
      children: [
        { path: '/national/standards', title: '标准与政策库', titleEn: 'Standards & Policy', icon: 'Reading' }
      ]
    }
  ],
  admin: [
    {
      path: '#adm-monitor', title: '系统监控', titleEn: 'Monitoring', icon: 'Odometer',
      children: [
        { path: '/admin/dashboard', title: '系统监控看板', titleEn: 'System Monitor', icon: 'Odometer' },
        { path: '/admin/monitor', title: '系统运行与接口监控', titleEn: 'Runtime & API Monitor', icon: 'Cpu' }
      ]
    },
    {
      path: '#adm-security', title: '权限与安全', titleEn: 'Access & Security', icon: 'Lock',
      children: [
        { path: '/admin/rbac', title: 'RBAC 权限控制中心', titleEn: 'RBAC Center', icon: 'Lock' },
        { path: '/admin/audit-center', title: '全链路操作审计与可信存证中心', titleEn: 'Audit & Evidence Center', icon: 'Document' },
        { path: '/admin/finance', title: '绿色金融审批', titleEn: 'Green Finance Review', icon: 'Medal' },
        { path: '/admin/api-key', title: '开放 API 管理', titleEn: 'Open API Keys', icon: 'Key' }
      ]
    },
    {
      path: '#adm-config', title: '基础配置', titleEn: 'Configuration', icon: 'Collection',
      children: [
        { path: '/admin/dict', title: '数据字典与基础配置', titleEn: 'Dictionary & Config', icon: 'Collection' }
      ]
    }
  ]
}

/** 按当前语言取菜单标题 */
export function menuTitle(m: MenuItem): string {
  return locale.value === 'zh' ? m.title : (m.titleEn || m.title)
}

export function findMenuTitle(role: RoleKey | undefined, path: string): string {
  for (const m of ROLE_MENUS[role ?? 'enterprise'] ?? []) {
    if (m.path === path) return menuTitle(m)
    for (const c of m.children ?? []) if (c.path === path) return menuTitle(c)
  }
  return ''
}

/** 不区分角色，按路径取当前语言的页面标题（路由 document.title 兜底用） */
export function anyMenuTitle(path: string): string {
  for (const list of Object.values(ROLE_MENUS)) {
    for (const m of list) {
      if (m.path === path) return menuTitle(m)
      for (const c of m.children ?? []) if (c.path === path) return menuTitle(c)
    }
  }
  return ''
}
