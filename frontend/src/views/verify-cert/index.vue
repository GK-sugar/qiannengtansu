<template>
  <div class="vc-page">
    <div class="vc-orb a"></div>
    <div class="vc-orb b"></div>

    <div class="vc-shell">
      <div class="vc-head">
        <img src="@/assets/logo/logo-mark.svg" class="vc-logo" alt="黔能碳溯" />
        <div>
          <div class="vc-brand">黔能碳溯 · CBAM 证书验真</div>
          <div class="vc-brand-sub">QNCT CERTIFICATE VERIFICATION</div>
        </div>
      </div>

      <p class="vc-desc">
        输入证书编号与证书上的 <b>6 位验真码</b>，系统将复算 SHA-256 并与签发时写入的 verify_hash 比对；
        验真通过同时可核对证书是否已在哈希链存证、是否被吊销。
      </p>

      <div class="vc-form">
        <el-input v-model="certNo" placeholder="证书编号，如 CBAM-2026-001001-000001" size="large" clearable @keyup.enter="verify" />
        <el-input v-model="code" placeholder="6 位验真码" size="large" maxlength="6" class="code-input" @keyup.enter="verify" />
        <el-button type="primary" size="large" :loading="loading" class="verify-btn" @click="verify">验 真</el-button>
      </div>

      <el-alert v-if="error" :title="error" type="error" show-icon :closable="false" class="vc-alert" />

      <div v-if="result" class="vc-result" :class="result.valid ? 'ok' : 'bad'">
        <div class="vr-title">
          <el-icon :size="20"><CircleCheckFilled v-if="result.valid" /><CircleCloseFilled v-else /></el-icon>
          <b>{{ result.valid ? '验真通过' : '验真未通过' }}</b>
        </div>
        <div class="vr-msg">{{ result.message }}</div>
        <el-descriptions v-if="result.found" :column="2" border size="small" class="vr-table">
          <el-descriptions-item label="证书编号">{{ result.certNo }}</el-descriptions-item>
          <el-descriptions-item label="证书状态">{{ statusText(result.status) }}</el-descriptions-item>
          <el-descriptions-item label="履约企业">{{ result.orgName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="覆盖年度">{{ result.periodYear || '—' }}</el-descriptions-item>
          <el-descriptions-item label="产品">{{ result.productName || '—' }}</el-descriptions-item>
          <el-descriptions-item label="CN 编码">{{ result.cnCode || '—' }}</el-descriptions-item>
          <el-descriptions-item label="可抵销量">{{ result.volumeCo2eT }} tCO₂e</el-descriptions-item>
          <el-descriptions-item label="签发时间">{{ fmt(result.issueTime) }}</el-descriptions-item>
          <el-descriptions-item label="存证区块">{{ result.blockSeq == null ? '—' : '#' + result.blockSeq }}</el-descriptions-item>
          <el-descriptions-item label="验真哈希"><span class="mono">{{ result.verifyHash || '—' }}</span></el-descriptions-item>
        </el-descriptions>
      </div>

      <a class="back-login" @click.prevent="router.push('/login')">返回登录</a>
    </div>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { CircleCheckFilled, CircleCloseFilled } from '@element-plus/icons-vue'
import request from '@/utils/request'

interface CertVerifyResult {
  found: boolean
  valid?: boolean
  certNo?: string
  orgName?: string
  cnCode?: string
  productName?: string
  periodYear?: number
  volumeCo2eT?: number
  status?: string
  issueTime?: string
  verifyHash?: string
  blockSeq?: number | null
  message?: string
}

const route = useRoute()
const router = useRouter()
const certNo = ref(String(route.query.certNo || ''))
const code = ref('')
const loading = ref(false)
const error = ref('')
const result = ref<CertVerifyResult | null>(null)

function statusText(s?: string) {
  return ({ ISSUED: '已签发', REVOKED: '已吊销', PENDING: '待签发', EXPIRED: '已过期' } as Record<string, string>)[s || ''] || s || '—'
}
function fmt(v?: string) {
  return v ? String(v).replace('T', ' ').slice(0, 19) : '—'
}

async function verify() {
  error.value = ''
  result.value = null
  if (!certNo.value.trim() || !code.value.trim()) {
    error.value = '请填写证书编号与验真码'
    return
  }
  loading.value = true
  try {
    const res: any = await request.get('/v1/public/verify/cert', {
      params: { certNo: certNo.value.trim(), code: code.value.trim().toUpperCase() }
    })
    if (res?.code !== 0 || !res.data) throw new Error(res?.message || '验真服务返回异常')
    result.value = res.data
  } catch (e: any) {
    error.value = '验真失败：' + (e?.message || '请稍后重试')
  } finally {
    loading.value = false
  }
}

onMounted(() => {
  if (certNo.value && code.value) void verify()
})
</script>

<style scoped lang="scss">
.vc-page { position: relative; min-height: 100vh; display: grid; place-items: center; padding: 40px 16px; overflow: hidden;
  background: radial-gradient(900px 480px at 10% -10%, rgba(0, 181, 129, 0.16), transparent 60%),
              radial-gradient(700px 420px at 100% 10%, rgba(0, 209, 255, 0.14), transparent 55%),
              linear-gradient(160deg, #06121f 0%, #081a2b 55%, #04101c 100%); }
.vc-orb { position: absolute; border-radius: 50%; filter: blur(60px); opacity: 0.5; pointer-events: none;
  &.a { width: 340px; height: 340px; background: rgba(0, 181, 129, 0.35); top: -120px; left: -80px; }
  &.b { width: 300px; height: 300px; background: rgba(0, 209, 255, 0.28); bottom: -100px; right: -60px; } }
.vc-shell { position: relative; z-index: 2; width: min(760px, 94vw); background: #fff; border-radius: 18px; padding: 32px 36px 26px;
  box-shadow: 0 30px 80px rgba(2, 20, 34, 0.45); }
.vc-head { display: flex; align-items: center; gap: 14px; margin-bottom: 14px;
  .vc-logo { width: 44px; height: 44px; }
  .vc-brand { font-size: 19px; font-weight: 800; color: #0f2744; }
  .vc-brand-sub { font-size: 10.5px; letter-spacing: 2.4px; color: #7b8aa3; margin-top: 2px; } }
.vc-desc { font-size: 12.5px; color: #5b6b82; line-height: 1.8; margin: 0 0 18px; b { color: #0b7a55; } }
.vc-form { display: grid; grid-template-columns: 1fr 170px 110px; gap: 10px; align-items: center; }
.code-input { :deep(input) { letter-spacing: 3px; font-weight: 700; } }
.vc-alert { margin-top: 14px; }
.vc-result { margin-top: 18px; border-radius: 14px; padding: 16px 18px; border: 1px solid;
  &.ok { background: rgba(0, 181, 129, 0.06); border-color: rgba(0, 181, 129, 0.35); }
  &.bad { background: rgba(227, 77, 89, 0.06); border-color: rgba(227, 77, 89, 0.35); }
  .vr-title { display: flex; align-items: center; gap: 8px; font-size: 15px; color: #0f2744;
    .el-icon { color: #00a97e; } }
  &.bad .vr-title .el-icon { color: #e34d59; }
  .vr-msg { margin: 8px 0 12px; font-size: 12.5px; color: #5b6b82; }
  .vr-table { margin-top: 4px; }
  .mono { font-family: ui-monospace, Consolas, monospace; font-size: 11px; word-break: break-all; } }
.back-login { display: inline-block; margin-top: 20px; font-size: 12.5px; color: #0b7a55; cursor: pointer; }
@media (max-width: 640px) {
  .vc-form { grid-template-columns: 1fr; }
  .vc-shell { padding: 24px 20px; }
}
</style>
