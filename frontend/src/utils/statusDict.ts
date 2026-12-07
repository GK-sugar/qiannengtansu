/**
 * 黔能碳溯 · 前端枚举统一字典（2026-12-02）
 *
 * 解决问题：
 *   后端存英文枚举（PENDING/APPROVED/HIGH...），直接展示给用户不友好；
 *   各 Vue 页面各自写映射，容易漏、容易写错、改一个要改 N 处。
 *
 * 使用方式（任一）：
 *   1. <el-tag>{{ statusLabel(row.status) }}</el-tag>                 —— 传 code 自动识别组
 *   2. {{ dict('REGISTER_STATUS', row.status) }}                      —— 指定组（更稳妥）
 *   3. import { statusLabel, dict } from '@/utils/statusDict'
 *
 * 约束：
 *   - 枚举 code 与后端保持一致（不要改值，只加映射）
 *   - 新增枚举组/值时：改这里 + 通知后端加字典表 seed
 */

import { locale } from './i18n'
import request from './request'

type DictMap = Record<string, Record<string, string>>

/** 中文 label → 英文 label（覆盖 dict 中全部内置枚举；后端动态字典命中同义词时同样适用） */
const EN_LABELS: Record<string, string> = {
  待省级初审: 'Pending provincial review',
  待国家终审: 'Pending national review',
  已通过: 'Approved',
  已驳回: 'Rejected',
  草稿: 'Draft',
  省审中: 'Provincial review',
  复核中: 'Under review',
  终审中: 'Final review',
  已发证: 'Issued',
  已退回: 'Returned',
  已过期: 'Expired',
  已吊销: 'Revoked',
  待整改: 'Pending rectification',
  整改中: 'Rectifying',
  已完成: 'Completed',
  已关闭: 'Closed',
  高风险: 'High risk',
  中风险: 'Medium risk',
  低风险: 'Low risk',
  重大违规: 'Major violation',
  一般违规: 'General violation',
  轻微违规: 'Minor violation',
  核查通过: 'Passed',
  核查退回: 'Returned',
  待核查: 'Pending verification',
  已核准: 'Approved',
  待接收: 'Pending acceptance',
  进行中: 'In progress',
  已逾期: 'Overdue',
  已取消: 'Canceled',
  待审核: 'Pending review',
  生效中: 'Effective',
  合规: 'Compliant',
  过渡期预警: 'Transition warning',
  违规: 'Violation',
  待核: 'Pending',
  待签发: 'Pending issuance',
  已签发: 'Issued',
  有效: 'Active',
  已禁用: 'Disabled',
  启用: 'Enabled',
  禁用: 'Disabled',
  公路: 'Road',
  铁路: 'Rail',
  水运: 'Water',
  航空: 'Air',
  能源消耗: 'Energy',
  原辅材料: 'Materials',
  运输: 'Transport',
  工艺排放: 'Process',
  废弃物: 'Waste',
  'CBAM 碳边境调节': 'CBAM',
  '欧盟新电池法案': 'EU Battery Act',
  产品环境声明: 'EPD',
  通用出海合规包: 'General Export Package',
  产品碳足迹: 'Product Footprint',
  已排期: 'Scheduled',
  运输中: 'In transit',
  已签收: 'Delivered',
  省厅退回: 'Provincial rejected',
  机构退回: 'Agency rejected',
  已互认: 'Recognized',
  异常差异: 'Discrepancy',
  未声明: 'Not declared',
  已声明: 'Declared',
  已核验: 'Verified',
  已提交: 'Submitted',
  审批中: 'In approval',
  已受理: 'Accepted',
  护照签发: 'Passport',
  因子库: 'Factor Library',
  初审: 'Preliminary Review',
  登录: 'Login',
  核算: 'Accounting',
  数据字典: 'Data Dictionary',
  核查派单: 'Inspection Dispatch',
  核查工作台: 'Verification Desk',
  数据包: 'Data Package',
  碳账户: 'Carbon Account',
  国家级终审: 'National Issuance',
  CBAM证书: 'CBAM Certificate',
  黑名单: 'Blacklist',
  核查机构: 'Agency',
  注册: 'Registration',
  文件: 'File',
  其他: 'Other',
  审计: 'Audit'
}

function localize(zh: string): string {
  if (locale.value !== 'en') return zh
  return EN_LABELS[zh] ?? zh
}

/** ============== 各业务域字典 ============== */
export const dict: DictMap = {
  // 注册申请（sys_register_apply.status）
  REGISTER_STATUS: {
    PENDING_PROVINCE: '待省级初审',
    PENDING_NATIONAL: '待国家终审',
    APPROVED: '已通过',
    REJECTED: '已驳回',
  },
  // 护照申请状态（passport_application.status / carbon_passport.status）
  APPLY_STATUS: {
    DRAFT: '草稿',
    PENDING_GOV: '省审中',
    PENDING_AGENCY: '复核中',
    PENDING_NATIONAL: '终审中',
    ISSUED: '已发证',
    VALID: '已发证',
    RETURNED: '已退回',
    REJECTED: '已驳回',
    GOV_REJECTED: '省厅退回',
    AGENCY_REJECTED: '机构退回',
    EXPIRED: '已过期',
    REVOKED: '已吊销',
  },
  // 整改任务状态（ent_rectify_issue.status）
  RECTIFY_STATUS: {
    PENDING: '待整改',
    RECTIFYING: '整改中',
    COMPLETED: '已完成',
    CLOSED: '已关闭',
  },
  // 风控等级（gov_anomaly_alert.risk_level / fin_credit_profile）
  RISK_LEVEL: {
    HIGH: '高风险',
    MEDIUM: '中风险',
    LOW: '低风险',
  },
  // 黑名单严重程度
  BLACKLIST_SEVERITY: {
    HIGH: '重大违规',
    MEDIUM: '一般违规',
    LOW: '轻微违规',
  },
  // 核查/审核结论（agency_review / nat_final_issue.conclusion / passport_application.conclusion）
  VERIFY_CONCLUSION: {
    PASSED: '核查通过',
    PASS: '通过',
    AUTO_PASS: '自动通过',
    ALERT: '有预警',
    REJECTED: '核查退回',
    REJECT: '核查退回',
    PENDING: '待核查',
    APPROVED: '已核准',
  },
  // 跨国互认扫码结果
  SCAN_RESULT: {
    VERIFIED: '已互认',
    DISCREPANCY: '异常差异',
  },
  // 审计模块码
  MODULE: {
    PASSPORT: '护照签发',
    FACTOR: '因子库',
    REVIEW: '初审',
    RBAC: 'RBAC',
    AUTH: '登录',
    REPORT: '核算',
    DICT: '数据字典',
    INSPECTION: '核查派单',
    VERIFICATION: '核查工作台',
    PACKAGE: '数据包',
    CARBON_ACCOUNT: '碳账户',
    NATIONAL_ISSUE: '国家级终审',
    CBAM_CERT: 'CBAM证书',
    BLACKLIST: '黑名单',
    AGENCY: '核查机构',
    REGISTER: '注册',
    RECTIFY: '整改',
    FILE: '文件',
    OTHER: '其他',
    AUDIT: '审计',
  },
  // 任务状态（gov_review_task / gov_inspection_task / sc_collab_task）
  TASK_STATUS: {
    PENDING: '待接收',
    DOING: '进行中',
    DONE: '已完成',
    OVERDUE: '已逾期',
    CANCELED: '已取消',
  },
  // 排放因子状态
  FACTOR_STATUS: {
    PENDING: '待审核',
    EFFECTIVE: '生效中',
    EXPIRED: '已过期',
  },
  // VAM 自愿减排状态
  VAM_STATUS: {
    COMPLIANT: '合规',
    WARNING: '过渡期预警',
    VIOLATION: '违规',
    PENDING: '待核',
  },
  // CBAM 应购证书状态
  CBAM_CERT_STATUS: {
    PENDING: '待签发',
    ISSUED: '已签发',
    REVOKED: '已吊销',
    EXPIRED: '已过期',
  },
  // 绿色金融授信申请（fin_credit_apply.status）
  FIN_APPLY_STATUS: {
    SUBMITTED: '已提交',
    APPROVING: '审批中',
    APPROVED: '已通过',
    REJECTED: '已驳回',
  },
  // CBAM 申报审核状态（ent_cbam_declaration.status）
  CBAM_DECL_STATUS: {
    DRAFT: '草稿',
    SUBMITTED: '已提交',
    ACCEPTED: '已受理',
    REJECTED: '已驳回',
  },
  // 产品 EPD 声明状态（ent_product_footprint.epd_status）
  EPD_STATUS: {
    NONE: '未声明',
    DECLARED: '已声明',
    VERIFIED: '已核验',
    REJECTED: '已驳回',
  },
  // API Key 状态
  API_KEY_STATUS: {
    ACTIVE: '有效',
    DISABLED: '已禁用',
    EXPIRED: '已过期',
  },
  // 企业/机构账号状态（sys_org.status / sys_user.status）
  ORG_STATUS: {
    ENABLED: '启用',
    DISABLED: '禁用',
    PENDING: '待审核',
  },
  // 运输方式
  TRANSPORT_MODE: {
    ROAD: '公路',
    RAIL: '铁路',
    SEA: '水运',
    AIR: '航空',
  },
  // 活动数据类型
  ACTIVITY_TYPE: {
    ENERGY: '能源消耗',
    MATERIAL: '原辅材料',
    TRANSPORT: '运输',
    PROCESS: '工艺排放',
    WASTE: '废弃物',
  },
  // 合规包类型
  PACKAGE_TYPE: {
    CBAM: 'CBAM 碳边境调节',
    EU_BATTERY: '欧盟新电池法案',
    EPD: '产品环境声明',
    GENERAL: '通用出海合规包',
  },
  // 护照申请类型
  APPLY_TYPE: {
    CBAM: 'CBAM 碳边境调节',
    EU_BATTERY: '欧盟新电池法案',
    CARBON_FOOTPRINT: '产品碳足迹',
  },
  // 运输单状态（ent_logistics_trip.status）
  LOGISTICS_STATUS: {
    PLANNED: '已排期',
    IN_TRANSIT: '运输中',
    DELIVERED: '已签收',
    COMPLETED: '已完成',
    CANCELED: '已取消',
  },
}

/**
 * 通用入口：指定字典组 + code → 返回中文 label；找不到回退到 code 本身
 *  @example dict('REGISTER_STATUS', 'PENDING_PROVINCE') → '待省级初审'
 */
export function dictLabel(group: string, code: unknown): string {
  if (code == null) return '—'
  const map = dict[group]
  if (!map) return String(code)
  return localize(map[String(code)] ?? String(code))
}

/**
 * 自动识别组：按可能匹配顺序扫描所有字典组，返回第一个命中的中文 label
 * 注意：存在"同一个 code 在多个组里含义不同"的情况（比如 PENDING 在 REGISTER_STATUS / VERIFY_CONCLUSION / FACTOR_STATUS 都有），
 *       所以这个函数只给**通用状态列**用，精确场景请传 group 参数
 */
export function autoLabel(code: unknown): string {
  if (code == null) return '—'
  const s = String(code)
  for (const key of Object.keys(dict)) {
    if (dict[key][s]) return localize(dict[key][s])
  }
  return s
}

let dictInflight: Promise<number> | null = null
let dictWarned = false

/**
 * 从后端 /api/v1/admin/dict/allItems 动态加载字典，覆盖硬编码的 dict 对象。
 * 必须走 @/utils/request 统一实例，才能携带 Authorization（后端已要求 authenticated）。
 * 失败时保留硬编码 dict 兜底，只告警一次，避免每页刷屏。
 * 用法：import { loadDictsFromBackend } from '@/utils/statusDict'; loadDictsFromBackend();
 */
export function loadDictsFromBackend(): Promise<number> {
  // 单飞：并发的启动/登录调用只发一次请求
  if (dictInflight) return dictInflight
  dictInflight = fetchAndMergeDicts().finally(() => {
    dictInflight = null
  })
  return dictInflight
}

async function fetchAndMergeDicts(): Promise<number> {
  try {
    const resp = await request.get('/v1/admin/dict/allItems') as unknown as {
      code?: number
      data?: Array<{ dictCode: string; itemLabel: string; itemValue: string }>
    }
    if (resp?.code === 0 && Array.isArray(resp.data)) {
      let merged = 0
      for (const row of resp.data) {
        if (!row.dictCode || !row.itemValue || !row.itemLabel) continue
        if (!dict[row.dictCode]) dict[row.dictCode] = {}
        dict[row.dictCode][row.itemValue] = row.itemLabel
        merged++
      }
      return merged
    }
    return 0
  } catch (e) {
    if (!dictWarned) {
      dictWarned = true
      console.warn('[statusDict] 动态字典加载失败，继续使用硬编码字典：', (e as Error)?.message || e)
    }
    return 0
  }
}

/**
 * el-tag type 映射（辅助）：根据状态 code 返回 el-tag 的 type 值
 */
export function statusTagType(group: string, code: unknown): 'success' | 'warning' | 'danger' | 'info' | 'primary' {
  const c = String(code)
  // 按"积极 → success / 警示 → warning / 严重 → danger / 中性 → info"分类
  const successCodes = new Set([
    'APPROVED', 'ISSUED', 'VALID', 'COMPLETED', 'CLOSED', 'DONE',
    'ENDED', 'DELIVERED', 'COMPLIANT', 'PASSED', 'EFFECTIVE', 'ACTIVE', 'ENABLED',
    'SUCCESS', 'PASS', 'AUTO_PASS', 'ACCEPTED',
  ])
  const warningCodes = new Set([
    'PENDING', 'PENDING_PROVINCE', 'PENDING_NATIONAL', 'PENDING_GOV', 'PENDING_AGENCY',
    'PASSED', 'DOING', 'WARNING', 'MEDIUM', 'RECTIFYING', 'PLANNED', 'IN_TRANSIT',
    'ALERT', 'SUBMITTED',
  ])
  const dangerCodes = new Set([
    'REJECTED', 'REVOKED', 'DISABLED', 'EXPIRED', 'VIOLATION', 'HIGH',
    'OVERDUE', 'CANCELED', 'BLACKLIST', 'FAIL', 'FAILED',
  ])
  if (successCodes.has(c)) return 'success'
  if (warningCodes.has(c)) return 'warning'
  if (dangerCodes.has(c)) return 'danger'
  return 'info'
}
