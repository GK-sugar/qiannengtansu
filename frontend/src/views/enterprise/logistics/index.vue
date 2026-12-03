<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('物流追踪', 'Logistics Tracking') }}</div>
      <div class="sub">{{ t('运单与轨迹来自后端运输台账；新规划仅使用城市坐标或真实 GPS 起终点，Canvas 底图在高德不可用时保留', 'Waybills & tracks from backend transport ledger; planning uses city coords or real GPS only; Canvas map preserved when AMap unavailable') }}</div>
    </div>

    <el-alert v-if="loadError" type="error" :closable="false" show-icon :title="loadError" class="load-error" />

    <div class="page-card track-card">
      <div class="track-head">
        <div class="th-left">
          <div class="waybill">
            <span class="wb-label">{{ t('运单号', 'Waybill No.') }}</span>
            <span class="wb-no">{{ waybill || t('未选择运单', 'No waybill selected') }}</span>
            <el-button v-if="waybill" link class="copy-btn" @click="copyWaybill"><el-icon><CopyDocument /></el-icon></el-button>
          </div>
          <div class="th-meta">
            <el-tag v-if="form.plate" round size="small" effect="dark" class="plate-tag">{{ form.plate }}</el-tag>
            <span class="route">{{ routeText }}</span>
            <span class="sep">·</span>
            <span class="eta">{{ statusText }}</span>
          </div>
        </div>
        <div class="th-status" :class="selectedTrack?.status === '已完成' || selectedTrack?.status === '已签收' ? 'ok' : 'run'">
          <span class="dot"></span>{{ statusText }}
        </div>
      </div>

      <div class="track-body">
        <div class="timeline-wrap">
          <div class="tl-title">{{ t('物流节点', 'Logistics Nodes') }}</div>
          <div v-if="!timelineNodes.length" class="timeline-empty">{{ t('暂无运单节点', 'No waybill nodes') }}</div>
          <div v-else class="timeline">
            <div v-for="(node, i) in timelineNodes" :key="i" class="tl-item" :class="node.state">
              <div class="tl-rail">
                <span class="tl-dot"><el-icon v-if="node.state === 'done'"><Check /></el-icon></span>
                <span v-if="i < timelineNodes.length - 1" class="tl-line"></span>
              </div>
              <div class="tl-content">
                <div class="tl-head">
                  <span class="tl-city">{{ node.city }}</span>
                  <span class="tl-time">{{ node.timeText }}</span>
                </div>
                <div class="tl-desc">{{ node.desc }}</div>
              </div>
            </div>
          </div>
        </div>

        <div class="map-wrap">
          <div class="map-head">
            <el-tag round size="small" :type="mapMode === 'amap' ? 'success' : 'info'">
              {{ mapMode === 'amap' ? t('高德地图 · 真实底图', 'AMap · Real Map') : t('Canvas · 地理底图', 'Canvas · Geographic Map') }}
            </el-tag>
            <span class="map-tip">{{ mapTip }}</span>
          </div>
          <div ref="mapBox" class="map-box">
            <div ref="amapBox" v-show="mapMode === 'amap'" class="amap-box"></div>
            <canvas ref="trackCanvas" v-show="mapMode === 'canvas'" class="track-canvas"></canvas>
            <div v-if="mapMode === 'canvas' && !routeLngLat().length" class="map-empty">{{ t('选择运单或规划起终点后显示轨迹', 'Select waybill or plan endpoints to show track') }}</div>
            <div v-if="planned.mileage" class="map-hud">
              <div class="hud-title">{{ selectedTrack ? t('运单里程', 'Waybill Mileage') : t('起终点直线估算', 'Endpoint Straight-line') }}</div>
              <div class="hud-miles">{{ Number(planned.mileage).toFixed(1) }} km</div>
              <div class="hud-sub">{{ plannedRoute.length }}{{ t(' 个真实坐标点', ' real coord points') }}</div>
            </div>
          </div>
        </div>
      </div>
    </div>

    <div class="logi-grid">
      <div class="page-card">
        <div class="page-card-title"><h3>运输任务登记</h3></div>
        <el-form label-width="90px" label-position="left">
          <el-form-item label="运输方式">
            <el-select v-model="form.mode" style="width: 100%">
              <el-option label="公路" value="ROAD" />
              <el-option label="铁路" value="RAIL" />
              <el-option label="水运" value="WATER" />
              <el-option label="航空" value="AIR" />
              <el-option label="管道" value="PIPELINE" />
            </el-select>
          </el-form-item>
          <el-form-item label="车牌号 / 承运人"><el-input v-model="form.plate" placeholder="公路填车牌号，其它可填承运人或班次号" /></el-form-item>
          <el-form-item label="起点">
            <div class="route-input">
              <el-select v-model="form.from" style="width: 100%" clearable placeholder="请选择起点" @change="gpsStart = null">
                <el-option v-for="city in cities" :key="city.name" :label="city.name" :value="city.name" />
              </el-select>
              <el-button link type="primary" :loading="locating" @click="useCurrentLocation">GPS</el-button>
            </div>
          </el-form-item>
          <el-form-item v-if="form.mode !== 'ROAD'" label="起点坐标">
            <div class="coord-row">
              <el-input-number v-model="form.startLng" :precision="4" :step="0.01" :min="73" :max="135" controls-position="right" placeholder="经度" />
              <el-input-number v-model="form.startLat" :precision="4" :step="0.01" :min="3" :max="54" controls-position="right" placeholder="纬度" />
            </div>
          </el-form-item>
          <el-form-item label="终点">
            <el-select v-model="form.to" style="width: 100%" clearable placeholder="请选择终点">
              <el-option v-for="city in cities" :key="city.name" :label="city.name" :value="city.name" />
            </el-select>
          </el-form-item>
          <el-form-item v-if="form.mode !== 'ROAD'" label="终点坐标">
            <div class="coord-row">
              <el-input-number v-model="form.endLng" :precision="4" :step="0.01" :min="73" :max="135" controls-position="right" placeholder="经度" />
              <el-input-number v-model="form.endLat" :precision="4" :step="0.01" :min="3" :max="54" controls-position="right" placeholder="纬度" />
            </div>
          </el-form-item>
          <el-form-item v-if="form.mode !== 'ROAD'" label="手动里程">
            <el-input-number v-model="form.mileageKm" :min="0" :step="1" controls-position="right" placeholder="可选，后端将按坐标自动计算" />
            <span class="unit">km</span>
          </el-form-item>
          <el-form-item label="货物 / 载重">
            <el-input-number v-model="form.weight" :min="0.01" :max="5000" style="width: 60%" controls-position="right" />
            <span class="unit">t</span>
          </el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="planning" @click="onPlan">规划起终点</el-button>
            <el-button class="ghost-btn" :loading="saving" @click="onSave">存为运输记录</el-button>
          </el-form-item>
        </el-form>
        <el-divider />
        <div class="result-block">
          <div class="rb-row"><span>直线里程</span><b>{{ planned.mileage ? Number(planned.mileage).toFixed(1) : '—' }} km</b></div>
          <div class="rb-row"><span>周转量</span><b>{{ planned.turnover != null ? Number(planned.turnover).toFixed(1) : '—' }} t·km</b></div>
          <div class="rb-row"><span>范围三排放</span><b class="green">{{ planned.emission != null ? planned.emission : '—' }}</b></div>
          <div class="rb-row"><span>轨迹点</span><b>{{ plannedRoute.length }} 个</b></div>
        </div>
        <div class="dim-note">未获取道路轨迹时仅计算真实起终点的球面直线距离，不生成模拟道路或假进度。</div>
      </div>

      <div class="page-card">
        <div class="page-card-title">
          <h3>近期运输轨迹</h3>
          <el-radio-group v-model="histFilter" size="small">
            <el-radio-button value="all">全部</el-radio-button>
            <el-radio-button value="在途">在途</el-radio-button>
            <el-radio-button value="已完成">已完成</el-radio-button>
          </el-radio-group>
        </div>
        <div class="hist-scroll">
          <el-table :data="filteredTracks" size="small" highlight-current-row v-loading="loadingTrips" empty-text="暂无运输轨迹" @row-click="loadTrack">
            <el-table-column prop="plate" label="车牌" width="100" />
            <el-table-column prop="route" label="路线" min-width="140" />
            <el-table-column prop="mileage" label="里程(km)" width="90" align="right">
              <template #default="{ row }">{{ row.mileage != null ? Number(row.mileage).toFixed(1) : '—' }}</template>
            </el-table-column>
            <el-table-column label="排放(tCO₂e)" width="110" align="right">
              <template #default="{ row }">{{ row.emission ?? '—' }}</template>
            </el-table-column>
            <el-table-column prop="status" label="状态" width="90">
              <template #default="{ row }"><el-tag size="small" :type="['已完成', '已签收'].includes(row.status) ? 'success' : 'warning'" round>{{ row.status }}</el-tag></template>
            </el-table-column>
            <el-table-column prop="time" label="时间" width="120">
              <template #default="{ row }">{{ row.time || '—' }}</template>
            </el-table-column>
          </el-table>
        </div>
        <div class="hist-tip">点击运单仅加载后端返回的真实坐标与时间节点</div>
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { Check, CopyDocument } from '@element-plus/icons-vue'
import request from '@/utils/request'
import { t } from '@/utils/i18n'

interface City { name: string; lng: number; lat: number }
interface Track {
  id?: number
  tripNo?: string
  plate: string
  route: string
  from: string
  to: string
  mileage: number | null
  emission: number | null
  turnover: number | null
  weight?: number
  time: string
  startTime?: string
  arriveTime?: string
  status: string
  points: [number, number][]
}
interface TimelineNode { city: string; desc: string; timeText: string; state: 'done' | 'active' | 'wait' }

const amapKey = import.meta.env.VITE_AMAP_JS_KEY || ''
const mapMode = ref<'canvas' | 'amap'>('canvas')
const mapTip = ref(amapKey ? '正在尝试加载高德底图…' : '在 .env 配置 VITE_AMAP_JS_KEY 后自动切换高德底图')
const cities: City[] = [
  { name: '贵阳市', lng: 106.63, lat: 26.65 },
  { name: '六盘水市', lng: 104.83, lat: 26.59 },
  { name: '遵义市', lng: 106.93, lat: 27.73 },
  { name: '安顺市', lng: 105.93, lat: 26.25 },
  { name: '毕节市', lng: 105.29, lat: 27.30 },
  { name: '铜仁市', lng: 109.19, lat: 27.72 },
  { name: '黔西南州', lng: 104.90, lat: 25.09 },
  { name: '黔东南州', lng: 107.98, lat: 26.58 },
  { name: '黔南州', lng: 107.52, lat: 26.26 }
]

const form = reactive({ mode: 'ROAD', plate: '', from: '', to: '', weight: 1, startLng: 106.63, startLat: 26.65, endLng: 106.93, endLat: 27.73, mileageKm: null as number | null })
const planning = ref(false)
const saving = ref(false)
const locating = ref(false)
const gpsStart = ref<[number, number] | null>(null)
const planned = reactive<{ mileage: number | null; turnover: number | null; emission: number | null }>({ mileage: null, turnover: null, emission: null })
const plannedRoute = ref<[number, number][]>([])
const tracks = ref<Track[]>([])
const selectedTrack = ref<Track | null>(null)
const loadingTrips = ref(false)
const loadError = ref('')
const histFilter = ref<'all' | '在途' | '已完成'>('all')
const filteredTracks = computed(() => histFilter.value === 'all' ? tracks.value : tracks.value.filter(track => track.status === histFilter.value))
const waybill = computed(() => selectedTrack.value?.tripNo || '')
const routeText = computed(() => selectedTrack.value?.route || (form.from || form.to ? `${form.from || '—'} → ${form.to || '—'}` : '—'))
const statusText = computed(() => selectedTrack.value?.status || (planned.mileage ? '待入库' : '未选择'))

const timelineNodes = computed<TimelineNode[]>(() => {
  const track = selectedTrack.value
  if (!track) {
    if (!plannedRoute.value.length) return []
    return [
      { city: form.to || '终点', desc: '规划终点（尚未入库）', timeText: '', state: 'wait' },
      { city: gpsStart.value ? '当前位置' : form.from || '起点', desc: '真实起终点规划', timeText: '', state: 'active' }
    ]
  }
  const nodes: TimelineNode[] = []
  if (track.startTime) nodes.push({ city: track.from, desc: '后端发车时间', timeText: formatTime(track.startTime), state: 'done' })
  if (track.arriveTime) nodes.push({ city: track.to, desc: '后端到达时间', timeText: formatTime(track.arriveTime), state: 'done' })
  if (!nodes.length) nodes.push({ city: track.from, desc: '后端运单状态：' + track.status, timeText: track.time, state: ['已完成', '已签收'].includes(track.status) ? 'done' : 'active' })
  return nodes.reverse()
})

function formatTime(value: unknown) {
  if (!value) return ''
  return String(value).slice(0, 16).replace('T', ' ')
}

function apiToTrack(row: any): Track {
  const routeObj = row?.route && !Array.isArray(row.route) ? row.route : null
  const rawPoints = Array.isArray(routeObj?.points) ? routeObj.points : Array.isArray(row?.route) ? row.route : []
  let points: [number, number][] = rawPoints
    .map((point: any) => Array.isArray(point) ? [Number(point[0]), Number(point[1])] : [Number(point?.lng), Number(point?.lat)])
    .filter((point: [number, number]) => Number.isFinite(point[0]) && Number.isFinite(point[1])) as [number, number][]
  if (points.length < 2 && row?.startLng != null && row?.endLng != null) {
    const start: [number, number] = [Number(row.startLng), Number(row.startLat)]
    const end: [number, number] = [Number(row.endLng), Number(row.endLat)]
    if (start.every(Number.isFinite) && end.every(Number.isFinite)) points = [start, end]
  }
  const mileage = row?.km == null ? null : Number(row.km)
  const weightRaw = row?.weight ?? row?.weightT ?? routeObj?.weightT
  const weight = weightRaw == null || !Number.isFinite(Number(weightRaw)) ? undefined : Number(weightRaw)
  const emissionRaw = row?.emission ?? row?.emissionCo2e ?? row?.emissionT ?? routeObj?.emissionT
  const emission = emissionRaw == null || !Number.isFinite(Number(emissionRaw)) ? null : Number(emissionRaw)
  return {
    id: row?.id == null ? undefined : Number(row.id),
    tripNo: row?.tripNo ? String(row.tripNo) : undefined,
    plate: String(row?.plate ?? row?.plateNo ?? '—'),
    route: `${row?.from || '—'} → ${row?.to || '—'}`,
    from: String(row?.from ?? ''),
    to: String(row?.to ?? ''),
    mileage,
    emission,
    turnover: row?.turnover != null ? Number(row.turnover) : mileage != null && weight != null ? +(mileage * weight).toFixed(3) : null,
    weight,
    time: formatTime(row?.arriveTime ?? row?.startTime),
    startTime: row?.startTime ? String(row.startTime) : undefined,
    arriveTime: row?.arriveTime ? String(row.arriveTime) : undefined,
    status: row?.statusCode === 'ARRIVED' || row?.status === '已签收' ? '已完成' : String(row?.status ?? '在途'),
    points
  }
}

async function loadTrips(selectFirst = false) {
  loadingTrips.value = true
  loadError.value = ''
  try {
    const res: any = await request.get('/v1/enterprise/logistics/trips')
    tracks.value = Array.isArray(res?.data)
      ? res.data.map(apiToTrack).filter((track: Track) => !!track.tripNo || track.id != null)
      : []
    if (!tracks.value.length) {
      selectedTrack.value = null
      plannedRoute.value = []
      planned.mileage = null
      planned.turnover = null
      planned.emission = null
      redraw()
    } else if (selectFirst) {
      loadTrack(tracks.value[0], true)
    }
  } catch (e: any) {
    tracks.value = []
    selectedTrack.value = null
    plannedRoute.value = []
    loadError.value = t('运输轨迹加载失败：', 'Failed to load tracks: ') + (e?.message || t('请稍后重试', 'Please try again later'))
  } finally {
    loadingTrips.value = false
  }
}

function loadTrack(row: Track, silent = false) {
  selectedTrack.value = row
  gpsStart.value = null
  form.plate = row.plate
  form.from = row.from
  form.to = row.to
  if (row.weight != null) form.weight = row.weight
  planned.mileage = row.mileage
  planned.turnover = row.turnover
  planned.emission = row.emission
  plannedRoute.value = row.points.length >= 2 ? row.points : []
  redraw()
  if (!silent) ElMessage.success(t('已加载运单 ', 'Waybill loaded: ') + (row.tripNo || ''))
}

function routeEndpoints(): { a: [number, number]; b: [number, number] } | null {
  const from = gpsStart.value ?? (() => {
    const city = cities.find(item => item.name === form.from)
    return city ? [city.lng, city.lat] as [number, number] : null
  })()
  const city = cities.find(item => item.name === form.to)
  if (!from || !city) return null
  return { a: from, b: [city.lng, city.lat] }
}

function haversine(a: [number, number], b: [number, number]) {
  const toRad = (value: number) => value * Math.PI / 180
  const dLat = toRad(b[1] - a[1])
  const dLng = toRad(b[0] - a[0])
  const value = Math.sin(dLat / 2) ** 2 + Math.cos(toRad(a[1])) * Math.cos(toRad(b[1])) * Math.sin(dLng / 2) ** 2
  return 2 * 6371 * Math.asin(Math.sqrt(value))
}

function onPlan() {
  const ends = routeEndpoints()
  if (!ends) {
    ElMessage.warning(t('请选择有效的起点与终点', 'Select valid start and end points'))
    return
  }
  if (form.from === form.to && !gpsStart.value) {
    ElMessage.warning(t('起点与终点不能相同', 'Start and end must differ'))
    return
  }
  planning.value = true
  selectedTrack.value = null
  plannedRoute.value = [ends.a, ends.b]
  planned.mileage = +(haversine(ends.a, ends.b)).toFixed(3)
  planned.turnover = +(planned.mileage * form.weight).toFixed(3)
  planned.emission = null
  planning.value = false
  redraw()
}

function useCurrentLocation() {
  if (!('geolocation' in navigator)) {
    ElMessage.error(t('当前设备不支持 Geolocation', 'Geolocation not supported'))
    return
  }
  locating.value = true
  navigator.geolocation.getCurrentPosition(
    position => {
      const point: [number, number] = [position.coords.longitude, position.coords.latitude]
      if (!point.every(Number.isFinite)) {
        locating.value = false
        ElMessage.error(t('GPS 返回了无效坐标', 'Invalid GPS coords'))
        return
      }
      gpsStart.value = point
      form.from = t('当前位置', 'Current Location')
      locating.value = false
      ElMessage.success(t('已使用真实 GPS 坐标作为起点', 'Using real GPS as start point'))
    },
    error => {
      locating.value = false
      ElMessage.error(error.code === 1 ? t('定位权限被拒绝，无法使用当前位置', 'Location permission denied') : t('定位失败，请稍后重试', 'Location failed, try again'))
    },
    { enableHighAccuracy: true, timeout: 10000, maximumAge: 10000 }
  )
}

function copyWaybill() {
  const text = waybill.value
  if (!text) return
  const done = () => ElMessage.success(t('运单号已复制：', 'Waybill copied: ') + text)
  const fallback = () => {
    const textarea = document.createElement('textarea')
    textarea.value = text
    textarea.style.position = 'fixed'
    textarea.style.opacity = '0'
    document.body.appendChild(textarea)
    textarea.focus()
    textarea.select()
    try { document.execCommand('copy') ? done() : ElMessage.warning(t('复制失败，请手动记录运单号', 'Copy failed, please note waybill manually')) }
    catch { ElMessage.warning(t('复制失败，请手动记录运单号', 'Copy failed, please note waybill manually')) }
    finally { textarea.remove() }
  }
  if (navigator.clipboard?.writeText) navigator.clipboard.writeText(text).then(done).catch(fallback)
  else fallback()
}

async function onSave() {
  if (!form.plate.trim()) {
    ElMessage.warning(t('请填写车牌号或承运人', 'Enter plate or carrier'))
    return
  }
  if (!form.from && !gpsStart.value) {
    ElMessage.warning(t('请选择起点', 'Select start point'))
    return
  }
  if (!form.to) {
    ElMessage.warning(t('请选择终点', 'Select end point'))
    return
  }

  saving.value = true
  try {
    // 公路：走真实道路规划接口 /trips
    if (form.mode === 'ROAD') {
      const ends = routeEndpoints()
      if (!ends) {
        ElMessage.warning(t('请先规划起终点', 'Plan endpoints first'))
        saving.value = false
        return
      }
      const res: any = await request.post('/v1/enterprise/logistics/trips', {
        plateNo: form.plate.trim(),
        transportMode: modeLabel(form.mode),
        startName: gpsStart.value ? t('当前位置', 'Current Location') : form.from,
        endName: form.to,
        fromLng: ends.a[0],
        fromLat: ends.a[1],
        toLng: ends.b[0],
        toLat: ends.b[1],
        weightT: form.weight
      })
      if (res?.code !== 0 || !res?.data?.saved) throw new Error(res?.message || t('后端未确认运输记录入库结果', 'Backend did not confirm save'))
      ElMessage.success(t('运输记录已入库', 'Track saved') + (res.data?.tripNo ? '：' + res.data.tripNo : ''))
    } else {
      // 多式联运：走手工航点接口 /trips/manual
      // waypoints：优先用表单里的坐标，没有则回退到城市选点
      const starts: [number, number] = [Number(form.startLng), Number(form.startLat)]
      const ends: [number, number] = [Number(form.endLng), Number(form.endLat)]
      if (!starts.every(Number.isFinite) || !ends.every(Number.isFinite)) {
        ElMessage.warning(t('请填写有效的起终点经纬度', 'Enter valid start/end coords'))
        saving.value = false
        return
      }
      const waypoints: { lng: number; lat: number; name: string }[] = [
        { lng: starts[0], lat: starts[1], name: form.from || t('起点', 'Start') },
        { lng: ends[0], lat: ends[1], name: form.to || t('终点', 'End') }
      ]
      const res: any = await request.post('/v1/enterprise/logistics/trips/manual', {
        transportMode: modeLabel(form.mode),
        plateNo: form.plate.trim(),
        startName: form.from || t('起点', 'Start'),
        endName: form.to || t('终点', 'End'),
        weightT: form.weight,
        mileageKm: form.mileageKm,
        waypoints
      })
      if (res?.code !== 0 || !res?.data?.saved) throw new Error(res?.message || t('后端未确认运输记录入库结果', 'Backend did not confirm save'))
      ElMessage.success(modeLabel(form.mode) + t('运输记录已入库（', ' track saved (') + (res.data?.tripNo || '') + ')')
    }
    await loadTrips(true)
  } catch (e: any) {
    ElMessage.error(t('运输记录入库失败：', 'Save failed: ') + (e?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    saving.value = false
  }
}

function modeLabel(code: string) {
  switch (code) {
    case 'ROAD': return t('公路', 'Road')
    case 'RAIL': return t('铁路', 'Rail')
    case 'WATER': return t('水运', 'Water')
    case 'AIR': return t('航空', 'Air')
    case 'PIPELINE': return t('管道', 'Pipeline')
    default: return code
  }
}

const mapBox = ref<HTMLElement>()
const trackCanvas = ref<HTMLCanvasElement>()
const amapBox = ref<HTMLElement>()
let amap: any = null
let amapLine: any = null
let amapMarks: any[] = []
let guizhouGeo: any = null
const GEO_BOUNDS = { minLng: 103.6, maxLng: 109.8, minLat: 24.4, maxLat: 29.3 }
const LABEL_OFFSET: Record<string, [number, number]> = {
  贵阳市: [9, -8], 遵义市: [9, -8], 六盘水市: [-60, -8], 安顺市: [-8, 16],
  毕节市: [-8, -12], 铜仁市: [9, -6], 黔西南州: [-68, 12], 黔东南州: [9, 12], 黔南州: [-12, 18]
}

function routeLngLat(): [number, number][] {
  return plannedRoute.value.filter(point => point.every(Number.isFinite))
}

function roundRect(ctx: CanvasRenderingContext2D, x: number, y: number, width: number, height: number, radius: number) {
  ctx.beginPath()
  ctx.moveTo(x + radius, y)
  ctx.arcTo(x + width, y, x + width, y + height, radius)
  ctx.arcTo(x + width, y + height, x, y + height, radius)
  ctx.arcTo(x, y + height, x, y, radius)
  ctx.closePath()
}

async function loadGeo() {
  try {
    const response = await fetch('/map/guizhou.json')
    guizhouGeo = response.ok ? await response.json() : null
    if (mapMode.value !== 'amap') drawRoute()
  } catch {
    guizhouGeo = null
  }
}

function drawRoute() {
  const canvas = trackCanvas.value
  const box = mapBox.value
  if (!canvas || !box) return
  const dpr = Math.min(window.devicePixelRatio || 1, 2)
  const width = box.clientWidth
  const height = box.clientHeight
  canvas.width = width * dpr
  canvas.height = height * dpr
  const ctx = canvas.getContext('2d')
  if (!ctx) return
  ctx.scale(dpr, dpr)
  ctx.clearRect(0, 0, width, height)

  const path = routeLngLat()
  const bounds = { ...GEO_BOUNDS }
  if (path.length) {
    bounds.minLng = Math.min(bounds.minLng, ...path.map(point => point[0]))
    bounds.maxLng = Math.max(bounds.maxLng, ...path.map(point => point[0]))
    bounds.minLat = Math.min(bounds.minLat, ...path.map(point => point[1]))
    bounds.maxLat = Math.max(bounds.maxLat, ...path.map(point => point[1]))
  }
  const px = (lng: number) => width * 0.04 + ((lng - bounds.minLng) / Math.max(bounds.maxLng - bounds.minLng, 0.001)) * width * 0.92
  const py = (lat: number) => height * 0.08 + ((bounds.maxLat - lat) / Math.max(bounds.maxLat - bounds.minLat, 0.001)) * height * 0.84

  ctx.strokeStyle = 'rgba(140,170,210,0.12)'
  ctx.lineWidth = 1
  for (let x = 0; x < width; x += 34) { ctx.beginPath(); ctx.moveTo(x, 0); ctx.lineTo(x, height); ctx.stroke() }
  for (let y = 0; y < height; y += 34) { ctx.beginPath(); ctx.moveTo(0, y); ctx.lineTo(width, y); ctx.stroke() }

  if (guizhouGeo?.features) {
    ctx.save()
    ctx.lineJoin = 'round'
    for (const feature of guizhouGeo.features) {
      const geometry = feature.geometry
      if (!geometry) continue
      const polygons = geometry.type === 'MultiPolygon' ? geometry.coordinates : [geometry.coordinates]
      for (const polygon of polygons) {
        for (const ring of polygon) {
          if (!ring?.length) continue
          ctx.beginPath()
          ring.forEach((point: number[], index: number) => {
            const x = px(point[0])
            const y = py(point[1])
            if (index === 0) ctx.moveTo(x, y); else ctx.lineTo(x, y)
          })
          ctx.closePath()
          ctx.fillStyle = 'rgba(0,181,129,0.10)'
          ctx.fill()
          ctx.strokeStyle = 'rgba(120,220,200,0.55)'
          ctx.lineWidth = 1.2
          ctx.stroke()
        }
      }
    }
    ctx.restore()
  }

  for (const city of cities) {
    const x = px(city.lng)
    const y = py(city.lat)
    ctx.fillStyle = '#7ff0cf'
    ctx.beginPath()
    ctx.arc(x, y, 3.2, 0, Math.PI * 2)
    ctx.fill()
    const [dx, dy] = LABEL_OFFSET[city.name] ?? [8, -8]
    ctx.font = '600 11px "PingFang SC", "Microsoft YaHei", sans-serif'
    const textWidth = ctx.measureText(city.name).width
    ctx.fillStyle = 'rgba(4,14,26,0.62)'
    roundRect(ctx, x + dx - 4, y + dy - 10, textWidth + 8, 14, 5)
    ctx.fill()
    ctx.fillStyle = 'rgba(226,246,255,0.94)'
    ctx.fillText(city.name, x + dx, y + dy)
  }

  if (path.length >= 2) {
    ctx.strokeStyle = '#00d1ff'
    ctx.lineWidth = 3.5
    ctx.beginPath()
    path.forEach((point, index) => index === 0 ? ctx.moveTo(px(point[0]), py(point[1])) : ctx.lineTo(px(point[0]), py(point[1])))
    ctx.stroke()
    const endpoints = [
      { point: path[0], label: '起', color: '#00b581' },
      { point: path[path.length - 1], label: '终', color: '#ff6b6b' }
    ]
    for (const endpoint of endpoints) {
      const x = px(endpoint.point[0])
      const y = py(endpoint.point[1])
      ctx.fillStyle = endpoint.color
      ctx.beginPath()
      ctx.arc(x, y, 6, 0, Math.PI * 2)
      ctx.fill()
      ctx.fillStyle = '#fff'
      ctx.font = '700 10px sans-serif'
      ctx.fillText(endpoint.label, x + 9, y + 4)
    }
  }
}

function drawAmapRoute() {
  if (!amap) return
  const AMap = (window as any).AMap
  const path = routeLngLat()
  amapLine?.setMap(null)
  amapMarks.forEach(marker => marker.setMap(null))
  amapLine = null
  amapMarks = []
  if (!AMap || path.length < 2) return
  amapLine = new AMap.Polyline({ path, strokeColor: '#00d1ff', strokeWeight: 4, strokeOpacity: 0.9, showDir: true })
  const marker = (position: [number, number], text: string, color: string) => new AMap.Marker({
    position,
    content: `<div style="width:24px;height:24px;border-radius:50%;background:${color};color:#fff;font-size:12px;display:flex;align-items:center;justify-content:center;">${text}</div>`,
    offset: new AMap.Pixel(-12, -12)
  })
  amapMarks = [marker(path[0], '起', '#00b581'), marker(path[path.length - 1], '终', '#ff6b6b')]
  amap.add([amapLine, ...amapMarks])
  amap.setFitView([amapLine])
}

async function tryAmap() {
  if (!amapKey) return
  const AMap = await new Promise<any>(resolve => {
    const script = document.createElement('script')
    script.src = `https://webapi.amap.com/maps?v=2.0&key=${amapKey}`
    const securityCode = import.meta.env.VITE_AMAP_SECURITY_CODE
    if (securityCode) (window as any)._AMapSecurityConfig = { securityJsCode: securityCode }
    script.onload = () => resolve((window as any).AMap || null)
    script.onerror = () => resolve(null)
    setTimeout(() => resolve(null), 8000)
    document.head.appendChild(script)
  })
  if (!AMap || !amapBox.value) { fallbackTip(); return }
  try {
    const map = new AMap.Map(amapBox.value, { zoom: 7, center: [106.63, 26.65], mapStyle: 'amap://styles/darkblue' })
    const complete = await new Promise<boolean>(resolve => {
      map.on('complete', () => resolve(true))
      setTimeout(() => resolve(false), 6000)
    })
    if (!complete) { map.destroy(); fallbackTip(); return }
    amap = map
    mapMode.value = 'amap'
    mapTip.value = ''
    drawAmapRoute()
  } catch {
    fallbackTip()
  }
}

function fallbackTip() {
  mapMode.value = 'canvas'
  mapTip.value = amapKey ? '高德底图不可用，已切换 Canvas 地理底图' : '在 .env 配置 VITE_AMAP_JS_KEY 后自动切换高德底图'
  drawRoute()
}

function redraw() {
  if (mapMode.value === 'amap') drawAmapRoute()
  else drawRoute()
}

const onResize = () => {
  if (mapMode.value === 'amap') amap?.resize()
  else drawRoute()
}

onMounted(async () => {
  void tryAmap()
  void loadGeo()
  window.addEventListener('resize', onResize)
  await loadTrips(true)
})
onBeforeUnmount(() => {
  window.removeEventListener('resize', onResize)
  amap?.destroy()
})
</script>

<style scoped lang="scss">
.load-error { margin-bottom: 16px; }
.track-card { padding: 0; overflow: hidden; }
.track-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; padding: 18px 22px; border-bottom: 1px solid var(--qn-border); background: linear-gradient(120deg, #f4fbf8 0%, #f2f8fc 100%); }
.th-left { display: flex; flex-direction: column; gap: 8px; min-width: 0; }
.waybill { display: flex; align-items: center; gap: 8px; }
.wb-label { font-size: 12px; color: #64748b; }
.wb-no { font-size: 18px; font-weight: 700; color: var(--qn-text); font-variant-numeric: tabular-nums; }
.copy-btn { color: #00795c; padding: 4px; }
.th-meta { display: flex; align-items: center; gap: 8px; font-size: 12.5px; color: var(--qn-text-2); flex-wrap: wrap; }
.plate-tag { background: var(--qn-ink); border-color: var(--qn-ink); color: #fff; }
.route { font-weight: 600; color: var(--qn-text); }
.th-status { display: flex; align-items: center; gap: 8px; padding: 8px 16px; border-radius: 999px; font-size: 13px; font-weight: 600; white-space: nowrap;
  .dot { width: 8px; height: 8px; border-radius: 50%; background: currentColor; }
  &.run { background: #e6f7ff; color: #00659a; }
  &.ok { background: #e6f9f2; color: #00795c; } }
.track-body { display: grid; grid-template-columns: minmax(0, 5fr) minmax(0, 7fr); border-top: 1px solid var(--qn-border); }
.timeline-wrap, .map-wrap { min-width: 0; }
.timeline-wrap { padding: 18px 22px; border-right: 1px solid var(--qn-border); }
.tl-title { font-size: 13px; font-weight: 600; color: var(--qn-text-2); margin-bottom: 12px; }
.timeline-empty { padding: 70px 0; text-align: center; color: var(--qn-text-3); font-size: 12px; }
.timeline { max-height: 380px; overflow-y: auto; }
.tl-item { display: flex; gap: 12px; }
.tl-rail { display: flex; flex-direction: column; align-items: center; }
.tl-dot { width: 22px; height: 22px; border-radius: 50%; display: flex; align-items: center; justify-content: center; font-size: 11px; background: #eef2f7; color: #64748b; border: 2px solid #d8e0ea; flex: none; }
.tl-line { width: 2px; flex: 1; background: #e6ebf2; margin: 4px 0; }
.tl-content { padding-bottom: 18px; }
.tl-head { display: flex; align-items: baseline; gap: 10px; }
.tl-city { font-size: 13.5px; font-weight: 600; color: #64748b; }
.tl-time { font-size: 11.5px; color: #64748b; }
.tl-desc { font-size: 12.5px; color: #64748b; margin-top: 3px; line-height: 1.5; }
.tl-item.done .tl-dot { background: var(--qn-primary); border-color: var(--qn-primary); color: #fff; }
.tl-item.active .tl-dot { border-color: var(--qn-primary); color: var(--qn-primary); }
.map-wrap { display: flex; flex-direction: column; }
.map-head { display: flex; align-items: center; justify-content: space-between; gap: 10px; padding: 12px 18px; border-bottom: 1px solid var(--qn-border); }
.map-tip { font-size: 11.5px; color: #64748b; }
.map-box { position: relative; height: 400px; background: linear-gradient(180deg, #0e1b2f 0%, #0a1424 100%); }
.amap-box { position: absolute; inset: 0; }
.track-canvas { position: absolute; inset: 0; width: 100%; height: 100%; }
.map-empty { position: absolute; inset: 0; display: grid; place-items: center; color: #8fb3d4; font-size: 12px; pointer-events: none; }
.map-hud { position: absolute; left: 16px; bottom: 14px; z-index: 2; padding: 10px 16px; border-radius: 10px; background: rgba(6,13,27,0.78); color: #fff; border: 1px solid rgba(0,209,255,0.25); min-width: 180px; }
.hud-title { font-size: 12px; opacity: 0.85; }
.hud-miles { font-size: 20px; font-weight: 700; color: #2bd8a2; }
.hud-sub { margin-top: 4px; font-size: 10.5px; color: #8fb3d4; }
.logi-grid { display: grid; grid-template-columns: minmax(0, 5fr) minmax(0, 7fr); gap: 16px; align-items: start; margin-top: 16px; }
.logi-grid > .page-card { min-width: 0; }
.route-input { display: flex; align-items: center; gap: 8px; }
.route-input :deep(.el-select) { flex: 1; }
.unit { margin-left: 10px; color: var(--qn-text-2); font-size: 12px; }
.coord-row { display: flex; gap: 10px; width: 100%; }
.coord-row :deep(.el-input-number) { flex: 1; }
.ghost-btn { background: #fff; border: 1px solid var(--qn-primary); color: #00795c; }
.result-block { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 12px 18px; font-size: 13px; color: var(--qn-text-2);
  .rb-row b { margin-left: 8px; color: var(--qn-text); &.green { color: #00795c; } } }
.dim-note { margin-top: 12px; font-size: 11px; line-height: 1.6; color: var(--qn-text-3); }
.hist-scroll { overflow-x: auto; }
.hist-tip { margin-top: 10px; font-size: 11.5px; color: #64748b; }
@media (max-width: 1100px) { .logi-grid, .track-body { grid-template-columns: minmax(0, 1fr); } .timeline-wrap { border-right: none; border-bottom: 1px solid var(--qn-border); } }
</style>
