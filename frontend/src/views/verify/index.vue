<template>
  <div class="verify-page">
    <div class="vp-aurora a"></div>
    <div class="vp-aurora b"></div>
    <div class="vp-grid"></div>
    <div class="vp-vignette"></div>

    <header class="vp-head">
      <div class="vp-brand">
        <img src="@/assets/logo/logo-mark.svg" class="vp-logo" :alt="t('黔能碳溯', 'Qian-Neng Carbon Trace')" />
        <div class="vp-brand-txt">
          <div class="vp-name">{{ t('黔能', 'Qian-Neng') }}<span class="grad-text">{{ t('碳溯', 'Carbon Trace') }}</span></div>
          <div class="vp-tag">{{ t('碳足迹护照 · 公开验真中心', 'Carbon Footprint Passport · Public Verification Center') }}</div>
        </div>
      </div>
      <div class="vp-head-right">
        <span class="vp-open"><i class="pulse-dot"></i>{{ t('免登录公开页', 'No-login Public Page') }}</span>
        <el-button text class="vp-back" @click="$router.push('/login')">{{ t('返回登录', 'Back to Login') }}</el-button>
      </div>
    </header>

    <main v-loading="loading" class="vp-main">
      <el-result v-if="loadError" icon="error" :title="t('验真失败', 'Verification Failed')" :sub-title="loadError" class="verify-error" />

      <template v-else-if="passport">
        <div class="vp-left">
          <section class="vp-pass">
            <div class="pp-ribbon">CARBON FOOTPRINT PASSPORT · {{ t('双轨合规认证', 'Dual-Track Compliance Certified') }}</div>
            <div class="pp-body">
              <div class="pp-info">
                <div class="pp-title">{{ t('碳足迹护照', 'Carbon Footprint Passport') }}</div>
                <div class="pp-sub">{{ t('贵州省重点产业 · 多级溯源防伪认证', 'Guizhou Key Industry · Multi-level Traceability Certification') }}</div>
                <div class="pp-kv">
                  <div class="pp-row"><label>{{ t('护照编号', 'Passport No.') }}</label><b class="mono">{{ pno || '—' }}</b></div>
                  <div class="pp-row"><label>{{ t('持证企业', 'Holder Enterprise') }}</label><b>{{ company || '—' }}</b></div>
                  <div class="pp-row"><label>{{ t('产品', 'Product') }}</label><b>{{ product || '—' }}</b></div>
                  <div class="pp-row"><label>{{ t('核算期', 'Accounting Period') }}</label><b>{{ period || '—' }}</b></div>
                  <div class="pp-row"><label>{{ t('碳足迹', 'Carbon Footprint') }}</label><b class="pp-carbon">{{ carbon || '—' }}<small v-if="carbon"> kgCO₂e/{{ t('单位', 'unit') }}</small></b></div>
                  <div class="pp-row"><label>{{ t('有效期', 'Valid Period') }}</label><b>{{ validPeriod }}</b></div>
                  <div class="pp-row"><label>{{ t('核查标准', 'Verification Standard') }}</label><b>{{ standard || '—' }}</b></div>
                </div>
                <div class="pp-qr">
                  <qrcode-vue :value="selfUrl" :size="104" level="M" render-as="svg" :margin="1" class="qr-svg" role="img" :aria-label="t('验真二维码：' + shortToken, 'Verification QR code: ' + shortToken)" />
                  <div class="pp-qr-txt">
                    <div class="pp-qr-t">{{ t('扫码验真', 'Scan to Verify') }}</div>
                    <div class="pp-qr-s">{{ t('防伪令牌', 'Anti-Counterfeit Token') }} {{ shortToken }}</div>
                    <div v-if="isLocalOrigin" class="pp-qr-hint">{{ t('手机需与电脑同一网络 · ', 'Mobile must be on same network · ') }}{{ qrHost }}</div>
                  </div>
                </div>
              </div>
              <div class="pp-side">
                <div class="signer-label">{{ t('签发方', 'Issuer') }}</div>
                <div class="signer-name">{{ signer || '—' }}</div>
              </div>
            </div>
          </section>

          <div class="vp-stamp" :class="chainTone">
            <div class="vs-left">
              <div class="vs-time">{{ t('后端校验时间：', 'Backend verify time: ') }}{{ verifyTime || '—' }}</div>
              <div class="vs-token mono"><i class="pulse-dot"></i>Token {{ shortToken }} · {{ chainStatus || t('未知状态', 'Unknown') }}</div>
            </div>
            <div class="vs-right">
              <span>{{ chainOk ? t('验真通过', 'Verified') : chainStatus === 'DISCREPANCY' ? t('发现异常', 'Discrepancy') : t('等待校验', 'Awaiting') }}</span>
            </div>
          </div>
        </div>

        <section class="vp-right">
          <div class="vp-card">
            <div class="vc-head"><h3>{{ t('核算汇总', 'Accounting Summary') }}</h3><el-tag size="small" :type="chainOk ? 'success' : 'info'" round>{{ standard || t('标准未提供', 'Standard not provided') }}</el-tag></div>
            <div v-if="scopes.length" class="scope-list">
              <div class="scope-item" v-for="(s, i) in scopes" :key="i">
                <div class="si-bar" :style="{ width: (s.w ?? 0) + '%', background: s.color || '#00b581' }"></div>
                <div class="si-row">
                  <span class="si-name">{{ s.name }}</span>
                  <span class="si-val">{{ s.value }} <i>tCO₂e</i></span>
                  <span class="si-pct">{{ s.pct ?? '—' }}{{ s.pct != null ? '%' : '' }}</span>
                </div>
              </div>
            </div>
            <div v-else class="card-empty">{{ t('后端未返回分范围核算明细', 'Backend did not return scope details') }}</div>
            <div class="total-row">
              <span>{{ t('产品碳足迹合计', 'Total Product Carbon Footprint') }}</span>
              <b>{{ total || '—' }}<small v-if="total"> kgCO₂e</small><small v-if="totalT" class="total-t"> ≈ {{ totalT }} tCO₂e</small></b>
            </div>
          </div>

          <div class="vp-card">
            <div class="vc-head"><h3>{{ t('哈希链存证查验', 'Hash Chain Evidence Check') }}</h3><el-tag size="small" :type="chainOk ? 'success' : chainStatus === 'DISCREPANCY' ? 'danger' : 'info'" round>{{ chainStatus || t('未返回', 'Not returned') }}</el-tag></div>
            <el-descriptions :column="1" size="small" border class="chain-desc">
              <el-descriptions-item :label="t('存证哈希', 'Evidence Hash')"><span class="mono">{{ chainHash || '—' }}</span></el-descriptions-item>
              <el-descriptions-item :label="t('区块序号', 'Block Seq')">{{ chainSeq ?? '—' }}</el-descriptions-item>
              <el-descriptions-item :label="t('校验时间', 'Checked At')">{{ checkedAt || '—' }}</el-descriptions-item>
              <el-descriptions-item :label="t('验真令牌', 'Verify Token')"><span class="mono">{{ token || '—' }}</span></el-descriptions-item>
            </el-descriptions>
            <div class="chain-result" :class="chainTone">
              <div class="cr-icon">{{ chainOk ? '✓' : chainStatus === 'DISCREPANCY' ? '!' : '?' }}</div>
              <div class="cr-txt">
                <div class="cr-title">{{ chainOk ? t('后端验真通过', 'Backend Verified') : chainStatus === 'DISCREPANCY' ? t('后端检测到存证异常', 'Backend Detected Discrepancy') : t('后端未返回明确验真结论', 'Backend did not return explicit conclusion') }}</div>
                <div class="cr-sub">{{ t('结论与哈希直接来自 /api/v1/public/verify/{token}，前端不进行本地派生验链或篡改模拟。', 'Conclusion and hash come directly from /api/v1/public/verify/{token}. Frontend does not perform local verification or tampering.') }}</div>
              </div>
            </div>
          </div>
        </section>
      </template>

      <el-empty v-else-if="!loading" :description="t('暂无验真数据', 'No verification data')" />
    </main>

    <footer class="vp-foot">© 2026 {{ t('黔能碳溯', 'Qian-Neng Carbon Trace') }} · {{ t('验真结果由后端公开接口返回', 'Verification result from public backend API') }}</footer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import QrcodeVue from 'qrcode.vue'
import request from '@/utils/request'
import { publicOrigin, isLocalOrigin } from '@/utils/publicUrl'
import { t } from '@/utils/i18n'

interface ScopeRow { name: string; value: string | number; pct?: number; w?: number; color?: string }

const route = useRoute()
const token = ref('')
const passport = ref<Record<string, any> | null>(null)
const scopes = ref<ScopeRow[]>([])
const chainStatus = ref('')
const chainHash = ref('')
const chainSeq = ref<number | string | null>(null)
const checkedAt = ref('')
const loading = ref(false)
const loadError = ref('')
const qrBase = ref(location.origin)

const pno = computed(() => passport.value?.passportNo || '')
const company = computed(() => passport.value?.companyName || passport.value?.company || '')
const product = computed(() => passport.value?.productName || passport.value?.product || '')
const period = computed(() => passport.value?.period || '')
const carbon = computed(() => passport.value?.intensity || '')
const total = computed(() => passport.value?.totalCo2e || '')
const totalT = computed(() => {
  const n = Number(total.value)
  return Number.isFinite(n) && n > 0 ? (n / 1000).toLocaleString(undefined, { maximumFractionDigits: 2 }) : ''
})
const standard = computed(() => passport.value?.standard || '')
const signer = computed(() => passport.value?.signer || passport.value?.signerName || '')
const validPeriod = computed(() => {
  const from = passport.value?.validFrom
  const to = passport.value?.validTo
  return from || to ? `${from || '—'} ~ ${to || '—'}` : '—'
})
const shortToken = computed(() => token.value.slice(0, 16).toUpperCase())
const qrHost = computed(() => qrBase.value.replace(/^https?:\/\//, ''))
const selfUrl = computed(() => token.value ? `${qrBase.value}/verify/${encodeURIComponent(token.value)}` : '')
const verifyTime = computed(() => checkedAt.value ? String(checkedAt.value).slice(0, 19).replace('T', ' ') : '')
const chainOk = computed(() => chainStatus.value === 'VERIFIED')
const chainTone = computed(() => chainOk.value ? 'good' : chainStatus.value === 'DISCREPANCY' ? 'bad' : 'idle')

async function loadVerify() {
  token.value = String(route.params.token || '')
  passport.value = null
  scopes.value = []
  chainStatus.value = ''
  chainHash.value = ''
  chainSeq.value = null
  checkedAt.value = ''
  loadError.value = ''
  if (!token.value) {
    loadError.value = t('缺少验真令牌', 'Missing verify token')
    return
  }
  loading.value = true
  try {
    const response: any = await request.get('/v1/public/verify/' + encodeURIComponent(token.value))
    const data = response?.data
    if (response?.code !== 0 || !data) throw new Error(response?.msg || t('后端未返回验真结果', 'Backend did not return verification result'))
    passport.value = data.passport ?? null
    chainStatus.value = String(data.chainStatus ?? '')
    chainHash.value = String(data.chainHash ?? '')
    chainSeq.value = data.chainSeq ?? null
    checkedAt.value = String(data.checkedAt ?? '')
    scopes.value = Array.isArray(data.scopes) ? data.scopes.map((item: any) => ({
      name: String(item.name ?? ''),
      value: item.value ?? 0,
      pct: item.pct == null ? undefined : Number(item.pct),
      w: item.w == null ? undefined : Number(item.w),
      color: item.color ? String(item.color) : undefined
    })) : []
    if (!passport.value) throw new Error(t('后端未返回护照信息', 'Backend did not return passport info'))
  } catch (error: any) {
    passport.value = null
    scopes.value = []
    loadError.value = t('验真接口加载失败：', 'Verification API failed: ') + (error?.message || t('请稍后重试', 'Please try again later'))
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  qrBase.value = await publicOrigin()
  await loadVerify()
})
watch(() => route.params.token, loadVerify)
</script>

<style scoped lang="scss">
.verify-page { position: relative; min-height: 100vh; overflow-x: hidden; padding: 0 0 40px; color: #dce8f5;
  background: radial-gradient(1200px 700px at 15% -10%, #0b2943 0%, transparent 55%), radial-gradient(1000px 600px at 105% 110%, #063a33 0%, transparent 55%), linear-gradient(165deg, #071322 0%, #081a2e 55%, #05101f 100%); }
.vp-aurora { position: absolute; border-radius: 50%; filter: blur(90px); opacity: 0.35; pointer-events: none;
  &.a { width: 520px; height: 520px; left: -140px; top: -160px; background: radial-gradient(circle, #00b581, transparent 65%); }
  &.b { width: 460px; height: 460px; right: -120px; top: 25%; background: radial-gradient(circle, #00d1ff, transparent 65%); } }
.vp-grid { position: absolute; inset: 0; background-image: linear-gradient(rgba(120,180,255,0.04) 1px, transparent 1px), linear-gradient(90deg, rgba(120,180,255,0.04) 1px, transparent 1px); background-size: 54px 54px; mask-image: radial-gradient(ellipse at 50% 30%, #000 20%, transparent 75%); }
.vp-vignette { position: absolute; inset: 0; box-shadow: inset 0 0 200px rgba(0,0,0,0.6); pointer-events: none; }
.vp-head { position: relative; z-index: 2; display: flex; justify-content: space-between; align-items: center; width: min(1240px, 94vw); margin: 0 auto; padding: 22px 0; }
.vp-brand { display: flex; align-items: center; gap: 14px; }
.vp-logo { width: 46px; height: 46px; }
.vp-brand-txt .vp-name { font-size: 24px; font-weight: 800; letter-spacing: 2px; }
.vp-brand-txt .vp-tag { font-size: 11.5px; letter-spacing: 3px; color: #67a8c8; margin-top: 4px; }
.grad-text { color: #4ce6b8; }
.vp-head-right { display: flex; align-items: center; gap: 18px; }
.vp-open { font-size: 12px; color: #8fdcc4; display: flex; align-items: center; gap: 7px; }
.pulse-dot { width: 7px; height: 7px; border-radius: 50%; background: #00e6a2; }
.vp-back { color: #7d99bd !important; font-size: 13px; }
.vp-main { position: relative; z-index: 2; width: min(1240px, 94vw); margin: 10px auto 0; display: grid; grid-template-columns: 7.2fr 8fr; gap: 26px; align-items: start; min-height: 420px; }
.verify-error { grid-column: 1 / -1; margin: 80px auto; width: min(520px, 90vw); }
.vp-left { display: flex; flex-direction: column; gap: 22px; min-width: 0; }
.vp-pass { border-radius: 22px; overflow: hidden; box-shadow: 0 30px 80px rgba(0,0,0,0.45), 0 0 0 1px rgba(0,209,255,0.12); }
.pp-ribbon { background: linear-gradient(90deg, #00b581, #00d1ff); color: #05231d; font-size: 10.5px; font-weight: 700; letter-spacing: 3px; text-align: center; padding: 9px 0; }
.pp-body { display: grid; grid-template-columns: 1fr 150px; background: linear-gradient(150deg, #fbfdfc 0%, #eef6f2 100%); color: #123; }
.pp-info { padding: 30px 26px 30px 32px; }
.pp-title { font-size: 32px; font-weight: 800; letter-spacing: 8px; color: #063b31; }
.pp-sub { font-size: 12px; color: #4c625d; letter-spacing: 2px; margin: 6px 0 22px; }
.pp-kv { border-top: 1px solid #dbeae4; }
.pp-row { display: flex; justify-content: space-between; gap: 12px; padding: 9.5px 0; border-bottom: 1px dashed #d6e6e0; font-size: 13px;
  label { color: #4f6d63; white-space: nowrap; }
  b { text-align: right; font-variant-numeric: tabular-nums; color: #17332e; }
  b.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12.5px; }
  b.pp-carbon { color: #00764f; font-size: 18px; } }
.pp-qr { margin-top: 20px; display: flex; align-items: center; gap: 14px; }
.qr-svg { border-radius: 10px; background: #fff; }
.pp-qr-t { font-size: 13px; font-weight: 700; color: #063b31; letter-spacing: 2px; }
.pp-qr-s { font-size: 11px; color: #5a716b; margin-top: 4px; font-family: ui-monospace, Consolas, monospace; }
.pp-qr-hint { margin-top: 6px; font-size: 10.5px; color: #5a716b; }
.pp-side { background: linear-gradient(180deg, #073d33 0%, #052e26 100%); display: flex; flex-direction: column; justify-content: center; padding: 20px 14px; text-align: center; }
.signer-label { font-size: 10px; color: #8cd3bd; letter-spacing: 2px; margin-bottom: 8px; }
.signer-name { font-size: 12px; line-height: 1.7; color: #dcefe8; }
.vp-right { display: flex; flex-direction: column; gap: 22px; }
.vp-card { background: rgba(10, 30, 50, 0.62); border: 1px solid rgba(120, 190, 255, 0.14); border-radius: 18px; padding: 24px 28px; backdrop-filter: blur(16px); }
.vc-head { display: flex; justify-content: space-between; align-items: center; gap: 10px; margin-bottom: 18px;
  h3 { margin: 0; font-size: 16px; font-weight: 700; letter-spacing: 1px; } }
.card-empty { padding: 24px 0; text-align: center; color: #7595b3; font-size: 12px; }
.scope-list { display: flex; flex-direction: column; gap: 6px; }
.scope-item { position: relative; border-radius: 10px; overflow: hidden; padding: 10px 14px; background: rgba(255,255,255,0.03); }
.si-bar { position: absolute; inset: 0; opacity: 0.16; }
.si-row { position: relative; display: flex; align-items: baseline; gap: 12px; font-size: 12.5px; }
.si-name { flex: 1; color: #c5d6e8; }
.si-val { color: #fff; font-weight: 700; }
.si-val i { font-style: normal; font-size: 10.5px; color: #8aa6c2; }
.si-pct { width: 46px; text-align: right; color: #7ee7c4; font-weight: 700; }
.total-row { margin-top: 16px; padding: 13px 16px; border-radius: 12px; display: flex; justify-content: space-between; align-items: center; gap: 12px; background: linear-gradient(90deg, rgba(0,181,129,0.16), rgba(0,209,255,0.08)); border: 1px solid rgba(0,209,255,0.25);
  span { font-size: 12px; color: #9cc9bb; }
  b { font-size: 16px; color: #4ce6b8; text-align: right; } }
.chain-desc :deep(.el-descriptions__body) { background-color: transparent; }
.chain-desc :deep(.el-descriptions__cell) { background: rgba(255, 255, 255, 0.04); border-color: rgba(120, 190, 255, 0.18); }
.chain-desc :deep(.el-descriptions__label) { background: rgba(255, 255, 255, 0.06); color: #8fb3d4; }
.chain-desc :deep(.el-descriptions__content) { color: #dce8f5; word-break: break-all; }
.chain-result { margin-top: 16px; display: flex; gap: 14px; align-items: center; padding: 15px 18px; border-radius: 14px;
  &.good { background: rgba(0,181,129,0.16); border: 1px solid rgba(0,230,162,0.4); }
  &.bad { background: rgba(255,77,60,0.16); border: 1px solid rgba(255,120,100,0.5); }
  &.idle { background: rgba(255,176,32,0.10); border: 1px solid rgba(255,176,32,0.35); } }
.cr-icon { width: 38px; height: 38px; border-radius: 50%; display: grid; place-items: center; font-size: 19px; font-weight: 800; flex-shrink: 0; background: #00b581; color: #05231d; }
.bad .cr-icon { background: #ff4d3c; color: #fff; }
.idle .cr-icon { background: #ffb020; }
.cr-title { font-size: 14.5px; font-weight: 700; }
.cr-sub { margin-top: 5px; font-size: 11px; line-height: 1.6; color: #7595b3; }
.vp-stamp { display: flex; justify-content: space-between; align-items: center; gap: 16px; border-radius: 18px; padding: 18px 26px; background: rgba(11,40,64,0.7); border: 1px solid rgba(120,190,255,0.18);
  &.good { border-color: rgba(0,230,162,0.4); }
  &.bad { border-color: rgba(255,120,100,0.5); } }
.vs-time { font-size: 12px; color: #8fb3d4; }
.vs-token { margin-top: 6px; font-size: 12.5px; color: #4ce6b8; display: flex; align-items: center; gap: 7px; word-break: break-all; }
.vs-right span { font-size: 13px; font-weight: 700; color: #ff9c8f; letter-spacing: 2px; }
.good .vs-right span { color: #63e6b4; }
.vp-foot { position: relative; z-index: 2; margin-top: 38px; text-align: center; font-size: 11px; letter-spacing: 2px; color: #6f88a8; }
.mono { font-family: ui-monospace, Consolas, monospace; word-break: break-all; }
@media (max-width: 960px) { .vp-main { grid-template-columns: 1fr; } .vp-open { display: none; } }
@media (max-width: 640px) {
  .vp-head { padding: 14px 0; }
  .vp-head-right { display: none; }
  .pp-body { grid-template-columns: 1fr; }
  .pp-info { padding: 20px 18px; }
  .pp-title { font-size: 24px; letter-spacing: 4px; }
  .pp-side { padding: 14px; }
  .vp-card { padding: 16px; }
  .vp-stamp { flex-direction: column; align-items: flex-start; }
}
.total-row b small { font-size: 11px; font-weight: 500; color: #9fb3c8; margin-left: 4px; }
.total-row b .total-t { color: #4ce6b8; }
</style>
