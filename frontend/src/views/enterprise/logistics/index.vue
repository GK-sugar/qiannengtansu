<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">物流追踪</div>
      <div class="sub">基于高德驾车路径规划的真实道路轨迹：只展示已入库的真实运单和真实道路折线，不使用直线、贝塞尔曲线或演示数据；里程按 F4 折算范围三排放。</div>
    </div>

    <!-- 运单跟踪 -->
    <div class="page-card track-card">
      <div class="track-head">
        <div class="th-left">
          <div class="waybill">
            <span class="wb-label">运单号</span>
            <span class="wb-no">{{ waybill || '未保存运单' }}</span>
            <el-button link class="copy-btn" :disabled="!waybill" @click="copyWaybill"><el-icon><CopyDocument /></el-icon></el-button>
          </div>
          <div class="th-meta">
            <el-tag round size="small" effect="dark" class="plate-tag">{{ form.plate || '未填车牌' }}</el-tag>
            <span class="route">{{ form.from }} → {{ form.to }}</span>
            <span class="sep">·</span>
            <span class="eta">{{ etaText }}</span>
          </div>
        </div>
        <div class="th-status" :class="statusKey">
          <span class="dot"></span>{{ statusText }}
        </div>
      </div>

      <!-- 状态步：只按真实运单状态点亮，不编造节点事件 -->
      <div class="steps">
        <div v-for="(s, i) in steps" :key="s" class="step" :class="stepState(i)">
          <div class="step-node">
            <el-icon v-if="stepState(i) === 'done'"><Check /></el-icon>
            <span v-else class="step-idx">{{ i + 1 }}</span>
          </div>
          <div class="step-label">{{ s }}</div>
          <div v-if="i < steps.length - 1" class="step-line" :class="{ on: stepState(i) === 'done' }"></div>
        </div>
      </div>

      <div class="track-body">
        <!-- 节点时间线：只显示数据库里真实存在的创建/发车/到达时间 -->
        <div class="timeline-wrap">
          <div class="tl-title">物流节点</div>
          <div v-if="timelineNodes.length" class="timeline">
            <div v-for="(n, i) in timelineNodes" :key="i" class="tl-item" :class="n.state">
              <div class="tl-rail">
                <span class="tl-dot"><el-icon v-if="n.state === 'done'"><Check /></el-icon></span>
                <span v-if="i < timelineNodes.length - 1" class="tl-line"></span>
              </div>
              <div class="tl-content">
                <div class="tl-head">
                  <span class="tl-city">{{ n.city }}</span>
                  <span class="tl-time">{{ n.timeText }}</span>
                </div>
                <div class="tl-desc">{{ n.desc }}</div>
              </div>
            </div>
          </div>
          <div v-else class="tl-empty">暂无真实节点记录</div>
        </div>

        <!-- 地图 -->
        <div class="map-wrap">
          <div class="map-head">
            <el-tag round size="small" :type="mapMode === 'amap' ? 'success' : 'info'">
              {{ mapMode === 'amap' ? '高德地图 · 真实道路' : '真实轨迹 · 离线投影' }}
            </el-tag>
            <div class="map-actions">
              <span class="map-tip">{{ mapTip }}</span>
              <el-button size="small" :disabled="!selectedRoute || selectedRoute.length < 2" @click="startProgress()">轨迹回放</el-button>
            </div>
          </div>
          <div ref="mapBox" class="map-box">
            <div ref="amapBox" v-show="mapMode === 'amap'" class="amap-box"></div>
            <canvas ref="trackCanvas" v-show="mapMode === 'canvas'" class="track-canvas"></canvas>
            <div class="map-hud">
              <div class="hud-title">轨迹回放 · {{ form.plate || '未填车牌' }}</div>
              <div class="hud-miles">{{ Math.round(travelKm) }} / {{ planned.mileage }} km</div>
              <div class="hud-bar"><span :style="{ width: (progress * 100) + '%' }"></span></div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="logi-grid">
      <!-- 登记 -->
      <div class="page-card">
        <div class="page-card-title"><h3>运输任务登记</h3></div>
        <el-form label-width="90px" label-position="left">
          <el-form-item label="车牌号"><el-input v-model="form.plate" placeholder="请输入真实车牌号" /></el-form-item>
          <el-form-item label="起点">
            <el-select v-model="form.from" style="width: 100%">
              <el-option v-for="c in cities" :key="c.name" :label="c.name" :value="c.name" />
            </el-select>
          </el-form-item>
          <el-form-item label="终点">
            <el-select v-model="form.to" style="width: 100%">
              <el-option v-for="c in cities" :key="c.name" :label="c.name" :value="c.name" />
            </el-select>
          </el-form-item>
          <el-form-item label="路线偏好">
            <el-select v-model="strategy" style="width: 100%">
              <el-option :value="0" label="速度优先" />
              <el-option :value="2" label="距离优先" />
              <el-option :value="4" label="躲避拥堵" />
              <el-option :value="1" label="费用优先（少收费）" />
            </el-select>
          </el-form-item>
          <el-form-item label="货物 / 载重">
            <el-input-number v-model="form.weight" :min="1" :max="200" style="width: 60%" controls-position="right" />
            <span class="unit">t</span>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="planning" @click="onPlan">规划真实路线</el-button>
            <el-button class="ghost-btn" :loading="saving" :disabled="!selectedRoute" @click="onSave">存为运输记录</el-button>
          </el-form-item>
        </el-form>
        <el-alert v-if="planned.error" :title="planned.error" type="error" show-icon :closable="false" class="plan-error" />
        <el-divider />
        <div class="result-block">
          <div class="rb-row"><span>道路里程</span><b>{{ planned.mileage || '—' }} km</b></div>
          <div class="rb-row"><span>预计耗时</span><b>{{ planned.durationMin ? fmtDuration(planned.durationMin) : '—' }}</b></div>
          <div class="rb-row"><span>周转量</span><b>{{ planned.turnover || '—' }} t·km</b></div>
          <div class="rb-row"><span>范围三排放（F4）</span><b class="green">{{ planned.emission || '—' }} tCO₂e</b></div>
          <div class="rb-row"><span>轨迹点</span><b>{{ planned.points || '—' }} 个</b></div>
          <div class="rb-row"><span>轨迹来源</span><b class="green">{{ planned.source === 'amap-driving' ? '高德真实道路' : '—' }}</b></div>
        </div>
      </div>

      <!-- 历史 -->
      <div class="page-card">
        <div class="page-card-title">
          <h3>近期真实运输轨迹</h3>
          <el-radio-group v-model="histFilter" size="small">
            <el-radio-button value="all">全部</el-radio-button>
            <el-radio-button value="在途">在途</el-radio-button>
            <el-radio-button value="已完成">已完成</el-radio-button>
          </el-radio-group>
        </div>
        <div class="hist-scroll">
          <el-table :data="filteredTracks" size="small" highlight-current-row empty-text="暂无真实运输记录" @row-click="onRowClick">
            <el-table-column prop="plate" label="车牌" width="88" />
            <el-table-column prop="route" label="路线" min-width="100" />
            <el-table-column prop="mileage" label="里程(km)" width="78" align="right" />
            <el-table-column label="排放(tCO₂e)" width="94" align="right">
              <template #default="{ row }"><span class="em-cell">{{ row.emission ?? '—' }}</span></template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="68">
              <template #default="{ row }">
                <el-tag size="small" :type="row.status === '已完成' ? 'success' : 'warning'" round>{{ row.status }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column prop="time" label="时间" width="118" />
          </el-table>
        </div>
        <div class="hist-tip">{{ loadError || '仅显示已入库的真实运单；点击任意运单可回看其真实道路轨迹' }}</div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Check, CopyDocument } from '@element-plus/icons-vue'
import request from '@/utils/request'

const amapKey = import.meta.env.VITE_AMAP_JS_KEY || ''
const mapMode = ref<'canvas' | 'amap'>('canvas')
const mapTip = ref(amapKey ? '正在加载高德真实底图…' : '未配置高德 JS Key，使用真实轨迹离线投影')

const cities = [
  { name: '贵阳市', lng: 106.63, lat: 26.65 },
  { name: '六盘水市', lng: 104.83, lat: 26.59 },
  { name: '遵义市', lng: 106.93, lat: 27.73 },
  { name: '安顺市', lng: 105.93, lat: 26.25 },
  { name: '毕节市', lng: 105.29, lat: 27.30 },
  { name: '铜仁市', lng: 109.19, lat: 27.72 },
  { name: '黔西南州', lng: 104.90, lat: 25.09 },
  { name: '黔东南州', lng: 107.98, lat: 26.58 },
  { name: '黔南州', lng: 107.52, lat: 26.26 },
  { name: '盘州红果货场', lng: 104.4666, lat: 25.8455 },
  { name: '防城港散货码头', lng: 108.3547, lat: 21.6868 },
  { name: '钦州港集装箱码头', lng: 108.6225, lat: 21.7077 },
  { name: '北海港', lng: 109.105, lat: 21.475 },
  { name: '湛江港', lng: 110.40, lat: 21.18 },
  { name: '广州港', lng: 113.60, lat: 23.10 },
  { name: '深圳盐田港', lng: 114.25, lat: 22.57 },
  { name: '宁波舟山港', lng: 121.85, lat: 29.93 },
  { name: '上海洋山港', lng: 122.06, lat: 30.63 }
]

const form = reactive({ plate: '', from: '六盘水市', to: '贵阳市', weight: 32 })
const strategy = ref(0)
const planning = ref(false)
const saving = ref(false)
const planned = reactive({
  mileage: 0,
  durationMin: 0,
  turnover: 0,
  emission: 0,
  points: 0,
  source: '',
  error: ''
})

interface Track {
  id?: number
  tripNo?: string
  plate: string
  route: string
  from: string
  to: string
  mileage: number
  emission: number | null
  time: string
  status: '在途' | '已完成'
  transportMode?: string
  startLng?: number
  startLat?: number
  endLng?: number
  endLat?: number
  points: [number, number][]
  durationMin?: number
  weightT?: number
  routeSource?: string
  startTime?: string
  arriveTime?: string
  createTime?: string
}

const tracks = ref<Track[]>([])
const selectedTrack = ref<Track | null>(null)
const selectedRoute = ref<[number, number][] | null>(null)
const histFilter = ref<'all' | '在途' | '已完成'>('all')
const loadError = ref('')
const filteredTracks = computed(() => histFilter.value === 'all' ? tracks.value : tracks.value.filter(t => t.status === histFilter.value))

function normPoints(raw: any): [number, number][] {
  if (!Array.isArray(raw)) return []
  const out: [number, number][] = []
  for (const p of raw) {
    let lng: number, lat: number
    if (Array.isArray(p)) {
      lng = Number(p[0]); lat = Number(p[1])
    } else if (p && typeof p === 'object') {
      lng = Number(p.lng); lat = Number(p.lat)
    } else continue
    if (!Number.isFinite(lng) || !Number.isFinite(lat)) continue
    if (lng < -180 || lng > 180 || lat < -90 || lat > 90) continue
    const last = out[out.length - 1]
    if (last && Math.abs(last[0] - lng) < 1e-7 && Math.abs(last[1] - lat) < 1e-7) continue
    out.push([lng, lat])
  }
  return out
}

function apiToTrack(t: any): Track {
  const routeMeta: any = t.route && !Array.isArray(t.route) ? t.route : {}
  const points = normPoints(Array.isArray(t.route) ? t.route : routeMeta.points)
  const mileage = Number(t.km ?? routeMeta.distanceKm ?? 0)
  const weightT = Number(t.weightT ?? routeMeta.weightT ?? 0)
  const rawEmission = Number(t.emissionT ?? routeMeta.emissionT)
  const emission = Number.isFinite(rawEmission)
    ? rawEmission
    : (mileage > 0 && weightT > 0 ? +(mileage * weightT * 0.062 / 1000).toFixed(4) : null)
  return {
    id: t.id,
    tripNo: t.tripNo,
    plate: t.plate || '',
    route: `${t.from || '—'} → ${t.to || '—'}`,
    from: t.from || '',
    to: t.to || '',
    mileage,
    emission,
    time: String(t.arriveTime || t.startTime || t.createTime || '').slice(0, 16).replace('T', ' '),
    status: t.statusCode === 'ARRIVED' ? '已完成' : '在途',
    transportMode: t.transportMode || '',
    startLng: Number(t.startLng),
    startLat: Number(t.startLat),
    endLng: Number(t.endLng),
    endLat: Number(t.endLat),
    points,
    durationMin: Number(t.durationMin ?? routeMeta.durationMin ?? 0),
    weightT,
    routeSource: String(t.routeSource ?? routeMeta.source ?? (points.length >= 2 ? 'recorded' : '')),
    startTime: t.startTime || '',
    arriveTime: t.arriveTime || '',
    createTime: t.createTime || ''
  }
}

async function loadTrips(selectFirst = false): Promise<boolean> {
  loadError.value = ''
  try {
    const r: any = await request.get('/v1/enterprise/logistics/trips')
    const list = Array.isArray(r?.data) ? r.data : []
    tracks.value = list.map(apiToTrack)
    if (selectFirst && tracks.value.length) loadTrack(tracks.value[0], true)
    return tracks.value.length > 0
  } catch (e: any) {
    tracks.value = []
    selectedTrack.value = null
    selectedRoute.value = null
    loadError.value = e?.message || '运输记录加载失败'
    return false
  }
}

// ---------- 真实运单状态 ----------
const steps = ['运单创建', '运输中', '已到达']
const waybill = ref('')
const progress = ref(0)
const replaying = ref(false)
let progTimer = 0

const travelKm = computed(() => planned.mileage * progress.value)
const currentStage = computed(() => {
  if (selectedTrack.value) return selectedTrack.value.status === '已完成' ? 2 : 1
  return planned.mileage > 0 ? 0 : -1
})
const statusText = computed(() => {
  if (selectedTrack.value) return selectedTrack.value.status
  return planned.mileage > 0 ? '已规划·未保存' : '待规划'
})
const statusKey = computed(() => {
  if (selectedTrack.value?.status === '已完成') return 'ok'
  if (selectedTrack.value || planned.mileage > 0) return 'run'
  return ''
})

function stepState(i: number): 'done' | 'active' | 'wait' {
  if (currentStage.value < 0) return 'wait'
  if (currentStage.value === 2) return 'done'
  if (i < currentStage.value) return 'done'
  if (i === currentStage.value) return 'active'
  return 'wait'
}

function fmtDateTime(v?: string): string {
  return v ? String(v).replace('T', ' ').slice(0, 16) : ''
}
function fmtDuration(min?: number): string {
  const m = Math.max(0, Math.round(Number(min) || 0))
  const h = Math.floor(m / 60), r = m % 60
  return h > 0 ? `${h}小时${r}分` : `${r}分钟`
}

const etaText = computed(() => {
  if (selectedTrack.value?.arriveTime) return '已到达 ' + fmtDateTime(selectedTrack.value.arriveTime)
  if (selectedTrack.value && (selectedTrack.value.durationMin || 0) > 0) {
    return '预计耗时 ' + fmtDuration(selectedTrack.value.durationMin)
  }
  if (planned.durationMin > 0) return '预计耗时 ' + fmtDuration(planned.durationMin) + '（高德）'
  return '暂无预计到达时间'
})

const timelineNodes = computed(() => {
  const t = selectedTrack.value
  const nodes: { city: string; timeText: string; desc: string; state: 'done' | 'active' | 'wait' }[] = []
  if (t) {
    if (t.createTime) nodes.push({ city: '运单创建', timeText: fmtDateTime(t.createTime), desc: '运输记录已入库', state: 'done' })
    if (t.startTime) nodes.push({ city: t.from || '起点', timeText: fmtDateTime(t.startTime), desc: `发车 · ${t.transportMode || '公路'}`, state: 'done' })
    if (t.arriveTime) {
      nodes.push({ city: t.to || '终点', timeText: fmtDateTime(t.arriveTime), desc: '到达并签收', state: 'done' })
    } else {
      nodes.push({ city: t.to || '终点', timeText: '在途', desc: '尚无到达时间记录', state: 'active' })
    }
  } else if (planned.mileage > 0) {
    nodes.push({ city: form.from, timeText: '待保存', desc: '已按高德真实道路生成路径，尚未入库', state: 'done' })
    nodes.push({
      city: form.to,
      timeText: planned.durationMin ? `约 ${fmtDuration(planned.durationMin)}` : '—',
      desc: `高德驾车路径 · ${planned.points} 个轨迹点`,
      state: 'active'
    })
  }
  return nodes.reverse()
})

function startProgress(ms = 18000) {
  if (!selectedRoute.value || selectedRoute.value.length < 2) {
    ElMessage.warning('当前没有可回放的真实轨迹')
    return
  }
  clearInterval(progTimer)
  replaying.value = true
  progress.value = 0
  const t0 = Date.now()
  progTimer = window.setInterval(() => {
    progress.value = Math.min(1, (Date.now() - t0) / ms)
    if (progress.value >= 1) {
      clearInterval(progTimer)
      replaying.value = false
    }
    syncMover()
    if (mapMode.value === 'canvas') drawRoute()
  }, 80)
  redraw()
}

function copyWaybill() {
  const text = waybill.value
  if (!text) return
  const done = () => ElMessage.success('运单号已复制：' + text)
  const fallback = () => {
    const ta = document.createElement('textarea')
    ta.value = text
    ta.style.position = 'fixed'
    ta.style.opacity = '0'
    document.body.appendChild(ta)
    ta.focus()
    ta.select()
    try { document.execCommand('copy') ? done() : ElMessage.warning('复制失败，请手动记录运单号') }
    catch { ElMessage.warning('复制失败，请手动记录运单号') }
    finally { ta.remove() }
  }
  if (navigator.clipboard?.writeText) navigator.clipboard.writeText(text).then(done).catch(fallback)
  else fallback()
}

function loadTrack(row: Track, silent = false) {
  selectedTrack.value = row
  form.plate = row.plate || ''
  form.from = row.from || form.from
  form.to = row.to || form.to
  planned.mileage = row.mileage
  planned.durationMin = row.durationMin || 0
  planned.turnover = row.weightT && row.mileage ? Math.round(row.mileage * row.weightT * 10) / 10 : 0
  planned.emission = row.emission ?? 0
  planned.points = row.points.length
  planned.source = row.routeSource || ''
  planned.error = ''
  selectedRoute.value = row.points.length >= 2 ? row.points : null
  waybill.value = row.tripNo || ''
  progress.value = row.status === '已完成' ? 1 : 0
  replaying.value = false
  clearInterval(progTimer)
  if (!selectedRoute.value) {
    mapTip.value = '该运单没有真实轨迹点，无法绘制路线'
  } else {
    mapTip.value = `真实轨迹 · ${planned.points} 个点 · ${planned.mileage} km`
  }
  redraw()
  if (!silent) ElMessage.success('已加载运单 ' + (waybill.value || ''))
}

function onRowClick(row: Track) {
  loadTrack(row)
}

// ---------- 真实路径规划 ----------
function routeEndpoints(): { a: [number, number]; b: [number, number] } | null {
  const from = cities.find(c => c.name === form.from)
  const to = cities.find(c => c.name === form.to)
  if (from && to) return { a: [from.lng, from.lat], b: [to.lng, to.lat] }
  return null
}

async function onPlan() {
  if (form.from === form.to) {
    ElMessage.warning('起点与终点不能相同')
    return
  }
  const ends = routeEndpoints()
  if (!ends) {
    ElMessage.warning('请选择起点与终点城市')
    return
  }
  planning.value = true
  planned.error = ''
  try {
    const r: any = await request.post('/v1/enterprise/logistics/route', {
      fromLng: ends.a[0],
      fromLat: ends.a[1],
      toLng: ends.b[0],
      toLat: ends.b[1],
      transportMode: '公路',
      strategy: strategy.value
    })
    const data = r?.data || {}
    const points = normPoints(data.points)
    const km = Number(data.distanceKm || 0)
    if (points.length < 2 || !(km > 0)) throw new Error('高德未返回有效道路轨迹')
    selectedTrack.value = null
    selectedRoute.value = points
    planned.mileage = km
    planned.durationMin = Number(data.durationMin || 0)
    planned.turnover = Math.round(km * form.weight * 10) / 10
    planned.emission = +(km * form.weight * 0.062 / 1000).toFixed(4)
    planned.points = points.length
    planned.source = String(data.source || '')
    planned.error = ''
    waybill.value = ''
    progress.value = 0
    replaying.value = false
    clearInterval(progTimer)
    mapTip.value = `高德真实道路 · ${planned.points} 个轨迹点 · ${planned.mileage} km`
    redraw()
    ElMessage.success(`真实路径规划完成：${planned.mileage} km，预计 ${fmtDuration(planned.durationMin)}`)
  } catch (e: any) {
    selectedRoute.value = null
    planned.mileage = 0
    planned.durationMin = 0
    planned.turnover = 0
    planned.emission = 0
    planned.points = 0
    planned.source = ''
    planned.error = e?.message || '真实路径规划失败'
    mapTip.value = planned.error
    redraw()
  } finally {
    planning.value = false
  }
}

async function onSave() {
  if (!form.plate.trim()) {
    ElMessage.warning('请填写真实车牌号')
    return
  }
  if (!selectedRoute.value || selectedRoute.value.length < 2 || planned.mileage <= 0) {
    ElMessage.warning('请先完成真实路径规划')
    return
  }
  const ends = routeEndpoints()
  if (!ends) {
    ElMessage.warning('请选择起点与终点城市')
    return
  }
  saving.value = true
  try {
    const r: any = await request.post('/v1/enterprise/logistics/trips', {
      plateNo: form.plate.trim(),
      transportMode: '公路',
      startName: form.from,
      endName: form.to,
      weightT: form.weight,
      strategy: strategy.value,
      fromLng: ends.a[0],
      fromLat: ends.a[1],
      toLng: ends.b[0],
      toLat: ends.b[1]
    })
    if (r?.code === 0) {
      ElMessage.success('真实运输记录已入库 ' + (r.data?.tripNo || ''))
      await loadTrips(true)
    }
  } catch {
    // request 拦截器已提示后端返回的具体原因
  } finally {
    saving.value = false
  }
}

// ---------- 轨迹投影 / Canvas ----------
const mapBox = ref<HTMLElement>()
const trackCanvas = ref<HTMLCanvasElement>()
let animRaf = 0

function hav(lat1: number, lng1: number, lat2: number, lng2: number): number {
  const R = 6371, toRad = Math.PI / 180
  const dLat = (lat2 - lat1) * toRad, dLng = (lng2 - lng1) * toRad
  const a = Math.sin(dLat / 2) ** 2 + Math.cos(lat1 * toRad) * Math.cos(lat2 * toRad) * Math.sin(dLng / 2) ** 2
  return 2 * R * Math.asin(Math.sqrt(a))
}

const routeMetrics = computed(() => {
  const pts = selectedRoute.value || []
  const cum = new Array(pts.length).fill(0)
  let total = 0
  for (let i = 1; i < pts.length; i++) {
    total += hav(pts[i - 1][1], pts[i - 1][0], pts[i][1], pts[i][0])
    cum[i] = total
  }
  return { cum, total }
})

function pointAtProgress(t: number): [number, number] | null {
  const pts = selectedRoute.value
  if (!pts || !pts.length) return null
  if (pts.length === 1) return pts[0]
  const { cum, total } = routeMetrics.value
  if (total <= 0) return pts[Math.min(pts.length - 1, Math.round(t * (pts.length - 1)))]
  const target = Math.max(0, Math.min(1, t)) * total
  let lo = 0, hi = cum.length - 1
  while (lo < hi) {
    const mid = (lo + hi) >> 1
    if (cum[mid] < target) lo = mid + 1
    else hi = mid
  }
  const i = Math.max(1, lo)
  const seg = cum[i] - cum[i - 1]
  const r = seg > 0 ? (target - cum[i - 1]) / seg : 0
  return [pts[i - 1][0] + (pts[i][0] - pts[i - 1][0]) * r, pts[i - 1][1] + (pts[i][1] - pts[i - 1][1]) * r]
}

function roundRect(ctx: CanvasRenderingContext2D, x: number, y: number, w: number, h: number, r: number) {
  ctx.beginPath()
  ctx.moveTo(x + r, y)
  ctx.arcTo(x + w, y, x + w, y + h, r)
  ctx.arcTo(x + w, y + h, x, y + h, r)
  ctx.arcTo(x, y + h, x, y, r)
  ctx.arcTo(x, y, x + w, y, r)
  ctx.closePath()
}

function drawRoute() {
  const canvas = trackCanvas.value, box = mapBox.value
  if (!canvas || !box) return
  const dpr = Math.min(window.devicePixelRatio || 1, 2)
  canvas.width = box.clientWidth * dpr
  canvas.height = box.clientHeight * dpr
  const ctx = canvas.getContext('2d')!
  ctx.setTransform(dpr, 0, 0, dpr, 0, 0)
  const w = box.clientWidth, h = box.clientHeight
  ctx.clearRect(0, 0, w, h)

  ctx.strokeStyle = 'rgba(140,170,210,0.12)'
  ctx.lineWidth = 1
  for (let x = 0; x < w; x += 34) { ctx.beginPath(); ctx.moveTo(x, 0); ctx.lineTo(x, h); ctx.stroke() }
  for (let y = 0; y < h; y += 34) { ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(w, y); ctx.stroke() }

  const pts = selectedRoute.value
  if (!pts || pts.length < 2) {
    ctx.fillStyle = 'rgba(226,246,255,0.72)'
    ctx.font = '600 14px "PingFang SC", "Microsoft YaHei", sans-serif'
    ctx.textAlign = 'center'
    ctx.fillText('暂无真实轨迹点', w / 2, h / 2)
    ctx.textAlign = 'left'
    return
  }

  let minLng = Infinity, maxLng = -Infinity, minLat = Infinity, maxLat = -Infinity
  for (const p of pts) {
    minLng = Math.min(minLng, p[0]); maxLng = Math.max(maxLng, p[0])
    minLat = Math.min(minLat, p[1]); maxLat = Math.max(maxLat, p[1])
  }
  const padLng = Math.max((maxLng - minLng) * 0.08, 0.02)
  const padLat = Math.max((maxLat - minLat) * 0.10, 0.02)
  minLng -= padLng; maxLng += padLng; minLat -= padLat; maxLat += padLat
  const px = (lng: number) => ((lng - minLng) / (maxLng - minLng)) * w * 0.90 + w * 0.05
  const py = (lat: number) => ((maxLat - lat) / (maxLat - minLat)) * h * 0.84 + h * 0.08

  const stride = Math.max(1, Math.ceil(pts.length / 3000))
  ctx.setLineDash([7, 6])
  ctx.strokeStyle = 'rgba(147,161,181,0.55)'
  ctx.lineWidth = 2
  ctx.beginPath()
  for (let i = 0; i < pts.length; i += stride) {
    const x = px(pts[i][0]), y = py(pts[i][1])
    if (i === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y)
  }
  const last = pts[pts.length - 1]
  ctx.lineTo(px(last[0]), py(last[1]))
  ctx.stroke()
  ctx.setLineDash([])

  const t = progress.value
  const cur = pointAtProgress(t)
  const count = Math.max(0, Math.round(t * (pts.length - 1)))
  if (count > 0 || (t > 0 && cur)) {
    ctx.strokeStyle = '#00b581'
    ctx.lineWidth = 3.5
    ctx.beginPath()
    for (let i = 0; i <= count; i += stride) {
      const x = px(pts[i][0]), y = py(pts[i][1])
      if (i === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y)
    }
    if (cur) ctx.lineTo(px(cur[0]), py(cur[1]))
    ctx.stroke()
  }

  const drawMark = (p: [number, number], text: string, color: string) => {
    const x = px(p[0]), y = py(p[1])
    ctx.shadowColor = color
    ctx.shadowBlur = 10
    ctx.fillStyle = color
    ctx.beginPath(); ctx.arc(x, y, 6, 0, Math.PI * 2); ctx.fill()
    ctx.shadowBlur = 0
    ctx.font = '700 11px "PingFang SC", "Microsoft YaHei", sans-serif'
    const tw = ctx.measureText(text).width
    ctx.fillStyle = 'rgba(4,14,26,0.72)'
    roundRect(ctx, x + 9, y - 19, tw + 8, 15, 5)
    ctx.fill()
    ctx.fillStyle = '#e2f6ff'
    ctx.fillText(text, x + 13, y - 8)
  }
  drawMark(pts[0], '起点', '#00b581')
  drawMark(pts[pts.length - 1], '终点', '#ff6b6b')

  if (cur) {
    const x = px(cur[0]), y = py(cur[1])
    const glow = ctx.createRadialGradient(x, y, 0, x, y, 18)
    glow.addColorStop(0, 'rgba(0,233,180,0.9)')
    glow.addColorStop(1, 'rgba(0,233,180,0)')
    ctx.fillStyle = glow
    ctx.beginPath(); ctx.arc(x, y, 18, 0, Math.PI * 2); ctx.fill()
    ctx.fillStyle = '#fff'
    ctx.beginPath(); ctx.arc(x, y, 4.5, 0, Math.PI * 2); ctx.fill()
  }
  cancelAnimationFrame(animRaf)
}

// ---------- 高德地图 ----------
const amapBox = ref<HTMLElement>()
let amap: any = null, amapLine: any = null, amapDone: any = null, amapMarks: any[] = [], mover: any = null

function routeLngLat(): [number, number][] {
  return selectedRoute.value && selectedRoute.value.length >= 2 ? selectedRoute.value : []
}

function drawAmapRoute() {
  if (!amap) return
  const AMap = (window as any).AMap
  const path = routeLngLat()
  amapLine?.setMap(null)
  amapDone?.setMap(null)
  amapMarks.forEach(m => m.setMap(null))
  amapLine = null; amapDone = null; amapMarks = []; mover = null
  if (path.length < 2) {
    mapTip.value = '暂无真实轨迹点'
    return
  }
  amapLine = new AMap.Polyline({ path, strokeColor: '#93a1b5', strokeWeight: 3, strokeStyle: 'dashed', strokeOpacity: 0.72 })
  const cur = pointAtProgress(progress.value) || path[0]
  amapDone = new AMap.Polyline({ path: [], strokeColor: '#00b581', strokeWeight: 4, strokeOpacity: 0.96, showDir: true })
  const mk = (pos: [number, number], text: string, color: string) => new AMap.Marker({
    position: pos,
    content: `<div style="width:24px;height:24px;border-radius:50% 50% 50% 0;transform:rotate(-45deg);background:${color};color:#fff;font-size:12px;display:flex;align-items:center;justify-content:center;"><span style="transform:rotate(45deg)">${text}</span></div>`,
    offset: new AMap.Pixel(-12, -24)
  })
  amapMarks = [mk(path[0], '起', '#00b581'), mk(path[path.length - 1], '终', '#ff6b6b')]
  mover = mk(cur, '', '#2bd8a2')
  amapMarks.push(mover)
  amap.add([amapLine, amapDone, ...amapMarks])
  amap.setFitView([amapLine])
  syncMover()
}

function syncMover() {
  if (mapMode.value !== 'amap' || !amap || !mover) return
  const path = routeLngLat()
  if (path.length < 2) return
  const cur = pointAtProgress(progress.value) || path[0]
  mover.setPosition(cur)
  const count = Math.max(0, Math.round(progress.value * (path.length - 1)))
  const seg = path.slice(0, count + 1)
  if (cur) seg.push(cur)
  amapDone?.setPath(seg)
}

async function tryAmap() {
  if (!amapKey) return
  const AMap = await new Promise<any>((resolve) => {
    const s = document.createElement('script')
    s.src = `https://webapi.amap.com/maps?v=2.0&key=${amapKey}`
    const sec = import.meta.env.VITE_AMAP_SECURITY_CODE
    if (sec) (window as any)._AMapSecurityConfig = { securityJsCode: sec }
    s.onload = () => resolve((window as any).AMap || null)
    s.onerror = () => resolve(null)
    setTimeout(() => resolve(null), 8000)
    document.head.appendChild(s)
  })
  if (!AMap || !amapBox.value) { fallbackTip(); return }
  try {
    const map = new AMap.Map(amapBox.value, { zoom: 7, center: [106.63, 26.65], mapStyle: 'amap://styles/darkblue' })
    const ok = await new Promise<boolean>((resolve) => { map.on('complete', () => resolve(true)); setTimeout(() => resolve(false), 6000) })
    if (!ok) { map.destroy(); fallbackTip(); return }
    amap = map
    mapMode.value = 'amap'
    mapTip.value = selectedRoute.value ? `高德真实道路 · ${planned.points} 个轨迹点` : '暂无真实轨迹，请先规划'
    drawAmapRoute()
  } catch {
    fallbackTip()
  }
}

function fallbackTip() {
  mapMode.value = 'canvas'
  mapTip.value = '高德底图不可用，已切换为真实轨迹离线投影（轨迹点仍来自高德道路规划）'
  drawRoute()
}

function redraw() {
  if (mapMode.value === 'amap') drawAmapRoute()
  else drawRoute()
}

const onResize = () => {
  if (mapMode.value === 'amap') amap?.resize()
  else redraw()
}

onMounted(async () => {
  tryAmap()
  window.addEventListener('resize', onResize)
  const has = await loadTrips(false)
  if (has) loadTrack(tracks.value[0], true)
  else mapTip.value = loadError.value || '暂无真实运输记录，请设置起终点后点击“规划真实路线”'
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  cancelAnimationFrame(animRaf)
  clearInterval(progTimer)
  amap?.destroy()
})
</script>

<style scoped lang="scss">
.track-card { padding: 0; overflow: hidden; }
.track-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; padding: 18px 22px; border-bottom: 1px solid var(--qn-border); background: linear-gradient(120deg, #f4fbf8 0%, #f2f8fc 100%); }
.th-left { display: flex; flex-direction: column; gap: 8px; }
.waybill { display: flex; align-items: center; gap: 8px; }
.wb-label { font-size: 12px; color: #64748b; }
.wb-no { font-size: 18px; font-weight: 700; color: var(--qn-text); font-variant-numeric: tabular-nums; letter-spacing: .5px; }
.copy-btn { color: #00795c; padding: 4px; }
.th-meta { display: flex; align-items: center; gap: 8px; font-size: 12.5px; color: var(--qn-text-2); flex-wrap: wrap; }
.plate-tag { background: var(--qn-ink); border-color: var(--qn-ink); color: #fff; }
.route { font-weight: 600; color: var(--qn-text); }
.sep { color: #64748b; }
.eta { color: var(--qn-text-2); }
.th-status { display: flex; align-items: center; gap: 8px; padding: 8px 16px; border-radius: 999px; font-size: 13px; font-weight: 600; white-space: nowrap;
  .dot { width: 8px; height: 8px; border-radius: 50%; background: currentColor; }
  &.run { background: #e6f7ff; color: #00659a; .dot { animation: pulse 1.4s ease infinite; } }
  &.ok { background: #e6f9f2; color: #00795c; } }
@keyframes pulse { 0%,100% { box-shadow: 0 0 0 0 rgba(0,119,182,.4); } 50% { box-shadow: 0 0 0 6px rgba(0,119,182,0); } }

.steps { display: flex; padding: 20px 22px 6px; }
.step { position: relative; flex: 1; display: flex; flex-direction: column; align-items: center; gap: 8px; }
.step-node { width: 30px; height: 30px; border-radius: 50%; display: flex; align-items: center; justify-content: center; font-size: 13px; font-weight: 700; z-index: 1;
  background: #eef2f7; color: #64748b; border: 2px solid #d8e0ea; }
.step-label { font-size: 12.5px; color: #64748b; }
.step-line { position: absolute; top: 15px; left: calc(50% + 19px); width: calc(100% - 38px); height: 2px; background: #d8e0ea; &.on { background: var(--qn-primary); } }
.step.done .step-node { background: var(--qn-primary); border-color: var(--qn-primary); color: #fff; }
.step.done .step-label { color: #00795c; font-weight: 600; }
.step.active .step-node { background: #fff; border-color: var(--qn-primary); color: #00795c; animation: pulse-g 1.6s ease infinite; }
.step.active .step-label { color: var(--qn-text); font-weight: 700; }
@keyframes pulse-g { 0%,100% { box-shadow: 0 0 0 0 rgba(0,181,129,.35); } 50% { box-shadow: 0 0 0 8px rgba(0,181,129,0); } }

.track-body { display: grid; grid-template-columns: minmax(0, 5fr) minmax(0, 7fr); gap: 0; border-top: 1px solid var(--qn-border); }
.timeline-wrap, .map-wrap { min-width: 0; }
.timeline-wrap { padding: 18px 22px; border-right: 1px solid var(--qn-border); }
.tl-title { font-size: 13px; font-weight: 600; color: var(--qn-text-2); margin-bottom: 12px; }
.timeline { max-height: 380px; overflow-y: auto; padding-right: 6px;
  &::-webkit-scrollbar { width: 6px; } &::-webkit-scrollbar-thumb { background: #b3ebd9; border-radius: 3px; } &::-webkit-scrollbar-thumb:hover { background: var(--qn-primary-light); } &::-webkit-scrollbar-track { background: #f2f5f9; } }
.tl-item { display: flex; gap: 12px; }
.tl-rail { display: flex; flex-direction: column; align-items: center; }
.tl-dot { width: 22px; height: 22px; border-radius: 50%; display: flex; align-items: center; justify-content: center; font-size: 11px; background: #eef2f7; color: #64748b; border: 2px solid #d8e0ea; flex: none; }
.tl-line { width: 2px; flex: 1; background: #e6ebf2; margin: 4px 0; }
.tl-content { padding-bottom: 18px; }
.tl-head { display: flex; align-items: baseline; gap: 10px; }
.tl-city { font-size: 13.5px; font-weight: 600; color: #64748b; }
.tl-time { font-size: 11.5px; color: #64748b; font-variant-numeric: tabular-nums; }
.tl-desc { font-size: 12.5px; color: #64748b; margin-top: 3px; line-height: 1.5; }
.tl-item.done .tl-dot { background: var(--qn-primary); border-color: var(--qn-primary); color: #fff; }
.tl-item.done .tl-city { color: var(--qn-text-2); }
.tl-item.done .tl-line { background: #b3ebd9; }
.tl-item.active .tl-dot { background: #fff; border-color: var(--qn-primary); color: var(--qn-primary); animation: pulse-g 1.6s ease infinite; }
.tl-item.active .tl-city { color: #00795c; font-weight: 700; }
.tl-item.active .tl-desc { color: var(--qn-text-2); }
.tl-item.active .tl-time { color: #00795c; }

.map-wrap { display: flex; flex-direction: column; }
.map-head { display: flex; align-items: center; justify-content: space-between; padding: 12px 18px; border-bottom: 1px solid var(--qn-border); }
.map-tip { font-size: 11.5px; color: #64748b; }
.map-box { position: relative; height: 400px; background: linear-gradient(180deg, #0e1b2f 0%, #0a1424 100%); }
.amap-box { position: absolute; inset: 0; }
.track-canvas { position: absolute; inset: 0; width: 100%; height: 100%; }
.map-mark { position: absolute; z-index: 2; width: 24px; height: 24px; border-radius: 50% 50% 50% 0; transform: rotate(-45deg); color: #fff; font-size: 12px; display: flex; align-items: center; justify-content: center; }
.start-mark { left: 16%; top: 28%; background: #00b581; box-shadow: 0 4px 14px rgba(0,181,129,.5); }
.end-mark { left: 80%; top: 60%; background: #ff6b6b; box-shadow: 0 4px 14px rgba(255,107,107,.5); }
.map-hud { position: absolute; left: 16px; bottom: 14px; z-index: 2; padding: 10px 16px; border-radius: 10px; background: rgba(6,13,27,0.78); color: #fff; backdrop-filter: blur(8px); border: 1px solid rgba(0,209,255,0.25); min-width: 180px;
  .hud-title { font-size: 12px; opacity: 0.85; }
  .hud-miles { font-size: 20px; font-weight: 700; color: #2bd8a2; font-variant-numeric: tabular-nums; }
  .hud-bar { margin-top: 6px; height: 4px; border-radius: 2px; background: rgba(255,255,255,0.18); overflow: hidden; span { display: block; height: 100%; background: linear-gradient(90deg, #00b581, #00d1ff); transition: width .2s linear; } } }

.logi-grid { display: grid; grid-template-columns: minmax(0, 5fr) minmax(0, 7fr); gap: 16px; align-items: start; }
.logi-grid > .page-card { min-width: 0; }
.unit { margin-left: 10px; color: var(--qn-text-2); font-size: 12px; }
.ghost-btn { background: #fff; border: 1px solid var(--qn-primary); color: #00795c; font-weight: 600; &:hover { background: #e6f9f2; color: #00795c; border-color: var(--qn-primary); } }
.result-block { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 12px 18px; font-size: 13px; color: var(--qn-text-2);
  .rb-row b { margin-left: 8px; color: var(--qn-text); font-variant-numeric: tabular-nums; &.green { color: #00795c; } } }
.hist-scroll { overflow-x: auto; &::-webkit-scrollbar { height: 6px; } &::-webkit-scrollbar-thumb { background: #b3ebd9; border-radius: 3px; } &::-webkit-scrollbar-track { background: #f2f5f9; } }
.em-cell { color: #00795c; font-weight: 600; font-variant-numeric: tabular-nums; }
.hist-tip { margin-top: 10px; font-size: 11.5px; color: #64748b; }
.logi-grid .el-button--primary { background: #008560; border-color: #008560;
  &:hover, &:focus { background: #00795c; border-color: #00795c; } }
:deep(.el-radio-button) { --el-radio-button-checked-bg-color: #008560; --el-radio-button-checked-border-color: #008560; --el-radio-button-checked-text-color: #fff; }
:deep(.el-tag--success) { background: #e6f9f2; color: #00795c; border-color: #b3ebd9; }
:deep(.el-tag--warning) { background: #fff7e6; color: #9a5b00; border-color: #ffe1a6; }
:deep(.el-tag--info) { background: #eef2f7; color: #5c6b82; border-color: #d8e0ea; }
@media (max-width: 1100px) { .logi-grid, .track-body { grid-template-columns: minmax(0, 1fr); } .timeline-wrap { border-right: none; border-bottom: 1px solid var(--qn-border); } }

.tl-empty { padding: 18px 2px; font-size: 12.5px; color: #64748b; }
.map-actions { display: flex; align-items: center; gap: 10px; }
.plan-error { margin: 0 0 12px; }
</style>