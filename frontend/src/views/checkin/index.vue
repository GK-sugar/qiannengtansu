<template>
  <div class="ci-page">
    <div class="ci-aurora a"></div>
    <div class="ci-aurora b"></div>

    <div class="ci-shell">
      <div class="ci-head">
        <img src="@/assets/logo/logo-mark.svg" class="ci-logo" alt="黔能碳溯" />
        <div class="ci-head-txt">
          <div class="ci-head-title">移动执法 · H5 打卡</div>
          <div class="ci-head-sub">QNCT · MOBILE ENFORCEMENT CHECK-IN</div>
        </div>
      </div>

      <el-result v-if="taskError" icon="error" title="核查任务加载失败" :sub-title="taskError" class="task-error" />
      <el-empty v-else-if="!task && !loading" description="未找到核查任务" />

      <template v-if="task">
        <div class="ci-task">
          <div class="ct-row"><label>核查任务</label><b class="mono">{{ task.taskNo }}</b></div>
          <div class="ct-row"><label>核查事项</label><b>{{ task.title || '—' }}</b></div>
          <div class="ct-row"><label>被核查企业</label><b>{{ task.company }}</b></div>
          <div class="ct-row"><label>核查点坐标</label><b class="mono">{{ task.lat.toFixed(5) }}, {{ task.lng.toFixed(5) }}</b></div>
          <div class="ct-row"><label>有效半径</label><b>≤ {{ task.radius }} m（现场核验）</b></div>
          <div class="ct-row"><label>核查时段</label><b>{{ task.time || '—' }}</b></div>
        </div>

        <div class="ci-card">
          <div class="ci-step"><i>1</i>现场定位（浏览器 Geolocation）</div>
          <div class="loc-row">
            <div class="loc-info">
              <div class="li-coords mono">{{ loc ? loc.lat.toFixed(6) + ', ' + loc.lng.toFixed(6) : '—' }}</div>
              <div class="li-state" :class="locState">
                <i class="pulse-dot"></i>{{ locStateText }}
              </div>
            </div>
            <el-button type="primary" round :loading="locating" @click="locate">重新定位</el-button>
          </div>
          <div v-if="locState === 'denied'" class="loc-error">无法获取真实 GPS 坐标，不能使用模拟坐标或本地成功回执。</div>
        </div>

        <div class="ci-card">
          <div class="ci-step"><i>2</i>离场判定（F9 · Haversine 球面距离）</div>
          <div class="radar-box">
            <svg viewBox="0 0 280 212" class="radar">
              <circle cx="140" cy="106" :r="task.radius * rpx" fill="rgba(0,181,129,0.10)" stroke="rgba(0,230,162,0.4)" stroke-width="1.2" stroke-dasharray="5 4" />
              <circle cx="140" cy="106" :r="task.radius * 2 * rpx" fill="none" stroke="rgba(0,209,255,0.18)" stroke-width="1" />
              <circle cx="140" cy="106" :r="task.radius * 3 * rpx" fill="none" stroke="rgba(0,209,255,0.10)" stroke-width="1" />
              <line x1="140" y1="106" :x2="ux" :y2="uy" stroke="rgba(255,255,255,0.32)" stroke-width="1.4" stroke-dasharray="4 4" />
              <circle cx="140" cy="106" r="7" fill="#00d1ff" />
              <text x="140" y="34" text-anchor="middle" fill="#8fb3d4" font-size="10">核查点</text>
              <template v-if="loc">
                <circle :cx="ux" :cy="uy" r="8" :fill="inRange ? '#00e6a2' : '#ff4d3c'" />
                <text :x="ux" :y="uy - 16" text-anchor="middle" :fill="inRange ? '#63e6b4' : '#ff8d80'" font-size="10">执法员</text>
              </template>
            </svg>
            <div class="radar-meta">
              <div class="rm-dist">
                <span>实际距离</span>
                <b :class="dist == null ? '' : inRange ? 'ok' : 'bad'">{{ dist == null ? '—' : dist.toFixed(1) }} m</b>
              </div>
              <div class="rm-formula mono">d = 2R·arcsin(√(sin²(Δφ/2) + cosφ₁·cosφ₂·sin²(Δλ/2)))</div>
              <div class="rm-remark">R = 6 371 km ｜ φ=纬度 λ=经度</div>
            </div>
          </div>
          <div class="verdict" :class="verdictClass">
            <div class="vd-icon">{{ locState === 'ok' ? inRange ? '✓' : '✕' : '?' }}</div>
            <div>
              <div class="vd-title">{{ verdictTitle }}</div>
              <div class="vd-sub" v-if="locState === 'ok'">距离核查点 {{ dist?.toFixed(1) }} m，有效半径 {{ task.radius }} m</div>
              <div class="vd-sub" v-else>完成真实 GPS 定位后才可提交打卡</div>
            </div>
          </div>
        </div>

        <div class="ci-card">
          <div class="ci-step"><i>3</i>现场照片（调用相机 / 相册）</div>
          <div class="cam-zone">
            <label class="cam-btn" :class="{ has: !!photo }">
              <input type="file" accept="image/*" capture="environment" class="cam-input" @change="onPhoto" />
              <template v-if="photo">
                <img :src="photo" class="cam-preview" alt="现场照片" />
                <span class="cam-overlay">点击更换照片</span>
              </template>
              <template v-else>
                <div class="cam-plus">+</div>
                <div class="cam-tip">拍摄核查点现场实况照片</div>
                <div class="cam-tip2">照片与 GPS 坐标提交至后端核查打卡接口</div>
              </template>
            </label>
          </div>
        </div>

        <div class="ci-submit">
          <el-button type="primary" size="large" round class="ci-submit-btn" :loading="submitting" :disabled="!photoBase64 || locState !== 'ok' || taskEnded" @click="submit">提交打卡记录</el-button>
          <div class="ci-submit-hint">{{ submitHint }}</div>
        </div>
      </template>

      <el-dialog v-model="doneVisible" title="打卡回执" width="92%" class="ci-dialog" :show-close="false">
        <div class="receipt">
          <div class="rc-title">{{ doneResult?.pass ? '打卡成功 · 在场有效' : '打卡已记录 · 状态异常' }}</div>
          <div class="rc-grid">
            <span>任务编号</span><b class="mono">{{ task?.taskNo }}</b>
            <span>打卡状态</span><b :class="doneResult?.pass ? 'rc-ok' : 'rc-bad'">{{ checkinStatusText }}</b>
            <span>坐标快照</span><b class="mono">{{ loc ? loc.lat.toFixed(6) + ', ' + loc.lng.toFixed(6) : '—' }}</b>
            <span>打卡时间</span><b class="mono">{{ doneTime }}</b>
            <span>后端记录号</span><b class="mono">{{ doneResult?.id ?? '—' }}</b>
            <span>后端距离</span><b class="mono">{{ doneResult?.distanceM ?? '—' }} m</b>
          </div>
        </div>
        <template #footer><el-button type="primary" round style="width:100%" @click="doneVisible = false">完成</el-button></template>
      </el-dialog>
    </div>

    <div class="ci-foot">黔能碳溯 · 核查执法 H5 · 定位数据仅用于任务核验</div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'

interface Task {
  id?: number
  taskNo: string
  title: string
  company: string
  lat: number
  lng: number
  radius: number
  time: string
  status?: string
}
interface LocationFix { lat: number; lng: number; accuracy: number }
interface CheckinResult { id?: number; pass?: boolean; status?: string; distanceM?: number; checkinTime?: string; [key: string]: unknown }

const route = useRoute()
const task = ref<Task | null>(null)
const loading = ref(false)
const taskError = ref('')
const locating = ref(false)
const locState = ref<'none' | 'ok' | 'denied'>('none')
const loc = ref<LocationFix | null>(null)
const photo = ref('')
const photoBase64 = ref('')
const submitting = ref(false)
const doneVisible = ref(false)
const doneResult = ref<CheckinResult | null>(null)

const locStateText = computed(() => ({ none: '尚未定位', ok: 'GPS 定位成功', denied: '定位失败，请检查位置权限' }[locState.value]))
const rpx = computed(() => 92 / Math.max(task.value?.radius ?? 1, 1))
const ux = computed(() => loc.value && task.value ? 140 + ((loc.value.lng - task.value.lng) * 111320 * Math.cos(task.value.lat * Math.PI / 180) * rpx.value) : 140)
const uy = computed(() => loc.value && task.value ? 106 - ((loc.value.lat - task.value.lat) * 110574 * rpx.value) : 106)
const dist = computed(() => {
  if (!loc.value || !task.value) return null
  return haversine(loc.value.lat, loc.value.lng, task.value.lat, task.value.lng)
})
const inRange = computed(() => locState.value === 'ok' && dist.value != null && dist.value <= (task.value?.radius ?? 0))
const verdictClass = computed(() => locState.value === 'none' ? 'idle' : locState.value === 'denied' ? 'bad' : inRange.value ? 'ok' : 'bad')
const verdictTitle = computed(() => locState.value === 'none' ? '尚未定位' : locState.value === 'denied' ? '无法获取真实位置' : inRange.value ? '在场有效 · 可正常打卡' : '超出半径 · 将记录离场异常')
const taskEnded = computed(() => ['DONE', 'CANCELED', '已完成', '已取消'].includes(task.value?.status ?? ''))
const submitHint = computed(() => {
  if (taskEnded.value) return '任务已结束，不能继续打卡'
  if (locState.value !== 'ok') return '需先完成真实 GPS 定位'
  if (!photoBase64.value) return '需先拍摄现场照片'
  return '坐标与照片将提交后端核验'
})
const doneTime = computed(() => doneResult.value?.checkinTime ? String(doneResult.value.checkinTime).slice(0, 19).replace('T', ' ') : '')
const checkinStatusText = computed(() => ({ VALID: '在场有效', OFFSITE: '离场异常', ABNORMAL: '定位异常' }[doneResult.value?.status ?? ''] ?? doneResult.value?.status ?? '—'))

function haversine(lat1: number, lng1: number, lat2: number, lng2: number): number {
  const toRad = (value: number) => value * Math.PI / 180
  const dLat = toRad(lat2 - lat1)
  const dLng = toRad(lng2 - lng1)
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(lat1)) * Math.cos(toRad(lat2)) * Math.sin(dLng / 2) ** 2
  return 2 * 6371 * 1000 * Math.asin(Math.sqrt(a))
}

function formatTime(value: unknown) {
  if (!value) return ''
  return String(value).slice(0, 16).replace('T', ' ')
}

function mapTask(row: any): Task | null {
  const lat = Number(row?.lat)
  const lng = Number(row?.lng)
  const id = row?.id == null ? undefined : Number(row.id)
  const taskNo = String(row?.taskNo ?? row?.task_no ?? '')
  if (!taskNo || !Number.isFinite(lat) || !Number.isFinite(lng) || lat === 0 || lng === 0) return null
  const radius = Number(row?.radiusM ?? row?.radius_m ?? 200)
  return {
    id,
    taskNo,
    title: String(row?.title ?? ''),
    company: String(row?.org ?? row?.companyName ?? row?.company ?? ''),
    lat,
    lng,
    radius: Number.isFinite(radius) && radius > 0 ? radius : 200,
    time: row?.planStart || row?.planEnd ? `${formatTime(row.planStart)} ~ ${formatTime(row.planEnd)}` : '',
    status: row?.status ? String(row.status) : undefined
  }
}

async function loadTask() {
  loading.value = true
  taskError.value = ''
  task.value = null
  loc.value = null
  locState.value = 'none'
  try {
    const raw = String(route.params.taskId || '')
    if (!raw) throw new Error('缺少任务 ID')
    let row: any = null
    if (/^\d+$/.test(raw)) {
      const res: any = await request.get('/v1/gov/inspection/' + raw)
      row = res?.data
    } else {
      const res: any = await request.get('/v1/gov/inspection/tasks', { params: { page: 1, size: 100 } })
      const records = Array.isArray(res?.data?.records) ? res.data.records : []
      row = records.find((item: any) => String(item.taskNo ?? item.task_no ?? '').toLowerCase() === raw.toLowerCase())
    }
    task.value = mapTask(row)
    if (!task.value) throw new Error('任务不存在或缺少有效核查点坐标')
    locate()
  } catch (e: any) {
    taskError.value = e?.message || '核查任务加载失败，请稍后重试'
  } finally {
    loading.value = false
  }
}

function locate() {
  if (!task.value || locating.value) return
  locating.value = true
  locState.value = 'none'
  loc.value = null
  if (!('geolocation' in navigator)) {
    locating.value = false
    locState.value = 'denied'
    ElMessage.error('当前设备不支持 Geolocation，无法获取真实定位')
    return
  }
  navigator.geolocation.getCurrentPosition(
    position => {
      const lat = position.coords.latitude
      const lng = position.coords.longitude
      if (!Number.isFinite(lat) || !Number.isFinite(lng)) {
        locating.value = false
        locState.value = 'denied'
        ElMessage.error('GPS 返回了无效坐标')
        return
      }
      loc.value = { lat, lng, accuracy: position.coords.accuracy ?? 0 }
      locState.value = 'ok'
      locating.value = false
      ElMessage.success('定位成功：' + lat.toFixed(5) + ', ' + lng.toFixed(5))
    },
    error => {
      locating.value = false
      locState.value = 'denied'
      const message = error.code === 1 ? '定位权限被拒绝，请允许访问位置后重试' : error.code === 3 ? '定位超时，请重试' : '暂时无法获取 GPS 位置，请检查设备定位设置'
      ElMessage.error(message)
    },
    { enableHighAccuracy: true, timeout: 10000, maximumAge: 10000 }
  )
}

function onPhoto(event: Event) {
  const file = (event.target as HTMLInputElement).files?.[0]
  if (!file) return
  if (!file.type.startsWith('image/')) {
    ElMessage.error('请选择图片文件')
    return
  }
  const reader = new FileReader()
  reader.onload = () => {
    photoBase64.value = String(reader.result || '')
    photo.value = photoBase64.value
  }
  reader.onerror = () => ElMessage.error('照片读取失败，请重试')
  reader.readAsDataURL(file)
}

async function submit() {
  if (!task.value || !loc.value || locState.value !== 'ok' || !photoBase64.value || taskEnded.value) return
  submitting.value = true
  try {
    const res: any = await request.post('/v1/gov/checkin/submit', {
      taskId: task.value.id,
      lat: loc.value.lat,
      lng: loc.value.lng,
      accuracy: loc.value.accuracy,
      photo: photoBase64.value,
      deviceInfo: navigator.userAgent
    })
    if (res?.code !== 0 || !res?.data || (!res.data.id && !res.data.status)) throw new Error(res?.message || '后端未返回有效打卡回执')
    doneResult.value = res.data
    doneVisible.value = true
  } catch (e: any) {
    ElMessage.error('打卡提交失败：' + (e?.message || '请稍后重试'))
  } finally {
    submitting.value = false
  }
}

onMounted(loadTask)
watch(() => route.params.taskId, loadTask)
</script>

<style scoped lang="scss">
.ci-page { position: relative; min-height: 100vh; padding: 18px 0 30px; color: #dce8f5; -webkit-tap-highlight-color: transparent;
  background: radial-gradient(800px 500px at 20% -12%, #0c3150 0%, transparent 55%), radial-gradient(700px 480px at 110% 112%, #064033 0%, transparent 55%), linear-gradient(165deg, #071322 0%, #081a2e 55%, #05101f 100%); }
.ci-aurora { position: fixed; border-radius: 50%; filter: blur(80px); opacity: 0.3; pointer-events: none;
  &.a { width: 420px; height: 420px; left: -120px; top: -100px; background: radial-gradient(circle, #00b581, transparent 65%); }
  &.b { width: 380px; height: 380px; right: -100px; bottom: -60px; background: radial-gradient(circle, #00d1ff, transparent 65%); } }
.ci-shell { position: relative; width: min(480px, 94vw); margin: 0 auto; display: flex; flex-direction: column; gap: 14px; }
.ci-head { display: flex; align-items: center; gap: 12px; padding: 4px 4px 8px; }
.ci-logo { width: 42px; height: 42px; }
.ci-head-title { font-size: 19px; font-weight: 800; letter-spacing: 1.5px; }
.ci-head-sub { font-size: 9.5px; letter-spacing: 2.5px; color: #5b7c9c; margin-top: 3px; }
.task-error { margin: 30px 0; }
.ci-task { border-radius: 16px; padding: 14px 18px; background: linear-gradient(120deg, rgba(0,181,129,0.16), rgba(0,209,255,0.07)); border: 1px solid rgba(0,209,255,0.28); }
.ct-row { display: flex; justify-content: space-between; gap: 10px; padding: 4.5px 0; font-size: 12.5px;
  label { color: #7fa3bd; }
  b { text-align: right; font-weight: 600; } }
.ci-card { border-radius: 16px; padding: 18px; background: rgba(10,30,50,0.68); border: 1px solid rgba(120,190,255,0.14); backdrop-filter: blur(14px); }
.ci-step { display: flex; align-items: center; gap: 9px; font-size: 14.5px; font-weight: 700; margin-bottom: 14px;
  i { font-style: normal; width: 24px; height: 24px; border-radius: 8px; display: grid; place-items: center; font-size: 13px; background: linear-gradient(135deg, #00b581, #00d1ff); color: #05231d; } }
.loc-row { display: flex; justify-content: space-between; align-items: center; gap: 12px; }
.loc-info { min-width: 0; }
.li-coords { font-size: 14px; color: #4ce6b8; word-break: break-all; }
.li-state { margin-top: 6px; font-size: 11.5px; display: flex; align-items: center; gap: 6px; }
.pulse-dot { width: 7px; height: 7px; border-radius: 50%; background: #ffb020; }
.li-state.ok .pulse-dot { background: #00e6a2; }
.li-state.denied .pulse-dot { background: #ff4d3c; }
.loc-error { margin-top: 12px; color: #ff9c8f; font-size: 11px; line-height: 1.6; }
.radar-box { display: grid; grid-template-columns: auto 1fr; gap: 14px; align-items: center; }
.radar { display: block; border-radius: 12px; background: rgba(0,0,0,0.25); border: 1px solid rgba(120,190,255,0.12); }
.rm-dist { display: flex; align-items: baseline; gap: 10px;
  span { font-size: 12px; color: #7fa3bd; }
  b { font-size: 30px; font-weight: 800; &.ok { color: #4ce6b8; } &.bad { color: #ff7060; } } }
.rm-formula { margin-top: 10px; font-size: 10px; color: #5f8aad; line-height: 1.6; word-break: break-all; }
.rm-remark { font-size: 10px; color: #4a6a8a; margin-top: 4px; }
.verdict { margin-top: 14px; border-radius: 12px; padding: 12px 14px; display: flex; gap: 12px; align-items: center;
  &.idle { background: rgba(255,176,32,0.08); border: 1px solid rgba(255,176,32,0.3); }
  &.ok { background: rgba(0,181,129,0.12); border: 1px solid rgba(0,230,162,0.35); }
  &.bad { background: rgba(255,77,60,0.12); border: 1px solid rgba(255,100,82,0.4); } }
.vd-icon { width: 34px; height: 34px; border-radius: 50%; display: grid; place-items: center; font-size: 17px; font-weight: 800; flex-shrink: 0; background: #ffb020; color: #05231d; }
.ok .vd-icon { background: #00e6a2; }
.bad .vd-icon { background: #ff4d3c; color: #fff; }
.vd-title { font-size: 13.5px; font-weight: 700; }
.vd-sub { margin-top: 3px; font-size: 10.5px; color: #7f9cba; }
.cam-zone { display: flex; justify-content: center; }
.cam-btn { position: relative; display: grid; place-items: center; width: 100%; min-height: 210px; border-radius: 14px; cursor: pointer; border: 1.6px dashed rgba(0,209,255,0.35); background: rgba(0,0,0,0.25); overflow: hidden;
  &.has { border-style: solid; border-color: rgba(0,230,162,0.5); } }
.cam-input { display: none; }
.cam-plus { width: 52px; height: 52px; border-radius: 50%; display: grid; place-items: center; font-size: 30px; color: #00e6a2; background: rgba(0,181,129,0.14); }
.cam-tip { margin-top: 12px; font-size: 13.5px; color: #bcd4e8; }
.cam-tip2 { margin-top: 6px; font-size: 10.5px; color: #5c7c9d; }
.cam-preview { width: 100%; display: block; }
.cam-overlay { position: absolute; inset: 0; display: grid; place-items: center; background: rgba(5,16,31,0.55); color: #8fe3ca; font-size: 13px; opacity: 0; }
.cam-btn:hover .cam-overlay { opacity: 1; }
.ci-submit { text-align: center; padding: 4px 0 8px; }
.ci-submit-btn { width: 100%; height: 50px; font-size: 16px; letter-spacing: 6px; border: none; background: linear-gradient(120deg, #00b581, #00c9a7 55%, #00d1ff); }
.ci-submit-hint { margin-top: 8px; font-size: 11px; color: #6b89a8; }
.receipt { text-align: center; padding: 8px 0 6px; }
.rc-title { font-size: 17px; font-weight: 800; letter-spacing: 2px; color: #0e3b32; margin: 8px 0 14px; }
.rc-grid { display: grid; grid-template-columns: auto 1fr; gap: 8px 14px; text-align: left; font-size: 12.5px; border-radius: 12px; background: #f3f8f6; padding: 14px 16px;
  span { color: #6d8a82; }
  b { text-align: right; color: #17332e; font-weight: 600; word-break: break-all; }
  b.rc-ok { color: #009c6d; }
  b.rc-bad { color: #e04635; } }
.ci-foot { position: relative; margin-top: 18px; text-align: center; font-size: 10.5px; letter-spacing: 1.5px; color: #3d5474; }
.mono { font-family: ui-monospace, Consolas, monospace; }
@media (max-width: 420px) { .radar-box { grid-template-columns: 1fr; } .radar { margin: 0 auto; } }
</style>
