<template>
  <div class="reg-page">
    <div class="reg-orb orb-a"></div>
    <div class="reg-orb orb-b"></div>

    <div class="reg-shell">
      <aside class="reg-aside">
        <div class="brand">
          <img src="@/assets/logo/logo-mark.svg" class="brand-logo" alt="黔能碳溯" />
          <div>
            <div class="brand-name">黔能碳溯</div>
            <div class="brand-sub">QNCT · 机构账号注册</div>
          </div>
        </div>
        <h2>企业 / 第三方核查机构<br />注册申请</h2>
        <p class="aside-desc">注册申请须经<strong>省级初审</strong>后报<strong>国家终审</strong>，终审通过后系统自动开通登录账号。</p>

        <ol class="flow-list">
          <li>
            <span class="flow-no">1</span>
            <div><b>提交申请</b><small>填写机构资质与拟用登录账号</small></div>
          </li>
          <li>
            <span class="flow-no">2</span>
            <div><b>省级初审</b><small>省生态环境厅核验资质并报国家</small></div>
          </li>
          <li>
            <span class="flow-no">3</span>
            <div><b>国家终审</b><small>终审通过后自动创建机构与账号</small></div>
          </li>
        </ol>

        <div class="aside-note">
          <el-icon><Lock /></el-icon>
          <span>省级、国家级监管账号由平台统一开通，<b>不开放注册</b>。</span>
        </div>

        <a class="back-login" @click.prevent="router.push('/login')">
          <el-icon><Back /></el-icon> 返回登录
        </a>
      </aside>

      <section class="reg-card">
        <el-tabs v-model="activeTab" class="reg-tabs">
          <el-tab-pane label="注册申请" name="apply">
            <el-form label-position="top" class="reg-form" size="default">
              <el-form-item label="申请类型">
                <el-radio-group v-model="form.orgType" class="type-group">
                  <el-radio-button value="ENTERPRISE">企业</el-radio-button>
                  <el-radio-button value="AGENCY">第三方核查机构</el-radio-button>
                </el-radio-group>
                <div class="field-tip">监管端（省级 / 国家级）账号不在注册范围，由平台统一开通。</div>
              </el-form-item>

              <div class="grid-2">
                <el-form-item label="机构全称" required>
                  <el-input v-model="form.orgName" maxlength="128" placeholder="与营业执照一致" />
                </el-form-item>
                <el-form-item label="机构简称">
                  <el-input v-model="form.shortName" maxlength="64" placeholder="选填" />
                </el-form-item>
                <el-form-item label="统一社会信用代码">
                  <el-input v-model="form.orgCode" maxlength="64" placeholder="18 位统一社会信用代码" />
                </el-form-item>
                <el-form-item label="法定代表人">
                  <el-input v-model="form.legalPerson" maxlength="64" placeholder="选填" />
                </el-form-item>
                <el-form-item label="联系人" required>
                  <el-input v-model="form.contactName" maxlength="64" placeholder="经办人姓名" />
                </el-form-item>
                <el-form-item label="联系电话" required>
                  <el-input v-model="form.contactPhone" maxlength="11" placeholder="用于查询审批进度" />
                </el-form-item>
                <el-form-item label="联系邮箱">
                  <el-input v-model="form.email" maxlength="128" placeholder="选填" />
                </el-form-item>
                <el-form-item label="行业分类">
                  <el-input v-model="form.industryType" maxlength="64" placeholder="如：新能源材料 / 第三方核查" />
                </el-form-item>
                <el-form-item label="所在地区">
                  <div class="region-row">
                    <el-input v-model="form.province" placeholder="省" />
                    <el-input v-model="form.city" placeholder="市 / 州" />
                    <el-input v-model="form.district" placeholder="区 / 县" />
                  </div>
                </el-form-item>
                <el-form-item label="详细地址">
                  <el-input v-model="form.address" maxlength="255" placeholder="注册地址 / 办公地址" />
                </el-form-item>
              </div>

              <el-form-item label="资质附件">
                <div class="license-row">
                  <el-upload
                    :show-file-list="false"
                    :http-request="uploadLicense"
                    accept=".pdf,.jpg,.jpeg,.png"
                  >
                    <el-button :loading="uploading" :icon="Upload">上传营业执照 / 核查资质</el-button>
                  </el-upload>
                  <span v-if="licenseName" class="license-name">
                    <el-icon><Document /></el-icon>{{ licenseName }}
                    <el-link type="danger" :underline="false" @click="clearLicense">移除</el-link>
                  </span>
                  <span v-else class="field-tip">PDF / JPG / PNG，不超过 10MB，可稍后补充</span>
                </div>
              </el-form-item>

              <el-divider content-position="left"><span class="divider-text">登录账号</span></el-divider>

              <div class="grid-2">
                <el-form-item label="登录账号" required>
                  <el-input v-model="form.username" maxlength="32" placeholder="字母开头，4-32 位字母/数字/下划线" />
                </el-form-item>
                <el-form-item label="账号使用人">
                  <el-input v-model="form.realName" maxlength="64" placeholder="默认同联系人" />
                </el-form-item>
                <el-form-item label="设置密码" required>
                  <el-input v-model="form.password" type="password" show-password maxlength="32" placeholder="8-32 位" />
                </el-form-item>
                <el-form-item label="确认密码" required>
                  <el-input v-model="form.confirmPassword" type="password" show-password maxlength="32" placeholder="再次输入密码" />
                </el-form-item>
              </div>

              <el-checkbox v-model="agreed" class="agree">
                我确认所填信息真实有效，并同意平台按省级初审、国家终审流程处理本申请
              </el-checkbox>

              <el-button type="primary" class="submit-btn" :loading="submitting" @click="submitApply">
                提交注册申请
              </el-button>
              <div class="switch-tip">
                已提交？<el-link type="primary" :underline="false" @click="activeTab = 'query'">查询审批进度</el-link>
              </div>
            </el-form>
          </el-tab-pane>

          <el-tab-pane label="进度查询" name="query">
            <div class="query-head">
              <p>输入受理编号与注册时预留的联系电话，查询省级初审、国家终审进度。</p>
              <div class="query-row">
                <el-input v-model="query.applyNo" placeholder="受理编号，如 REG-20261128-009001" clearable />
                <el-input v-model="query.phone" placeholder="预留手机号" maxlength="11" clearable />
                <el-button type="primary" :loading="querying" @click="doQuery">查询</el-button>
              </div>
            </div>

            <div v-if="queryResult" class="query-result">
              <div class="qr-head">
                <div>
                  <div class="qr-no">{{ queryResult.applyNo }}</div>
                  <div class="qr-org">{{ queryResult.orgName }}</div>
                </div>
                <el-tag :type="statusType(queryResult.status)" effect="dark" round>
                  {{ queryResult.statusText || statusText(queryResult.status) }}
                </el-tag>
              </div>

              <el-steps :active="stepActive(queryResult.status)" align-center finish-status="success" class="qr-steps">
                <el-step title="提交申请" :description="fmt(queryResult.createTime)" />
                <el-step title="省级初审" :description="fmt(queryResult.provinceTime) || '待处理'" />
                <el-step title="国家终审" :description="fmt(queryResult.nationalTime) || '待处理'" />
                <el-step title="开通账号" :description="queryResult.status === 'APPROVED' ? '已开通' : '未开通'" />
              </el-steps>

              <div class="opinion-list">
                <div v-if="queryResult.provinceOpinion" class="opinion-item">
                  <span class="op-label">省级意见</span>
                  <span>{{ queryResult.provinceOpinion }}</span>
                  <span class="op-meta">{{ queryResult.provinceByName }} · {{ fmt(queryResult.provinceTime) }}</span>
                </div>
                <div v-if="queryResult.nationalOpinion" class="opinion-item">
                  <span class="op-label">国家意见</span>
                  <span>{{ queryResult.nationalOpinion }}</span>
                  <span class="op-meta">{{ queryResult.nationalByName }} · {{ fmt(queryResult.nationalTime) }}</span>
                </div>
                <el-empty v-if="!queryResult.provinceOpinion" description="暂无审批意见，请耐心等待省级初审" :image-size="64" />
              </div>

              <el-alert
                v-if="queryResult.status === 'APPROVED'"
                type="success"
                :closable="false"
                show-icon
                :title="`账号 ${queryResult.username} 已开通，请使用申请时设置的密码登录`"
              />
              <el-alert
                v-else-if="queryResult.status === 'REJECTED'"
                type="error"
                :closable="false"
                show-icon
                title="申请已被驳回，请根据审批意见修改材料后重新提交"
              />
            </div>

            <el-empty v-else description="尚未查询" :image-size="90" />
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

const statusMap: Record<string, string> = {
  PENDING_PROVINCE: '待省级初审',
  PENDING_NATIONAL: '待国家终审',
  APPROVED: '已通过',
  REJECTED: '已驳回'
}
function statusText(s: string) {
  return statusMap[s] || s
}
function statusType(s: string) {
  if (s === 'APPROVED') return 'success'
  if (s === 'REJECTED') return 'danger'
  if (s === 'PENDING_NATIONAL') return 'primary'
  return 'warning'
}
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
    ElMessage.warning('仅支持 PDF、JPG、PNG 格式')
    return
  }
  if (file.size > 10 * 1024 * 1024) {
    ElMessage.warning('资质文件不能超过 10MB')
    return
  }
  uploading.value = true
  try {
    const fd = new FormData()
    fd.append('file', file)
    const r: any = await request.post('/v1/auth/register/license', fd)
    form.licenseFileId = r?.data?.fileId ?? null
    licenseName.value = r?.data?.name || file.name
    ElMessage.success('资质文件已上传')
  } catch {
    /* 拦截器已提示 */
  } finally {
    uploading.value = false
  }
}
function clearLicense() {
  form.licenseFileId = null
  licenseName.value = ''
}

function validate() {
  if (!form.orgName.trim()) return '请填写机构全称'
  if (!form.contactName.trim()) return '请填写联系人'
  if (!/^1[3-9]\d{9}$/.test(form.contactPhone.trim())) return '联系电话格式不正确'
  if (!/^[A-Za-z][A-Za-z0-9_]{3,31}$/.test(form.username.trim())) return '登录账号需以字母开头，4-32 位字母、数字或下划线'
  if (form.password.length < 8) return '密码至少 8 位'
  if (form.password !== form.confirmPassword) return '两次输入的密码不一致'
  if (!agreed.value) return '请先勾选信息真实性确认'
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
      username: form.username.trim(),
      password: form.password,
      realName: form.realName.trim()
    })
    const d = r?.data || {}
    await ElMessageBox.alert(
      `<div style="line-height:1.9">
        <div>受理编号：<b style="font-size:16px;color:#00a67e">${d.applyNo || ''}</b></div>
        <div>当前状态：待省级初审（省生态环境厅）</div>
        <div>请妥善保存受理编号，并凭编号 + 预留手机号查询进度。</div>
        <div style="color:#8a94a6;font-size:12px;margin-top:6px">存证区块 #${d.blockSeq ?? '-'} · ${String(d.chainHash || '').slice(0, 16)}…</div>
      </div>`,
      '注册申请已提交',
      { dangerouslyUseHTMLString: true, confirmButtonText: '我已保存，查询进度' }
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
    email: '', district: '', address: '', industryType: '', industryCode: '', licenseFileId: null,
    username: '', password: '', confirmPassword: '', realName: ''
  })
  licenseName.value = ''
  agreed.value = false
}

async function doQuery() {
  if (!query.applyNo.trim() || !query.phone.trim()) {
    ElMessage.warning('请填写受理编号与预留手机号')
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
</style>
