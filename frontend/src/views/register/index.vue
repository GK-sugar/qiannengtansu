<template>
  <div class="reg-page">
    <div class="reg-orb orb-a"></div>
    <div class="reg-orb orb-b"></div>

    <div class="reg-shell" role="main">
      <aside class="reg-aside">
        <div class="brand">
          <img src="@/assets/logo/logo-mark.svg" class="brand-logo" :alt="t('黔能碳溯', 'Qian-Neng Carbon Trace')" />
          <div>
            <div class="brand-name">{{ t('黔能碳溯', 'Qian-Neng Carbon Trace') }}</div>
            <div class="brand-sub">QNCT · {{ t('机构账号注册', 'Org Account Registration') }}</div>
          </div>
        </div>
        <h2>{{ t('企业 / 第三方核查机构', 'Enterprise / Third-Party Verifier') }}<br />{{ t('注册申请', 'Registration Application') }}</h2>
        <p class="aside-desc">{{ t('注册申请须经', 'Application requires ') }}<strong>{{ t('省级初审', 'provincial review') }}</strong>{{ t('后报', ' then ') }}<strong>{{ t('国家终审', 'national final review') }}</strong>{{ t('，终审通过后系统自动开通登录账号。', '. Login account is auto-created upon final approval.') }}</p>

        <ol class="flow-list">
          <li>
            <span class="flow-no">1</span>
            <div><b>{{ t('提交申请', 'Submit') }}</b><small>{{ t('填写机构资质与拟用登录账号', 'Fill in org qualification and desired account') }}</small></div>
          </li>
          <li>
            <span class="flow-no">2</span>
            <div><b>{{ t('省级初审', 'Provincial Review') }}</b><small>{{ t('省生态环境厅核验资质并报国家', 'Provincial Eco-Env verifies and forwards') }}</small></div>
          </li>
          <li>
            <span class="flow-no">3</span>
            <div><b>{{ t('国家终审', 'National Final Review') }}</b><small>{{ t('终审通过后自动创建机构与账号', 'Org & account auto-created after approval') }}</small></div>
          </li>
        </ol>

        <div class="aside-note">
          <el-icon><Lock /></el-icon>
          <span>{{ t('省级、国家级监管账号由平台统一开通，', 'Provincial / national regulator accounts are issued by platform, ') }}<b>{{ t('不开放注册', 'not open for registration') }}</b>。</span>
        </div>

        <a class="back-login" @click.prevent="router.push('/login')">
          <el-icon><Back /></el-icon> {{ t('返回登录', 'Back to Login') }}
        </a>
      </aside>

      <section class="reg-card">
        <el-tabs v-model="activeTab" class="reg-tabs">
          <el-tab-pane :label="t('注册申请', 'Register')" name="apply">
            <el-form label-position="top" class="reg-form" size="default">
              <el-form-item :label="t('申请类型', 'Application Type')">
                <el-radio-group v-model="form.orgType" class="type-group">
                  <el-radio-button value="ENTERPRISE">{{ t('企业', 'Enterprise') }}</el-radio-button>
                  <el-radio-button value="AGENCY">{{ t('第三方核查机构', 'Third-Party Verifier') }}</el-radio-button>
                </el-radio-group>
                <div class="field-tip">{{ t('监管端（省级 / 国家级）账号不在注册范围，由平台统一开通。', 'Regulator accounts (Provincial / National) are not included; issued by platform.') }}</div>
              </el-form-item>

              <div class="grid-2">
                <el-form-item :label="t('机构全称', 'Organization Full Name')" required>
                  <el-input v-model="form.orgName" maxlength="128" :placeholder="t('与营业执照一致', 'Same as business license')" />
                </el-form-item>
                <el-form-item :label="t('机构简称', 'Short Name')">
                  <el-input v-model="form.shortName" maxlength="64" :placeholder="t('选填', 'Optional')" />
                </el-form-item>
                <el-form-item :label="t('统一社会信用代码', 'Unified Social Credit Code')">
                  <el-input v-model="form.orgCode" maxlength="64" :placeholder="t('18 位统一社会信用代码', '18-digit unified credit code')" />
                </el-form-item>
                <el-form-item :label="t('法定代表人', 'Legal Person')">
                  <el-input v-model="form.legalPerson" maxlength="64" :placeholder="t('选填', 'Optional')" />
                </el-form-item>
                <el-form-item :label="t('联系人', 'Contact')" required>
                  <el-input v-model="form.contactName" maxlength="64" :placeholder="t('经办人姓名', 'Handler name')" />
                </el-form-item>
                <el-form-item :label="t('联系电话', 'Contact Phone')" required>
                  <el-input v-model="form.contactPhone" maxlength="11" :placeholder="t('用于查询审批进度', 'Used to query approval progress')" />
                </el-form-item>
                <el-form-item :label="t('联系邮箱', 'Email')">
                  <el-input v-model="form.email" maxlength="128" :placeholder="t('选填', 'Optional')" />
                </el-form-item>
                <el-form-item :label="t('行业分类', 'Industry')">
                  <el-input v-model="form.industryType" maxlength="64" :placeholder="t('如：新能源材料 / 第三方核查', 'e.g. New energy materials / Third-party verification')" />
                </el-form-item>
                <el-form-item :label="t('所在地区', 'Region')">
                  <div class="region-row">
                    <el-input v-model="form.province" :placeholder="t('省', 'Province')" />
                    <el-input v-model="form.city" :placeholder="t('市 / 州', 'City / Prefecture')" />
                    <el-input v-model="form.district" :placeholder="t('区 / 县', 'District / County')" />
                  </div>
                </el-form-item>
                <el-form-item :label="t('详细地址', 'Address')">
                  <el-input v-model="form.address" maxlength="255" :placeholder="t('注册地址 / 办公地址', 'Registered / office address')" />
                </el-form-item>
              </div>

              <el-form-item :label="t('资质附件', 'Qualification Attachment')">
                <div class="license-row">
                  <el-upload
                    :show-file-list="false"
                    :http-request="uploadLicense"
                    accept=".pdf,.jpg,.jpeg,.png"
                  >
                    <el-button :loading="uploading" :icon="Upload">{{ t('上传营业执照 / 核查资质', 'Upload Business License / Verifier Qualification') }}</el-button>
                  </el-upload>
                  <span v-if="licenseName" class="license-name">
                    <el-icon><Document /></el-icon>{{ licenseName }}
                    <el-link type="danger" :underline="false" @click="clearLicense">{{ t('移除', 'Remove') }}</el-link>
                  </span>
                  <span v-else class="field-tip">{{ t('PDF / JPG / PNG，不超过 10MB，可稍后补充', 'PDF / JPG / PNG, max 10MB, can be added later') }}</span>
                </div>
              </el-form-item>

              <el-divider content-position="left"><span class="divider-text">{{ t('登录账号', 'Login Account') }}</span></el-divider>

              <div class="grid-2">
                <el-form-item :label="t('登录账号', 'Login Account')" required>
                  <el-input v-model="form.username" maxlength="32" :placeholder="t('字母开头，4-32 位字母/数字/下划线', 'Start with letter, 4-32 letters/digits/underscores')" />
                </el-form-item>
                <el-form-item :label="t('账号使用人', 'Account Holder')">
                  <el-input v-model="form.realName" maxlength="64" :placeholder="t('默认同联系人', 'Same as contact by default')" />
                </el-form-item>
                <el-form-item :label="t('设置密码', 'Set Password')" required>
                  <el-input v-model="form.password" type="password" show-password maxlength="32" :placeholder="t('8-32 位', '8-32 characters')" />
                </el-form-item>
                <el-form-item :label="t('确认密码', 'Confirm Password')" required>
                  <el-input v-model="form.confirmPassword" type="password" show-password maxlength="32" :placeholder="t('再次输入密码', 'Re-enter password')" />
                </el-form-item>
              </div>

              <el-checkbox v-model="agreed" class="agree">
                {{ t('我确认所填信息真实有效，并同意平台按省级初审、国家终审流程处理本申请', 'I confirm the information is true and agree to the provincial review → national final review process') }}
              </el-checkbox>

              <el-button type="primary" class="submit-btn" :loading="submitting" @click="submitApply">
                {{ t('提交注册申请', 'Submit Registration') }}
              </el-button>
              <div class="switch-tip">
                {{ t('已提交？', 'Already submitted?') }}<el-link type="primary" :underline="false" @click="activeTab = 'query'">{{ t('查询审批进度', 'Check Progress') }}</el-link>
              </div>
            </el-form>
          </el-tab-pane>

          <el-tab-pane :label="t('进度查询', 'Check Progress')" name="query">
            <div class="query-head">
              <p>{{ t('输入受理编号与注册时预留的联系电话，查询省级初审、国家终审进度。', 'Enter application No. and contact phone to check provincial review and national final review progress.') }}</p>
              <div class="query-row">
                <el-input v-model="query.applyNo" :placeholder="t('受理编号，如 REG-20261128-009001', 'Application No., e.g. REG-20261128-009001')" clearable />
                <el-input v-model="query.phone" :placeholder="t('预留手机号', 'Reserved phone')" maxlength="11" clearable />
                <el-button type="primary" :loading="querying" @click="doQuery">{{ t('查询', 'Query') }}</el-button>
              </div>
            </div>

            <div v-if="queryResult" class="query-result">
              <div class="qr-head">
                <div>
                  <div class="qr-no">{{ queryResult.applyNo }}</div>
                  <div class="qr-org">{{ queryResult.orgName }}</div>
                </div>
                <el-tag :type="$tag('REGISTER_STATUS', queryResult.status)" effect="dark" round>
                  {{ queryResult.statusText || $dict('REGISTER_STATUS', queryResult.status) }}
                </el-tag>
              </div>

              <el-steps :active="stepActive(queryResult.status)" align-center finish-status="success" class="qr-steps">
                <el-step :title="t('提交申请', 'Submitted')" :description="fmt(queryResult.createTime)" />
                <el-step :title="t('省级初审', 'Provincial Review')" :description="fmt(queryResult.provinceTime) || t('待处理', 'Pending')" />
                <el-step :title="t('国家终审', 'National Final')" :description="fmt(queryResult.nationalTime) || t('待处理', 'Pending')" />
                <el-step :title="t('开通账号', 'Account Opened')" :description="queryResult.status === 'APPROVED' ? t('已开通', 'Opened') : t('未开通', 'Not opened')" />
              </el-steps>

              <div class="opinion-list">
                <div v-if="queryResult.provinceOpinion" class="opinion-item">
                  <span class="op-label">{{ t('省级意见', 'Provincial Opinion') }}</span>
                  <span>{{ queryResult.provinceOpinion }}</span>
                  <span class="op-meta">{{ queryResult.provinceByName }} · {{ fmt(queryResult.provinceTime) }}</span>
                </div>
                <div v-if="queryResult.nationalOpinion" class="opinion-item">
                  <span class="op-label">{{ t('国家意见', 'National Opinion') }}</span>
                  <span>{{ queryResult.nationalOpinion }}</span>
                  <span class="op-meta">{{ queryResult.nationalByName }} · {{ fmt(queryResult.nationalTime) }}</span>
                </div>
                <el-empty v-if="!queryResult.provinceOpinion" :description="t('暂无审批意见，请耐心等待省级初审', 'No opinion yet, please wait for provincial review')" :image-size="64" />
              </div>

              <el-alert
                v-if="queryResult.status === 'APPROVED'"
                type="success"
                :closable="false"
                show-icon
                :title="`${t('账号', 'Account')} ${queryResult.username} ${t('已开通，请使用申请时设置的密码登录', ' is opened, please login with the password you set')}`"
              />
              <el-alert
                v-else-if="queryResult.status === 'REJECTED'"
                type="error"
                :closable="false"
                show-icon
                :title="t('申请已被驳回，请根据审批意见修改材料后重新提交', 'Application rejected, please revise materials and resubmit')"
              />
              <el-button
                v-if="queryResult.status === 'REJECTED'"
                class="reapply-btn"
                type="primary"
                plain
                @click="reapply"
              >
                {{ t('修改后重新申请', 'Revise and reapply') }}
              </el-button>
            </div>

            <el-empty v-else :description="t('尚未查询', 'Not yet queried')" :image-size="90" />
          </el-tab-pane>
        </el-tabs>
      </section>
    </div>
  </div>
</template>

<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Back, Document, Lock, Upload } from '@element-plus/icons-vue'
import request from '@/utils/request'
import { t } from '@/utils/i18n'

const router = useRouter()
const activeTab = ref<'apply' | 'query'>('apply')

const form = reactive({
  orgType: 'ENTERPRISE',
  orgName: '',
  shortName: '',
  orgCode: '',
  legalPerson: '',
  contactName: '',
  contactPhone: '',
  email: '',
  province: '贵州省',
  city: '贵阳市',
  district: '',
  address: '',
  industryType: '',
  industryCode: '',
  licenseFileId: null as number | null,
  licenseToken: null as number | null,
  username: '',
  password: '',
  confirmPassword: '',
  realName: ''
})
const agreed = ref(false)
const submitting = ref(false)
const uploading = ref(false)
const licenseName = ref('')

const query = reactive({ applyNo: '', phone: '' })
const querying = ref(false)
const queryResult = ref<any>(null)

function stepActive(s: string) {
  if (s === 'APPROVED') return 4
  if (s === 'PENDING_NATIONAL') return 2
  if (s === 'REJECTED') return 1
  return 1
}
function fmt(t?: string) {
  if (!t) return ''
  return String(t).replace('T', ' ').slice(0, 16)
}

async function uploadLicense(options: any) {
  const file: File = options.file
  if (!/\.(pdf|jpe?g|png)$/i.test(file.name)) {
    ElMessage.warning(t('仅支持 PDF、JPG、PNG 格式', 'Only PDF, JPG, PNG supported'))
    return
  }
  if (file.size > 10 * 1024 * 1024) {
    ElMessage.warning(t('资质文件不能超过 10MB', 'File size cannot exceed 10MB'))
    return
  }
  uploading.value = true
  try {
    const fd = new FormData()
    fd.append('file', file)
    const r: any = await request.post('/v1/auth/register/license', fd)
    form.licenseFileId = r?.data?.fileId ?? null
    form.licenseToken = r?.data?.uploadToken ?? null
    licenseName.value = r?.data?.name || file.name
    ElMessage.success(t('资质文件已上传', 'Qualification uploaded'))
  } catch {
    /* 拦截器已提示 */
  } finally {
    uploading.value = false
  }
}
function clearLicense() {
  form.licenseFileId = null
  form.licenseToken = null
  licenseName.value = ''
}

function validate() {
  if (!form.orgName.trim()) return t('请填写机构全称', 'Please enter org full name')
  if (!form.contactName.trim()) return t('请填写联系人', 'Please enter contact')
  if (!/^1[3-9]\d{9}$/.test(form.contactPhone.trim())) return t('联系电话格式不正确', 'Invalid phone format')
  if (!form.province.trim()) return t('请填写省', 'Please enter province')
  if (!form.city.trim()) return t('请填写市/州', 'Please enter city/prefecture')
  if (!/^[A-Za-z][A-Za-z0-9_]{3,31}$/.test(form.username.trim())) return t('登录账号需以字母开头，4-32 位字母、数字或下划线', 'Account must start with letter, 4-32 letters/digits/underscores')
  if (form.password.length < 8) return t('密码至少 8 位', 'Password must be at least 8 chars')
  if (form.password !== form.confirmPassword) return t('两次输入的密码不一致', 'Passwords do not match')
  if (!agreed.value) return t('请先勾选信息真实性确认', 'Please confirm information is true')
  return ''
}

async function submitApply() {
  const err = validate()
  if (err) {
    ElMessage.warning(err)
    return
  }
  submitting.value = true
  try {
    const r: any = await request.post('/v1/auth/register/apply', {
      orgType: form.orgType,
      orgName: form.orgName.trim(),
      shortName: form.shortName.trim(),
      orgCode: form.orgCode.trim(),
      legalPerson: form.legalPerson.trim(),
      contactName: form.contactName.trim(),
      contactPhone: form.contactPhone.trim(),
      email: form.email.trim(),
      province: form.province.trim(),
      city: form.city.trim(),
      district: form.district.trim(),
      address: form.address.trim(),
      industryType: form.industryType.trim(),
      industryCode: form.industryCode.trim(),
      licenseFileId: form.licenseFileId,
      licenseToken: form.licenseToken,
      username: form.username.trim(),
      password: form.password,
      realName: form.realName.trim()
    })
    const d = r?.data || {}
    await ElMessageBox.alert(
      `<div style="line-height:1.9">
        <div>${t('受理编号：', 'Application No.: ')}<b style="font-size:16px;color:#00a67e">${d.applyNo || ''}</b></div>
        <div>${t('当前状态：待省级初审（省生态环境厅）', 'Status: Awaiting provincial review (Provincial Eco-Env Dept)')}</div>
        <div>${t('请妥善保存受理编号，并凭编号 + 预留手机号查询进度。', 'Please save the No. and query with it + reserved phone.')}</div>
        <div style="color:#8a94a6;font-size:12px;margin-top:6px">${t('存证区块 #', 'Evidence block #')}${d.blockSeq ?? '-'} · ${String(d.chainHash || '').slice(0, 16)}…</div>
      </div>`,
      t('注册申请已提交', 'Application Submitted'),
      { dangerouslyUseHTMLString: true, confirmButtonText: t('我已保存，查询进度', 'Saved, check progress') }
    ).catch(() => {})
    query.applyNo = d.applyNo || ''
    query.phone = form.contactPhone.trim()
    activeTab.value = 'query'
    queryResult.value = null
    resetForm()
  } catch {
    /* 拦截器已提示 */
  } finally {
    submitting.value = false
  }
}

function resetForm() {
  Object.assign(form, {
    orgName: '', shortName: '', orgCode: '', legalPerson: '', contactName: '', contactPhone: '',
    email: '', district: '', address: '', industryType: '', industryCode: '', licenseFileId: null, licenseToken: null,
    username: '', password: '', confirmPassword: '', realName: ''
  })
  licenseName.value = ''
  agreed.value = false
}

/** 驳回后重新申请：带回原申请信息，但密码与资质附件需重新填写/上传。 */
function reapply() {
  const q = queryResult.value || {}
  Object.assign(form, {
    orgType: q.orgType || form.orgType,
    orgName: q.orgName || '',
    shortName: q.shortName || '',
    orgCode: q.orgCode || '',
    legalPerson: q.legalPerson || '',
    contactName: q.contactName || '',
    contactPhone: q.contactPhone || query.phone,
    email: q.email || '',
    province: q.province || '贵州省',
    city: q.city || '贵阳市',
    district: q.district || '',
    address: q.address || '',
    industryType: q.industryType || '',
    industryCode: q.industryCode || '',
    username: q.username || '',
    password: '',
    confirmPassword: '',
    realName: q.realName || q.contactName || '',
    licenseFileId: null,
    licenseToken: null
  })
  licenseName.value = ''
  agreed.value = false
  activeTab.value = 'apply'
  ElMessage.info(t('已带入原申请信息，请修改后重新提交并设置新密码', 'Previous info loaded; revise and submit with a new password'))
}

async function doQuery() {
  if (!query.applyNo.trim() || !query.phone.trim()) {
    ElMessage.warning(t('请填写受理编号与预留手机号', 'Please enter application No. and reserved phone'))
    return
  }
  querying.value = true
  try {
    const r: any = await request.get('/v1/auth/register/query', {
      params: { applyNo: query.applyNo.trim(), phone: query.phone.trim() }
    })
    queryResult.value = r?.data || null
  } catch {
    queryResult.value = null
  } finally {
    querying.value = false
  }
}
</script>

<style scoped lang="scss">
.reg-page {
  position: relative;
  min-height: 100vh;
  padding: 48px 24px 60px;
  overflow: hidden;
  background:
    radial-gradient(1100px 620px at 88% -12%, rgba(0, 120, 180, 0.30), transparent 60%),
    radial-gradient(900px 560px at -8% 108%, rgba(0, 150, 110, 0.22), transparent 55%),
    linear-gradient(160deg, #030a14 0%, #061423 48%, #040b17 100%);
  color: #e6eef8;
}
.reg-orb {
  position: absolute;
  border-radius: 50%;
  filter: blur(90px);
  opacity: 0.45;
  pointer-events: none;
}
.orb-a { width: 46vw; height: 40vh; left: -10vw; top: -10vh; background: rgba(0, 190, 150, 0.5); }
.orb-b { width: 42vw; height: 38vh; right: -12vw; bottom: -14vh; background: rgba(0, 140, 255, 0.4); }

.reg-shell {
  position: relative;
  z-index: 1;
  width: min(1180px, 96vw);
  margin: 0 auto;
  display: grid;
  grid-template-columns: 340px 1fr;
  gap: 28px;
  align-items: start;
}

.reg-aside {
  position: sticky;
  top: 48px;
  padding: 28px 26px;
  border-radius: 18px;
  background: rgba(9, 22, 40, 0.55);
  border: 1px solid rgba(120, 180, 255, 0.14);
  backdrop-filter: blur(14px);
}
.brand { display: flex; align-items: center; gap: 12px; margin-bottom: 26px; }
.brand-logo { width: 44px; height: 44px; filter: drop-shadow(0 0 12px rgba(0, 209, 255, 0.5)); }
.brand-name { font-size: 18px; font-weight: 700; letter-spacing: 2px; }
.brand-sub { font-size: 11px; color: #6f8aab; letter-spacing: 1px; margin-top: 3px; }
.reg-aside h2 { font-size: 22px; line-height: 1.5; margin: 0 0 12px; }
.aside-desc { font-size: 13px; line-height: 1.8; color: #93a9c4; margin: 0 0 22px;
  strong { color: #5ee0b8; font-weight: 600; } }
.flow-list { list-style: none; padding: 0; margin: 0 0 22px;
  li { display: flex; gap: 12px; padding: 10px 0; align-items: flex-start; }
  b { display: block; font-size: 13.5px; color: #dfeaf7; margin-bottom: 3px; }
  small { font-size: 11.5px; color: #6f8aab; line-height: 1.5; }
}
.flow-no {
  flex: none; width: 24px; height: 24px; border-radius: 50%;
  display: grid; place-items: center; font-size: 12px; font-weight: 700;
  color: #04291f; background: linear-gradient(135deg, #4ce6b8, #00b581);
}
.aside-note {
  display: flex; gap: 8px; align-items: flex-start;
  padding: 12px 14px; border-radius: 10px; font-size: 12px; line-height: 1.7;
  color: #ffd9a8; background: rgba(255, 170, 60, 0.10); border: 1px solid rgba(255, 170, 60, 0.28);
  b { color: #ffb84d; }
}
.back-login {
  display: inline-flex; align-items: center; gap: 5px; margin-top: 20px;
  font-size: 12.5px; color: #6bb7e8; cursor: pointer;
}

.reg-card {
  padding: 10px 30px 30px;
  border-radius: 18px;
  background: rgba(255, 255, 255, 0.97);
  box-shadow: 0 30px 80px rgba(0, 0, 0, 0.45);
  color: #1f2d3d;
}
.reg-tabs :deep(.el-tabs__item) { font-size: 15px; }
.reg-form { padding-top: 8px; }
.grid-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 0 18px; }
.type-group { margin-bottom: 4px; }
.field-tip { font-size: 12px; color: #8a94a6; line-height: 1.6; margin-top: 4px; }
.region-row { display: grid; grid-template-columns: 1fr 1fr 1fr; gap: 8px; width: 100%; }
.license-row { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.license-name { display: inline-flex; align-items: center; gap: 6px; font-size: 12.5px; color: #0d7a5f; }
.divider-text { font-size: 13px; color: #0d7a5f; font-weight: 600; }
.agree { margin: 4px 0 16px; font-size: 13px; }
.submit-btn { width: 100%; height: 44px; font-size: 15px; letter-spacing: 2px;
  background: linear-gradient(120deg, #00b581, #00c9a7 55%, #00d1ff); border: none; }
.switch-tip { text-align: center; margin-top: 12px; font-size: 12.5px; color: #8a94a6; }

.query-head p { font-size: 13px; color: #5b6b80; margin: 4px 0 14px; line-height: 1.7; }
.query-row { display: grid; grid-template-columns: 1.3fr 1fr auto; gap: 10px; margin-bottom: 18px; }
.query-result { border: 1px solid #e5ecf4; border-radius: 12px; padding: 18px; background: #f8fbfe; }
.qr-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; }
.qr-no { font-size: 13px; color: #00a67e; font-weight: 700; letter-spacing: 0.5px; }
.qr-org { font-size: 16px; font-weight: 700; margin-top: 4px; }
.qr-steps { margin: 20px 0 14px; }
.reapply-btn { margin-top: 12px; }
.opinion-list { margin-bottom: 12px; }
.opinion-item {
  display: flex; flex-wrap: wrap; gap: 8px; align-items: baseline;
  padding: 10px 12px; border-radius: 8px; background: #fff; border: 1px solid #e8eef6;
  font-size: 13px; color: #37475a; margin-bottom: 8px;
}
.op-label { font-weight: 600; color: #0d7a5f; }
.op-meta { margin-left: auto; font-size: 11.5px; color: #93a0b3; }

@media (max-width: 980px) {
  .reg-shell { grid-template-columns: 1fr; }
  .reg-aside { position: static; }
  .grid-2 { grid-template-columns: 1fr; }
  .query-row { grid-template-columns: 1fr; }
}
:deep(.el-radio-button) {
  --el-radio-button-checked-bg-color: #007a55;
  --el-radio-button-checked-border-color: #007a55;
  --el-radio-button-checked-text-color: #fff;
}
:deep(.el-radio-button__original-radio:checked + .el-radio-button__inner) {
  background: #007a55;
  border-color: #007a55;
  color: #fff;
  box-shadow: -1px 0 0 0 #007a55;
}
</style>
