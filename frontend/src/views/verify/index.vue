<template>
  <div class="verify-page">
    <div class="vp-aurora a"></div>
    <div class="vp-aurora b"></div>
    <div class="vp-grid"></div>
    <div class="vp-vignette"></div>

    <header class="vp-head">
      <div class="vp-brand">
        <img src="@/assets/logo/logo-mark.svg" class="vp-logo" alt="黔能碳溯" />
        <div class="vp-brand-txt">
          <div class="vp-name">黔能<span class="grad-text">碳溯</span></div>
          <div class="vp-tag">碳足迹护照 · 公开验真中心</div>
        </div>
      </div>
      <div class="vp-head-right">
        <span class="vp-open"><i class="pulse-dot"></i>免登录公开页</span>
        <el-button text class="vp-back" @click="$router.push('/login')">返回登录</el-button>
      </div>
    </header>

    <div v-if="loading" class="vp-state">
      <div class="vs-spinner"></div>
      <div class="vs-title">正在验真…</div>
      <div class="vs-sub">正在查询护照签发记录并复算哈希链存证</div>
    </div>

    <div v-else-if="notFound" class="vp-state">
      <div class="vs-icon bad">!</div>
      <div class="vs-title">未查询到有效护照</div>
      <div class="vs-sub">{{ data?.reason || '令牌无效、护照已被撤销或尚未签发' }}</div>
      <div class="vs-token mono">{{ token }}</div>
      <el-button class="vs-retry" @click="load">重新验真</el-button>
    </div>

    <main v-else class="vp-main">
      <!-- ========== 左：护照展示 + 验真结论 ========== -->
      <div class="vp-left">
      <section class="vp-pass">
        <div class="pp-ribbon">CARBON FOOTPRINT PASSPORT · 双轨合规认证</div>
        <div class="pp-body">
          <div class="pp-info">
            <div class="pp-title">碳足迹护照</div>
            <div class="pp-sub">贵州省重点产业 · 多级溯源防伪认证</div>
            <div class="pp-kv">
              <div class="pp-row"><label>护照编号</label><b class="mono">{{ passport.passportNo || pno }}</b></div>
              <div class="pp-row"><label>持证企业</label><b>{{ passport.companyName || company }}</b></div>
              <div class="pp-row"><label>产品 / 单位</label><b>{{ passport.productName || product }} · {{ unit }}</b></div>
              <div class="pp-row"><label>核算期</label><b>{{ passport.period || period }}</b></div>
              <div class="pp-row"><label>碳足迹</label><b class="pp-carbon">{{ intensityText }} <i>tCO₂e/{{ unit }}</i></b></div>
              <div class="pp-row"><label>签发日期</label><b>{{ issueDate }}</b></div>
              <div class="pp-row"><label>有效期</label><b>{{ passport.validFrom }} ~ {{ passport.validTo }}</b></div>
              <div class="pp-row"><label>核查标准</label><b>{{ passport.standard || 'ISO 14067 / EU CBAM' }}</b></div>
            </div>
            <div class="pp-qr">
              <qrcode-vue :value="selfUrl" :size="104" level="M" render-as="svg" :margin="1" class="qr-svg" />
              <div class="pp-qr-txt">
                <div class="pp-qr-t">扫码验真</div>
                <div class="pp-qr-s">防伪令牌 {{ shortToken }}</div>
                <div v-if="isLocalOrigin" class="pp-qr-hint">手机需与电脑同一网络 · {{ qrHost }}</div>
              </div>
            </div>
          </div>
          <div class="pp-side">
            <img src="@/assets/seal/agency-seal.svg" class="pp-seal" alt="核查机构印章" />
            <div class="pp-sig">
              <div class="pp-sig-line"></div>
              <span>中环低碳国际核查中心</span>
            </div>
          </div>
        </div>
      </section>

      <!-- 验真结论 -->
      <div class="vp-stamp">
        <div class="vs-left">
          <div class="vs-time">{{ verifyTime }}</div>
          <div class="vs-token mono"><i class="pulse-dot"></i>Token {{ shortToken }} · {{ chainStatusText }}</div>
        </div>
        <div class="vs-right">
          <img src="@/assets/seal/gov-seal.svg" class="vs-seal" />
          <span>{{ resultLabel }}</span>
        </div>
      </div>
      </div>

      <!-- ========== 右：核算汇总 / 存证哈希 ========== -->
      <section class="vp-right">
        <!-- 核算汇总 -->
        <div class="vp-card">
          <div class="vc-head"><h3>核算汇总</h3><el-tag size="small" type="success" round effect="dark">{{ passport.standard || '核算口径 GB/T 24067' }}</el-tag></div>
          <div v-if="scopes.length" class="scope-list">
            <div class="scope-item" v-for="s in scopes" :key="s.k">
              <div class="si-bar" :style="{ width: s.w + '%', background: s.color }"></div>
              <div class="si-row">
                <span class="si-name">{{ s.k }} {{ s.name }}</span>
                <span class="si-val">{{ Number(s.val).toLocaleString() }} <i>tCO₂e</i></span>
                <span class="si-pct">{{ s.pct }}%</span>
              </div>
            </div>
          </div>
          <div v-else class="scope-summary">
            <div class="ss-row"><span>核算期</span><b>{{ passport.period || '—' }}</b></div>
            <div class="ss-row"><span>产品碳强度</span><b>{{ intensityText }} <i>tCO₂e/{{ unit }}</i></b></div>
            <div class="ss-row"><span>有效期</span><b>{{ passport.validFrom || '—' }} ~ {{ passport.validTo || '—' }}</b></div>
            <div class="ss-row"><span>签发机构</span><b>{{ passport.signer || '—' }}</b></div>
          </div>
          <div class="total-row">
            <span>核证排放总量（F5）</span>
            <b>{{ totalText }} <em>tCO₂e</em></b>
          </div>
        </div>

        <!-- 存证与验链 -->
        <div class="vp-card">
          <div class="vc-head">
            <h3>哈希链存证查验（F10）</h3>
            <el-button size="small" plain type="primary" :loading="loading" @click="load">重新验真</el-button>
          </div>
          <div class="chain">
            <div class="chain-link" v-for="(b, i) in blocks" :key="b.seq ?? i">
              <div class="cl-head">
                <span class="cl-tag">区块 #{{ b.seq ?? i }}</span>
                <span class="cl-name">{{ b.name }}</span>
                <span class="cl-status" :class="b.ok ? 'ok' : 'bad'">{{ b.ok ? '√ 一致' : '× 异常' }}</span>
              </div>
              <div class="cl-data">数据快照：{{ b.data }}</div>
              <div class="cl-hash mono">h{{ i }} = {{ b.hash }}</div>
            </div>
          </div>
          <div class="chain-result" :class="chainOk ? 'good' : 'bad'">
            <div class="cr-icon">{{ chainOk ? '✓' : '!' }}</div>
            <div class="cr-txt">
              <div class="cr-title">{{ resultTitle }}</div>
              <div class="cr-sub">SHA-256 逐区块重算比对：h<sub>i</sub> = SHA256(salt ‖ h<sub>i−1</sub> ‖ SHA256(data<sub>i</sub> ‖ salt))，篡改将导致断链</div>
            </div>
          </div>
        </div>
      </section>
    </main>

    <footer class="vp-foot">© 2026 黔能碳溯 · 验真结果基于链上存证实时重算</footer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import QrcodeVue from 'qrcode.vue'
import { publicOrigin, isLocalOrigin } from '@/utils/publicUrl'

const route = useRoute()
const token = computed(() => String(route.params.token || ''))
const loading = ref(true)
const notFound = ref(false)
const data = ref<any>(null)

const passport = computed<Record<string, any>>(() => data.value?.passport || {})
const blocks = computed<any[]>(() => data.value?.blocks || [])
const scopes = computed<any[]>(() => data.value?.scopes || [])
const chainStatus = computed(() => String(data.value?.chainStatus || 'DISCREPANCY'))
const chainOk = computed(() => chainStatus.value === 'VERIFIED' || chainStatus.value === 'EXPIRED')

const pno = computed(() => token.value.toUpperCase())
const company = ref('—')
const product = ref('—')
const unit = ref('t')
const period = ref('—')
const totalText = computed(() => {
  const n = Number(passport.value.totalCo2e)
  return Number.isFinite(n) ? n.toLocaleString('zh-CN', { maximumFractionDigits: 2 }) : '—'
})
const intensityText = computed(() => {
  const n = Number(passport.value.intensity)
  return Number.isFinite(n) ? n.toFixed(3) : '—'
})
const issueDate = computed(() => String(passport.value.issueTime || passport.value.validFrom || '').slice(0, 10) || '—')

const qrBase = ref(location.origin)
const qrHost = computed(() => qrBase.value.replace(/^https?:\/\//, ''))
const selfUrl = computed(() => qrBase.value + '/verify/' + token.value)
const shortToken = computed(() => token.value.slice(0, 16).toUpperCase())
const verifyTime = computed(() => {
  const t = data.value?.checkedAt
  return t ? new Date(t).toLocaleString('zh-CN', { hour12: false }) : new Date().toLocaleString('zh-CN', { hour12: false })
})

const resultTitle = computed(() => ({
  VERIFIED: '整链校验通过 · 存证未被篡改',
  EXPIRED: '存证链完整 · 护照已过有效期',
  DISCREPANCY: '存证校验失败 · 疑似数据被改写'
} as Record<string, string>)[chainStatus.value] || '存证校验失败')
const chainStatusText = computed(() => ({
  VERIFIED: '校验通过（F11）',
  EXPIRED: '存证完整 · 已过期',
  DISCREPANCY: '校验异常'
} as Record<string, string>)[chainStatus.value] || '校验异常')
const resultLabel = computed(() => chainStatus.value === 'VERIFIED' ? '验真完成'
  : chainStatus.value === 'EXPIRED' ? '已过期' : '验真异常')

async function load() {
  loading.value = true
  notFound.value = false
  try {
    const res = await fetch('/api/v1/public/verify/' + encodeURIComponent(token.value))
    const body = await res.json()
    if (body?.code === 0 && body.data?.passport) {
      data.value = body.data
    } else {
      data.value = body?.data || { reason: body?.msg || '验真接口返回异常' }
      notFound.value = true
    }
  } catch {
    data.value = { reason: '无法连接验真服务，请稍后重试' }
    notFound.value = true
  } finally {
    loading.value = false
  }
}

watch(token, () => { void load() })
onMounted(async () => {
  qrBase.value = await publicOrigin()
  await load()
})
</script>

<style scoped lang="scss">
.verify-page {
  position: relative; min-height: 100vh; overflow-x: hidden;
  background: radial-gradient(1200px 700px at 15% -10%, #0b2943 0%, transparent 55%),
              radial-gradient(1000px 600px at 105% 110%, #063a33 0%, transparent 55%),
              linear-gradient(165deg, #071322 0%, #081a2e 55%, #05101f 100%);
  color: #dce8f5;
  padding: 0 0 40px;
}
.vp-aurora { position: absolute; border-radius: 50%; filter: blur(90px); opacity: 0.35; pointer-events: none;
  &.a { width: 520px; height: 520px; left: -140px; top: -160px; background: radial-gradient(circle, #00b581, transparent 65%); animation: drift 14s ease-in-out infinite alternate; }
  &.b { width: 460px; height: 460px; right: -120px; top: 25%; background: radial-gradient(circle, #00d1ff, transparent 65%); animation: drift 17s ease-in-out infinite alternate-reverse; } }
@keyframes drift { from { transform: translate(0, 0) scale(1); } to { transform: translate(40px, 60px) scale(1.12); } }
.vp-grid { position: absolute; inset: 0;
  background-image: linear-gradient(rgba(120,180,255,0.04) 1px, transparent 1px), linear-gradient(90deg, rgba(120,180,255,0.04) 1px, transparent 1px);
  background-size: 54px 54px; mask-image: radial-gradient(ellipse at 50% 30%, #000 20%, transparent 75%); }
.vp-vignette { position: absolute; inset: 0; box-shadow: inset 0 0 200px rgba(0,0,0,0.6); pointer-events: none; }

.vp-head { position: relative; z-index: 2; display: flex; justify-content: space-between; align-items: center;
  width: min(1240px, 94vw); margin: 0 auto; padding: 22px 0; }
.vp-brand { display: flex; align-items: center; gap: 14px; }
.vp-logo { width: 46px; height: 46px; filter: drop-shadow(0 0 16px rgba(0, 209, 255, 0.5)); animation: float 5s ease-in-out infinite; }
@keyframes float { 50% { transform: translateY(-6px); } }
.vp-brand-txt .vp-name { font-size: 24px; font-weight: 800; letter-spacing: 2px; }
.vp-brand-txt .vp-tag { font-size: 11.5px; letter-spacing: 3px; color: #67a8c8; margin-top: 4px; }
.vp-head-right { display: flex; align-items: center; gap: 18px; }
.vp-open { font-size: 12px; color: #8fdcc4; display: flex; align-items: center; gap: 7px;
  .pulse-dot { width: 7px; height: 7px; border-radius: 50%; background: #00e6a2; box-shadow: 0 0 0 rgba(0,230,162,0.5); animation: pulse 2s infinite; } }
@keyframes pulse { 70% { box-shadow: 0 0 0 8px rgba(0,230,162,0); } }
.vp-back { color: #7d99bd !important; font-size: 13px; }

.vp-main { position: relative; z-index: 2; width: min(1240px, 94vw); margin: 10px auto 0;
  display: grid; grid-template-columns: 7.2fr 8fr; gap: 26px; align-items: start; }
.vp-left { display: flex; flex-direction: column; gap: 22px; min-width: 0; }

/* ---------- 护照 ---------- */
.vp-pass { border-radius: 22px; overflow: hidden; box-shadow: 0 30px 80px rgba(0,0,0,0.45), 0 0 0 1px rgba(0,209,255,0.12);
  animation: pass-in 0.8s cubic-bezier(0.22, 1, 0.36, 1) both; }
@keyframes pass-in { from { opacity: 0; transform: translateY(24px) rotateX(6deg); } to { opacity: 1; transform: none; } }
.pp-ribbon { background: linear-gradient(90deg, #00b581, #00d1ff); color: #05231d; font-size: 10.5px; font-weight: 700; letter-spacing: 3px; text-align: center; padding: 9px 0; }
.pp-body { display: grid; grid-template-columns: 1fr 132px; background: linear-gradient(150deg, #fbfdfc 0%, #eef6f2 100%); color: #123; position: relative; }
.pp-info { padding: 30px 26px 30px 32px; }
.pp-title { font-size: 32px; font-weight: 800; letter-spacing: 8px; color: #063b31; }
.pp-sub { font-size: 12px; color: #667d7a; letter-spacing: 2px; margin: 6px 0 22px; }
.pp-kv { border-top: 1px solid #dbeae4; }
.pp-row { display: flex; justify-content: space-between; gap: 12px; padding: 9.5px 0; border-bottom: 1px dashed #d6e6e0; font-size: 13px;
  label { color: #729089; white-space: nowrap; }
  b { text-align: right; font-variant-numeric: tabular-nums; color: #17332e;
    &.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12.5px; letter-spacing: 1px; }
    &.pp-carbon { color: #009c6d; font-size: 20px; i { font-style: normal; font-size: 11px; color: #729089; } } } }
.pp-qr { margin-top: 20px; display: flex; align-items: center; gap: 14px;
  .qr-svg { border-radius: 10px; background: #fff; box-shadow: 0 8px 22px rgba(16,54,50,0.16); }
  .pp-qr-txt { .pp-qr-t { font-size: 13px; font-weight: 700; color: #063b31; letter-spacing: 2px; }
    .pp-qr-s { font-size: 11px; color: #7c948e; margin-top: 4px; font-family: ui-monospace, Consolas, monospace; }
    .pp-qr-hint { margin-top: 3px; font-size: 10px; color: #8aa39d; line-height: 1.4; } } }
.pp-side { background: linear-gradient(180deg, #073d33 0%, #052e26 100%); display: flex; flex-direction: column; align-items: center; justify-content: flex-end; padding: 24px 14px 26px; position: relative;
  &::before { content: ''; position: absolute; inset: 0; background-image: radial-gradient(220px 180px at 50% 8%, rgba(0,209,255,0.28), transparent 70%); } }
.pp-seal { width: 120px; height: 120px; transform: rotate(-10deg); filter: drop-shadow(0 4px 8px rgba(0,0,0,0.35)); position: relative; }
.pp-sig { margin-top: 26px; text-align: center; position: relative;
  .pp-sig-line { width: 104px; border-top: 1px solid rgba(120,220,190,0.5); margin-bottom: 6px; }
  span { font-size: 11px; color: #8cd3bd; letter-spacing: 1px; } }

/* ---------- 右栏卡片 ---------- */
.vp-right { display: flex; flex-direction: column; gap: 22px; }
.vp-card { background: rgba(10, 30, 50, 0.62); border: 1px solid rgba(120, 190, 255, 0.14); border-radius: 18px; padding: 24px 28px;
  backdrop-filter: blur(16px); box-shadow: 0 18px 46px rgba(0,0,0,0.3); animation: card-in 0.7s cubic-bezier(0.22,1,0.36,1) both; }
@keyframes card-in { from { opacity: 0; transform: translateY(20px); } to { opacity: 1; transform: none; } }
.vc-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 18px;
  h3 { margin: 0; font-size: 16px; font-weight: 700; letter-spacing: 1px; display: flex; align-items: center; gap: 9px;
    &::before { content: ''; width: 4px; height: 16px; border-radius: 2px; background: linear-gradient(180deg, #00b581, #00d1ff); } } }

.scope-list { display: flex; flex-direction: column; gap: 6px; }
.scope-item { position: relative; border-radius: 10px; overflow: hidden; padding: 10px 14px; background: rgba(255,255,255,0.03); }
.si-bar { position: absolute; inset: 0; opacity: 0.16; transition: width 0.8s ease; }
.si-row { position: relative; display: flex; align-items: baseline; gap: 12px; font-size: 12.5px; }
.si-name { flex: 1; color: #c5d6e8; }
.si-val { color: #fff; font-weight: 700; font-variant-numeric: tabular-nums; i { font-style: normal; font-size: 10.5px; color: #6686a3; } }
.si-pct { width: 46px; text-align: right; color: #7ee7c4; font-weight: 700; }
.total-row { margin-top: 16px; padding: 13px 16px; border-radius: 12px; display: flex; justify-content: space-between; align-items: center;
  background: linear-gradient(90deg, rgba(0,181,129,0.16), rgba(0,209,255,0.08)); border: 1px solid rgba(0,209,255,0.25);
  span { font-size: 12px; color: #9cc9bb; letter-spacing: 1px; }
  b { font-size: 17px; color: #4ce6b8; em { font-style: normal; font-size: 11px; color: #7fa9a4; margin-left: 8px; font-weight: 400; } } }

/* 哈希链 */
.chain { display: flex; flex-direction: column; gap: 10px; }
.chain-link { border: 1px solid rgba(120,190,255,0.15); border-radius: 12px; padding: 12px 16px; background: rgba(255,255,255,0.025); transition: all 0.25s;
  &:hover { border-color: rgba(0,209,255,0.4); background: rgba(0,209,255,0.05); } }
.cl-head { display: flex; gap: 10px; align-items: center; font-size: 12.5px; }
.cl-tag { font-size: 10.5px; padding: 2px 8px; border-radius: 6px; background: rgba(0,181,129,0.16); color: #62e0ba; border: 1px solid rgba(0,181,129,0.35); letter-spacing: 1px; }
.cl-name { color: #e3edf7; font-weight: 600; flex: 1; }
.cl-status { font-size: 11px; padding: 2px 9px; border-radius: 20px;
  &.ok { color: #63e6b4; background: rgba(0,181,129,0.14); }
  &.bad { color: #ff8d80; background: rgba(255,77,60,0.14); animation: flash 1s infinite; } }
@keyframes flash { 50% { opacity: 0.45; } }
.cl-data { margin: 7px 0 6px; font-size: 11.5px; color: #7f9cba;
  .cl-dirty { color: #ff8d80; font-weight: 600; } }
.cl-hash { font-size: 11.5px; color: #4fa5cf; word-break: break-all; }

.chain-result { margin-top: 16px; display: flex; gap: 14px; align-items: center; padding: 15px 18px; border-radius: 14px;
  &.good { background: linear-gradient(90deg, rgba(0,181,129,0.2), rgba(0,181,129,0.08)); border: 1px solid rgba(0,230,162,0.4); }
  &.bad { background: linear-gradient(90deg, rgba(255,77,60,0.22), rgba(255,77,60,0.08)); border: 1px solid rgba(255,120,100,0.5); } }
.cr-icon { width: 38px; height: 38px; border-radius: 50%; display: grid; place-items: center; font-size: 19px; font-weight: 800; flex-shrink: 0;
  .good & { color: #05231d; background: #00e6a2; box-shadow: 0 0 20px rgba(0,230,162,0.45); }
  .bad & { color: #fff; background: #ff4d3c; box-shadow: 0 0 20px rgba(255,77,60,0.45); } }
.cr-title { font-size: 14.5px; font-weight: 700; .bad & { color: #ffb3a8; } }
.cr-sub { margin-top: 5px; font-size: 11px; color: #7595b3; }

/* 验真章 */
.vp-stamp { position: relative; display: flex; justify-content: space-between; align-items: center; border-radius: 18px; padding: 18px 26px;
  background: linear-gradient(110deg, rgba(11,40,64,0.7), rgba(13,48,56,0.7)); border: 1px solid rgba(120,190,255,0.18); backdrop-filter: blur(16px); }
.vs-time { font-size: 12px; color: #8fb3d4; letter-spacing: 1px; }
.vs-token { margin-top: 6px; font-size: 12.5px; color: #4ce6b8; letter-spacing: 1px; display: flex; align-items: center; gap: 7px;
  .pulse-dot { width: 6px; height: 6px; border-radius: 50%; background: #00e6a2; animation: pulse 2s infinite; } }
.vs-right { display: flex; align-items: center; gap: 14px; }
.vs-seal { width: 64px; height: 64px; transform: rotate(-12deg); filter: drop-shadow(0 3px 8px rgba(200,30,30,0.4)); animation: seal-in 0.7s cubic-bezier(0.2,1.6,0.4,1) both; }
@keyframes seal-in { from { opacity: 0; transform: scale(2) rotate(-40deg); } to { opacity: 1; transform: scale(1) rotate(-12deg); } }
.vs-right span { font-size: 13px; font-weight: 700; color: #ff9c8f; letter-spacing: 2px; }

.scope-summary { display: flex; flex-direction: column; gap: 2px; }
.ss-row { display: flex; justify-content: space-between; gap: 14px; padding: 11px 14px; border-radius: 10px; background: rgba(255,255,255,0.03); font-size: 12.5px;
  span { color: #9db6cc; }
  b { color: #eaf6ff; text-align: right; i { font-style: normal; font-size: 10.5px; color: #6686a3; } } }

.vp-state {
  position: relative; z-index: 2; width: min(620px, 92vw); margin: 14vh auto 0; text-align: center;
  padding: 34px 28px; border-radius: 20px;
  background: rgba(10, 30, 50, 0.62); border: 1px solid rgba(120, 190, 255, 0.14);
  backdrop-filter: blur(16px); box-shadow: 0 18px 46px rgba(0,0,0,0.3);
}
.vs-spinner { width: 34px; height: 34px; margin: 0 auto 18px; border-radius: 50%; border: 3px solid rgba(0,209,255,0.18); border-top-color: #00d1ff; animation: spin 0.9s linear infinite; }
@keyframes spin { to { transform: rotate(360deg); } }
.vs-icon { width: 44px; height: 44px; margin: 0 auto 16px; border-radius: 50%; display: grid; place-items: center; font-size: 22px; font-weight: 800;
  &.bad { color: #fff; background: #ff4d3c; box-shadow: 0 0 20px rgba(255,77,60,0.35); } }
.vp-state .vs-title { font-size: 19px; font-weight: 800; color: #eaf6ff; }
.vp-state .vs-sub { margin-top: 8px; font-size: 12.5px; color: #8fb3d4; line-height: 1.7; }
.vp-state .vs-token { margin-top: 12px; font-size: 12px; color: #4ce6b8; word-break: break-all; }
.vs-retry { margin-top: 18px; border-radius: 999px; }

.vp-foot { position: relative; z-index: 2; margin-top: 38px; text-align: center; font-size: 11px; letter-spacing: 2px; color: #3d5474; }

.mono { font-family: ui-monospace, 'Cascadia Mono', Consolas, monospace; }
@media (max-width: 960px) {
  .vp-main { grid-template-columns: 1fr; gap: 18px; }
  .vp-open { display: none; }
}
@media (max-width: 640px) {
  .verify-page { padding-bottom: 26px; }
  .vp-head { width: 94vw; padding: 14px 0; }
  .vp-head-right { display: none; }
  .vp-brand { gap: 10px; }
  .vp-logo { width: 36px; height: 36px; }
  .vp-name { font-size: 19px !important; letter-spacing: 1px; }
  .vp-tag { font-size: 9.5px !important; letter-spacing: 1px !important; }
  .vp-main { width: 94vw; margin-top: 4px; gap: 14px; }
  .vp-left { gap: 14px; }

  .pp-ribbon { font-size: 8.5px; letter-spacing: 1.5px; padding: 8px 6px; }
  .pp-body { grid-template-columns: 1fr; }
  .pp-info { padding: 20px 18px 18px; }
  .pp-title { font-size: 24px; letter-spacing: 4px; }
  .pp-sub { font-size: 10.5px; letter-spacing: 1px; margin: 5px 0 14px; }
  .pp-row { padding: 8px 0; font-size: 12px;
    b.mono { font-size: 11px; letter-spacing: 0; }
    b.pp-carbon { font-size: 17px; i { font-size: 10px; } } }
  .pp-qr { margin-top: 16px; gap: 12px;
    .pp-qr-t { font-size: 12px; letter-spacing: 1px; }
    .pp-qr-s { font-size: 10px; } }
  .pp-side { flex-direction: row; justify-content: center; gap: 14px; padding: 14px; }
  .pp-seal { width: 64px; height: 64px; }
  .pp-sig { margin-top: 0;
    .pp-sig-line { display: none; }
    span { font-size: 10px; letter-spacing: .5px; } }

  .vp-card { padding: 16px; border-radius: 14px; }
  .vc-head { margin-bottom: 12px; gap: 8px; flex-wrap: wrap;
    h3 { font-size: 14px; letter-spacing: .5px; } }
  .vc-head :deep(.el-button) { display: none; }
  .scope-item { padding: 9px 10px; }
  .si-row { gap: 8px; font-size: 11.5px; }
  .si-pct { width: 38px; }
  .total-row { padding: 11px 12px; gap: 4px; flex-wrap: wrap;
    span { font-size: 11px; }
    b { font-size: 14px; em { display: block; margin-left: 0; margin-top: 2px; font-size: 10px; } } }
  .chain-link { padding: 10px 12px; }
  .cl-head { gap: 6px; flex-wrap: wrap; font-size: 11.5px; }
  .cl-tag { font-size: 9.5px; }
  .cl-data { font-size: 10.5px; }
  .cl-hash { font-size: 10px; }
  .chain-result { padding: 12px; gap: 10px; }
  .cr-icon { width: 32px; height: 32px; font-size: 16px; }
  .cr-title { font-size: 13px; }
  .cr-sub { font-size: 10px; }

  .vp-stamp { padding: 14px 16px; gap: 10px; flex-direction: column; align-items: stretch; }
  .vs-time { font-size: 11px; }
  .vs-token { font-size: 11px; word-break: break-all; }
  .vs-seal { width: 48px; height: 48px; }
  .vs-right { gap: 8px; align-self: flex-end; span { font-size: 12px; letter-spacing: 1px; } }
  .scope-summary .ss-row { padding: 9px 10px; font-size: 11.5px; }
  .vp-state { margin-top: 10vh; padding: 26px 18px; }
  .vp-state .vs-title { font-size: 17px; }
  .vp-state .vs-sub { font-size: 11.5px; }
  .vp-foot { margin-top: 22px; font-size: 9.5px; letter-spacing: 1px; padding: 0 16px; }
}
</style>