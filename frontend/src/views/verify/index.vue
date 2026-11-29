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

    <main v-loading="loading" class="vp-main">
      <el-result v-if="loadError" icon="error" title="验真失败" :sub-title="loadError" class="verify-error" />

      <template v-else-if="passport">
        <div class="vp-left">
          <section class="vp-pass">
            <div class="pp-ribbon">CARBON FOOTPRINT PASSPORT · 双轨合规认证</div>
            <div class="pp-body">
              <div class="pp-info">
                <div class="pp-title">碳足迹护照</div>
                <div class="pp-sub">贵州省重点产业 · 多级溯源防伪认证</div>
                <div class="pp-kv">
                  <div class="pp-row"><label>护照编号</label><b class="mono">{{ pno || '—' }}</b></div>
                  <div class="pp-row"><label>持证企业</label><b>{{ company || '—' }}</b></div>
                  <div class="pp-row"><label>产品</label><b>{{ product || '—' }}</b></div>
                  <div class="pp-row"><label>核算期</label><b>{{ period || '—' }}</b></div>
                  <div class="pp-row"><label>碳足迹</label><b class="pp-carbon">{{ carbon || '—' }}</b></div>
                  <div class="pp-row"><label>有效期</label><b>{{ validPeriod }}</b></div>
                  <div class="pp-row"><label>核查标准</label><b>{{ standard || '—' }}</b></div>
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
                <div class="signer-label">签发方</div>
                <div class="signer-name">{{ signer || '—' }}</div>
              </div>
            </div>
          </section>

          <div class="vp-stamp" :class="chainTone">
            <div class="vs-left">
              <div class="vs-time">后端校验时间：{{ verifyTime || '—' }}</div>
              <div class="vs-token mono"><i class="pulse-dot"></i>Token {{ shortToken }} · {{ chainStatus || '未知状态' }}</div>
            </div>
            <div class="vs-right">
              <span>{{ chainOk ? '验真通过' : chainStatus === 'DISCREPANCY' ? '发现异常' : '等待校验' }}</span>
            </div>
          </div>
        </div>

        <section class="vp-right">
          <div class="vp-card">
            <div class="vc-head"><h3>核算汇总</h3><el-tag size="small" :type="chainOk ? 'success' : 'info'" round>{{ standard || '标准未提供' }}</el-tag></div>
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
            <div v-else class="card-empty">后端未返回分范围核算明细</div>
            <div class="total-row">
              <span>产品碳足迹合计</span>
              <b>{{ total || '—' }}</b>
            </div>
          </div>

          <div class="vp-card">
            <div class="vc-head"><h3>哈希链存证查验</h3><el-tag size="small" :type="chainOk ? 'success' : chainStatus === 'DISCREPANCY' ? 'danger' : 'info'" round>{{ chainStatus || '未返回' }}</el-tag></div>
            <el-descriptions :column="1" size="small" border class="chain-desc">
              <el-descriptions-item label="存证哈希"><span class="mono">{{ chainHash || '—' }}</span></el-descriptions-item>
              <el-descriptions-item label="区块序号">{{ chainSeq ?? '—' }}</el-descriptions-item>
              <el-descriptions-item label="校验时间">{{ checkedAt || '—' }}</el-descriptions-item>
              <el-descriptions-item label="验真令牌"><span class="mono">{{ token || '—' }}</span></el-descriptions-item>
            </el-descriptions>
            <div class="chain-result" :class="chainTone">
              <div class="cr-icon">{{ chainOk ? '✓' : chainStatus === 'DISCREPANCY' ? '!' : '?' }}</div>
              <div class="cr-txt">
                <div class="cr-title">{{ chainOk ? '后端验真通过' : chainStatus === 'DISCREPANCY' ? '后端检测到存证异常' : '后端未返回明确验真结论' }}</div>
                <div class="cr-sub">结论与哈希直接来自 /api/v1/public/verify/{token}，前端不进行本地派生验链或篡改模拟。</div>
              </div>
            </div>
          </div>
        </section>
      </template>

      <el-empty v-else-if="!loading" description="暂无验真数据" />
    </main>

    <footer class="vp-foot">© 2026 黔能碳溯 · 验真结果由后端公开接口返回</footer>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import QrcodeVue from 'qrcode.vue'
import request from '@/utils/request'
import { publicOrigin, isLocalOrigin } from '@/utils/publicUrl'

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
    loadError.value = '缺少验真令牌'
    return
  }
  loading.value = true
  try {
    const response: any = await request.get('/v1/public/verify/' + encodeURIComponent(token.value))
    const data = response?.data
    if (response?.code !== 0 || !data) throw new Error(response?.msg || '后端未返回验真结果')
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
    if (!passport.value) throw new Error('后端未返回护照信息')
  } catch (error: any) {
    passport.value = null
    scopes.value = []
    loadError.value = '验真接口加载失败：' + (error?.message || '请稍后重试')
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
.pp-sub { font-size: 12px; color: #667d7a; letter-spacing: 2px; margin: 6px 0 22px; }
.pp-kv { border-top: 1px solid #dbeae4; }
.pp-row { display: flex; justify-content: space-between; gap: 12px; padding: 9.5px 0; border-bottom: 1px dashed #d6e6e0; font-size: 13px;
  label { color: #729089; white-space: nowrap; }
  b { text-align: right; font-variant-numeric: tabular-nums; color: #17332e; }
  b.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12.5px; }
  b.pp-carbon { color: #009c6d; font-size: 18px; } }
.pp-qr { margin-top: 20px; display: flex; align-items: center; gap: 14px; }
.qr-svg { border-radius: 10px; background: #fff; }
.pp-qr-t { font-size: 13px; font-weight: 700; color: #063b31; letter-spacing: 2px; }
.pp-qr-s { font-size: 11px; color: #7c948e; margin-top: 4px; font-family: ui-monospace, Consolas, monospace; }
.pp-qr-hint { margin-top: 6px; font-size: 10.5px; color: #7c948e; }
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
.si-val i { font-style: normal; font-size: 10.5px; color: #6686a3; }
.si-pct { width: 46px; text-align: right; color: #7ee7c4; font-weight: 700; }
.total-row { margin-top: 16px; padding: 13px 16px; border-radius: 12px; display: flex; justify-content: space-between; align-items: center; gap: 12px; background: linear-gradient(90deg, rgba(0,181,129,0.16), rgba(0,209,255,0.08)); border: 1px solid rgba(0,209,255,0.25);
  span { font-size: 12px; color: #9cc9bb; }
  b { font-size: 16px; color: #4ce6b8; text-align: right; } }
.chain-desc :deep(.el-descriptions__label) { color: #8fb3d4; }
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
.vp-foot { position: relative; z-index: 2; margin-top: 38px; text-align: center; font-size: 11px; letter-spacing: 2px; color: #3d5474; }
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
</style>
