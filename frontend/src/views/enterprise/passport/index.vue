<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('碳足迹护照', 'Carbon Footprint Passport') }}</div>
      <div class="sub">{{ t('按「填报 → 省审 → 复核 → 终审 → 发证」状态机流转，申请与签发数据均来自后端接口', 'Follows "Report → Provincial Review → Verification → Final Review → Issuance" workflow. Data from backend APIs') }}</div>
    </div>

    <el-alert v-if="loadError" type="error" :closable="false" show-icon :title="loadError" class="load-error" />

    <div class="pp-grid">
      <div v-if="issued" class="issued-card">
        <div class="ic-ribbon">CARBON FOOTPRINT PASSPORT · {{ t('双轨合规认证', 'Dual-track Compliance') }}</div>
        <div class="ic-main">
          <div class="ic-info">
            <div class="ic-title">{{ t('碳足迹护照', 'Carbon Footprint Passport') }}</div>
            <div class="ic-sub">{{ t('贵州省重点产业 · 多级溯源防伪', 'Guizhou Key Industry · Multi-level Traceability') }}</div>
            <div class="ic-row"><label>{{ t('护照编号', 'Passport No.') }}</label><b class="mono">{{ issued.no }}</b></div>
            <div class="ic-row"><label>{{ t('产品', 'Product') }}</label><b>{{ issued.product }}</b></div>
            <div class="ic-row"><label>{{ t('核算期', 'Period') }}</label><b>{{ issued.period || '—' }}</b></div>
            <div class="ic-row"><label>{{ t('碳足迹', 'Carbon Footprint') }}</label><b class="carbon">{{ issued.carbon || '—' }}<small v-if="issued.carbon"> kgCO₂e/{{ t('单位', 'unit') }}</small></b></div>
            <div class="ic-row"><label>{{ t('签发日期', 'Issued') }}</label><b>{{ issued.time || '—' }}</b></div>
            <el-button v-if="issued.token" class="ic-btn" @click="goVerify(issued)">{{ t('打开公开验真页', 'Open Public Verify Page') }}</el-button>
          </div>
          <div class="ic-qr">
            <template v-if="issued.token">
              <qrcode-vue :value="verifyUrlFor(issued)" :size="120" level="M" render-as="svg" :margin="1" class="qr-svg" />
              <div class="ic-qr-tip">{{ t('扫码验真', 'Scan to Verify') }}</div>
              <div class="ic-qr-token mono">{{ issued.token.slice(0, 16) }}</div>
              <div v-if="isLocalOrigin" class="ic-qr-lan">{{ t('手机需与电脑同一 Wi-Fi', 'Phone must be on same Wi-Fi') }}</div>
              <div v-if="isLocalOrigin" class="ic-qr-host mono">{{ baseHost }}</div>
              <el-button v-if="isLocalOrigin" link size="small" class="ic-qr-set" @click="lanVisible = true">{{ t('手机扫不开？设置地址', 'QR not working? Set address') }}</el-button>
            </template>
            <div v-else class="ic-qr-empty">{{ t('后端未提供验真令牌', 'Backend did not provide verify token') }}</div>
          </div>
        </div>
        <div class="ic-foot">
          <span>{{ t('签发', 'Issuer') }}：{{ issued.signer || '—' }}</span>
          <span>{{ t('标准', 'Standard') }}：{{ issued.standard || '—' }}</span>
        </div>
      </div>
      <div v-else class="page-card issued-empty"><el-empty :description="t('暂无已签发护照', 'No issued passport')" /></div>

      <div v-if="current" class="page-card flow-card">
        <div class="page-card-title">
          <h3>{{ t('当前申请进度', 'Current Application Progress') }}</h3>
          <el-tag round size="small" :type="$tag('APPLY_STATUS', current.status)">{{ $dict('APPLY_STATUS', current.status) }}</el-tag>
        </div>
        <div class="fc-meta">
          <span class="fc-no mono">{{ current.no }}</span>
          <span>{{ current.product }}</span>
          <span>{{ current.period || '—' }}</span>
        </div>
        <el-steps :active="activeStep" finish-status="success" align-center class="fc-steps">
          <el-step :title="t('填报', 'Report')" />
          <el-step :title="t('省审', 'Provincial Review')" />
          <el-step :title="t('复核', 'Verification')" />
          <el-step :title="t('终审', 'Final Review')" />
          <el-step :title="t('发证', 'Issuance')" />
        </el-steps>
        <div class="fc-tip"><el-icon><InfoFilled /></el-icon>{{ stageTip }}</div>
        <el-button type="primary" :icon="Plus" class="fc-btn" @click="openApply">{{ t('发起新申请', 'New Application') }}</el-button>
      </div>
      <div v-else class="page-card flow-card">
        <el-empty :description="t('暂无护照申请', 'No passport applications')">
          <el-button type="primary" :icon="Plus" @click="openApply">{{ t('发起首张护照申请', 'Start First Application') }}</el-button>
        </el-empty>
      </div>
    </div>

    <div class="page-card">
      <div class="page-card-title">
        <h3>{{ t('申请记录', 'Application Records') }}</h3>
        <div class="rec-tags">
          <el-tag round size="small" type="success" effect="plain">{{ t('有效护照 ', 'Valid Passports ') }}{{ issuedCount }} {{ t('本', '') }}</el-tag>
          <el-tag round size="small" type="primary" effect="plain">{{ t('流程在途 ', 'In Progress ') }}{{ inProgressCount }} {{ t('本', '') }}</el-tag>
          <el-tag round size="small" type="info" effect="plain">{{ t('已退回 ', 'Returned ') }}{{ returnedCount }} {{ t('本', '') }}</el-tag>
        </div>
      </div>
      <div class="rec-scroll">
        <el-table :data="apps" size="small" v-loading="loading" :empty-text="t('暂无申请记录', 'No records')">
          <el-table-column prop="no" :label="t('申请编号', 'App No.')" width="160">
            <template #default="{ row }"><span class="mono no-cell">{{ row.no }}</span></template>
          </el-table-column>
          <el-table-column prop="period" :label="t('核算期', 'Period')" width="96">
            <template #default="{ row }">{{ row.period || '—' }}</template>
          </el-table-column>
          <el-table-column prop="product" :label="t('产品', 'Product')" min-width="130" />
          <el-table-column :label="t('流程状态', 'Status')" min-width="180">
            <template #default="{ row }">
              <div class="status-cell">
                <el-tag size="small" round :type="$tag('APPLY_STATUS', row.status)">{{ $dict('APPLY_STATUS', row.status) }}</el-tag>
                <el-progress :percentage="row.percent" :show-text="false" :stroke-width="4" :color="row.percent === 100 ? '#00b581' : '#00d1ff'" class="status-bar" />
                <span class="status-pct">{{ row.percent }}%</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column prop="time" :label="t('更新时间', 'Updated')" width="110">
            <template #default="{ row }">{{ row.time || '—' }}</template>
          </el-table-column>
          <el-table-column :label="t('操作', 'Action')" width="150">
            <template #default="{ row }">
              <el-button link type="primary" size="small" @click="onDetail(row)">{{ t('详情', 'Detail') }}</el-button>
              <el-button v-if="row.token" link type="success" size="small" @click="goVerify(row)">{{ t('验真', 'Verify') }}</el-button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </div>

    <el-dialog v-model="lanVisible" :title="t('设置扫码使用的地址', 'Set QR Code Address')" width="500px">
      <div class="lan-note">{{ t('手机必须与这台电脑连接同一 Wi-Fi。系统已自动检测本机局域网地址，若扫码仍打不开，可手动填写：', 'Phone must be on same Wi-Fi. Auto-detected LAN address; if QR still not working, enter manually:') }}</div>
      <el-input v-model="lanInput" :placeholder="t('例如 http://192.168.1.8:5175', 'e.g. http://192.168.1.8:5175')" class="lan-input" />
      <div class="lan-cur">{{ t('当前二维码地址：', 'Current QR address: ') }}<span class="mono">{{ baseOrigin }}</span></div>
      <template #footer>
        <el-button @click="resetLan">{{ t('恢复自动检测', 'Reset Auto-detect') }}</el-button>
        <el-button type="primary" @click="saveLan">{{ t('保存', 'Save') }}</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="applyVisible" :title="t('发起护照申请', 'New Passport Application')" width="560px">
      <el-form label-width="110px">
        <el-form-item :label="t('产品名称', 'Product Name')">
          <div class="product-pick">
            <el-select v-model="newApp.product" filterable style="flex: 1" :placeholder="products.length ? t('请选择企业已有产品', 'Select an enterprise product') : t('暂无产品，请先新建', 'No product yet; create one first')">
              <el-option
                v-for="p in products"
                :key="p.id"
                :label="p.function_unit ? `${p.product_name} · ${p.function_unit}` : p.product_name"
                :value="p.product_name"
              />
            </el-select>
            <el-button :icon="Plus" @click="openProductDialog">{{ t('新建产品', 'New Product') }}</el-button>
          </div>
          <div v-if="!products.length" class="product-empty-tip">{{ t('尚未创建产品，请先新建；创建后会自动选中并用于本次申请。', 'No product yet. Create one first; it will be selected automatically.') }}</div>
        </el-form-item>
        <el-form-item :label="t('适用标准', 'Standard')">
          <el-select v-model="newApp.standard" style="width: 100%">
            <el-option label="ISO 14067" value="ISO 14067" />
            <el-option label="EU CBAM" value="EU CBAM" />
            <el-option :label="t('国内双碳合规', 'Domestic Dual-Carbon Compliance')" value="国内双碳合规" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('数据包 / 核算期', 'Data Package')">
          <el-select v-model="newApp.dataPackageId" clearable :loading="packagesLoading" style="width: 100%"
            :placeholder="packages.length ? t('默认选最新且有文件的数据包', 'Defaults to the newest package with a file') : t('暂无可用数据包', 'No package available')">
            <el-option v-for="p in packages" :key="p.id" :value="p.id" :label="packageLabel(p)" />
          </el-select>
          <div v-if="selectedPackage && !selectedPackage.hasFile" class="package-warn">
            {{ t('该数据包没有附件文件，申请详情将没有可下载附件；建议重新导出或选择有文件的数据包。', 'This package has no file; the application detail will have no downloadable attachment.') }}
          </div>
          <div v-else-if="!packages.length" class="product-empty-tip">
            {{ t('暂无可关联数据包；可先在「数据包导出」生成后再申请。', 'No data package yet; export one first.') }}
          </div>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="applyVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="submitting" :disabled="!newApp.product" @click="onApply">{{ t('提交申请', 'Submit') }}</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="productVisible" :title="t('新建产品', 'New Product')" width="480px">
      <el-form label-width="100px">
        <el-form-item :label="t('产品名称', 'Product Name')" required>
          <el-input v-model="newProduct.productName" maxlength="128" :placeholder="t('例如：精煤（洗选产品）', 'e.g. Washed coal')" />
        </el-form-item>
        <el-form-item :label="t('产品大类', 'Category')">
          <el-input v-model="newProduct.productCategory" maxlength="64" :placeholder="t('例如：原煤 / 精煤 / 磷酸铁锂', 'e.g. Coal / LFP')" />
        </el-form-item>
        <el-form-item :label="t('功能单位', 'Functional Unit')">
          <el-input v-model="newProduct.functionUnit" maxlength="64" :placeholder="t('例如：1 t', 'e.g. 1 t')" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="productVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="productSubmitting" @click="onProductCreate">{{ t('保存产品', 'Save Product') }}</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="detailVisible" :title="t('申请详情', 'Application Detail') + ' · ' + (detailRow?.no ?? '')" width="640px">
      <template v-if="detailRow">
        <el-descriptions :column="2" border size="small">
          <el-descriptions-item :label="t('申请编号', 'App No.')">{{ detailRow.no }}</el-descriptions-item>
          <el-descriptions-item :label="t('核算期', 'Period')">{{ detailRow.period || '—' }}</el-descriptions-item>
          <el-descriptions-item :label="t('产品', 'Product')">{{ detailRow.product }}</el-descriptions-item>
          <el-descriptions-item :label="t('适用标准', 'Standard')">{{ detailRow.standard || '—' }}</el-descriptions-item>
          <el-descriptions-item :label="t('当前状态', 'Status')"><el-tag size="small" round :type="$tag('APPLY_STATUS', detailRow.status)">{{ $dict('APPLY_STATUS', detailRow.status) }}</el-tag></el-descriptions-item>
          <el-descriptions-item :label="t('流程进度', 'Progress')">{{ detailRow.percent }}%</el-descriptions-item>
          <el-descriptions-item :label="t('更新时间', 'Updated')">{{ detailRow.time || '—' }}</el-descriptions-item>
        </el-descriptions>
        <div class="attach-block">
          <el-alert v-if="detailRow.dataPackageId && detailRow.packageHasFile === false" type="warning"
            :closable="false" show-icon class="pkg-warn"
            :title="t('关联数据包没有附件文件，无法下载核算文件', 'Linked package has no file; no calculation file to download')" />
          <div class="attach-title">{{ t('核验附件', 'Verification Attachments') }}</div>
          <template v-if="detailRow.attachments?.length">
            <div class="attach-item" v-for="f in detailRow.attachments" :key="f.fileId || f.name">
              <el-icon class="attach-icon"><Document /></el-icon>
              <span class="attach-name">{{ f.name }}</span>
              <el-tag v-if="f.type" size="small" type="info" round>{{ f.type === 'PACKAGE' ? t('数据包', 'Package') : t('证据', 'Evidence') }}</el-tag>
              <el-button v-if="f.fileId" link type="primary" size="small" @click="downloadAttachment(f)">{{ t('下载', 'Download') }}</el-button>
            </div>
          </template>
          <div v-else class="attach-empty">{{ t('暂无核验附件', 'No verification attachments') }}</div>
        </div>
      </template>
      <template #footer><el-button type="primary" @click="detailVisible = false">{{ t('关闭', 'Close') }}</el-button></template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Plus, InfoFilled, Document } from '@element-plus/icons-vue'
import QrcodeVue from 'qrcode.vue'
import { getPublicOverride, isLocalOrigin, publicOrigin, setPublicOrigin } from '@/utils/publicUrl'
import request from '@/utils/request'
import { downloadFileById } from '@/utils/file'
import { t } from '@/utils/i18n'

interface Attachment { fileId?: number; name: string; hash?: string; size?: number; type?: string; url?: string }
interface DataPackageOption {
  id: number
  no: string
  period: string
  status: string
  hasFile: boolean
  fileName: string
  items: number
}
interface DataPackageApiRow {
  id?: number | string
  no?: string
  period?: string
  status?: string
  hasFile?: boolean
  fileName?: string
  items?: number
}
interface AppRow {
  no: string
  period: string
  product: string
  standard: string
  status: string
  percent: number
  time: string
  carbon: string
  token?: string
  signer?: string
  dataPackageId?: number
  packageHasFile?: boolean
  attachments?: Attachment[]
}

const router = useRouter()
const apps = ref<AppRow[]>([])
const products = ref<Array<{ id: number; product_name: string; function_unit?: string }>>([])
const loading = ref(false)
const loadError = ref('')
const applyVisible = ref(false)
const submitting = ref(false)
const newApp = reactive({ product: '', standard: 'ISO 14067', dataPackageId: '' as number | '' })
const packages = ref<DataPackageOption[]>([])
const packagesLoading = ref(false)
const selectedPackage = computed(() => packages.value.find(p => p.id === newApp.dataPackageId) ?? null)
const productVisible = ref(false)
const productSubmitting = ref(false)
const newProduct = reactive({ productName: '', productCategory: '', functionUnit: '1 t' })
const current = computed(() => apps.value[0] ?? null)
const issued = computed(() => apps.value.find(row => ['ISSUED', 'VALID', '已发证'].includes(row.status)) ?? null)
const issuedCount = computed(() => apps.value.filter(row => ['ISSUED', 'VALID', '已发证'].includes(row.status)).length)
const returnedCount = computed(() => apps.value.filter(row => ['RETURNED', 'REJECTED', '已退回'].includes(row.status)).length)
const inProgressCount = computed(() => apps.value.length - issuedCount.value - returnedCount.value)
const activeStep = computed(() => current.value ? stepFor(current.value.status) : 0)

const STATUS_STEPS: Record<string, number> = {
  DRAFT: 1, PENDING_GOV: 2, PENDING_AGENCY: 3, PENDING_NATIONAL: 4,
  ISSUED: 5, VALID: 5, RETURNED: 2, REJECTED: 2
}

function stepFor(status: string) { return STATUS_STEPS[status] ?? 1 }
function progressFor(status: string) { return [0, 10, 30, 60, 85, 100][stepFor(status)] }
const stageTip = computed(() => {
  const status = current.value?.status ?? ''
  if (['ISSUED', 'VALID', '已发证'].includes(status)) return t('护照已签发；后端提供验真令牌后可打开公开验真页。', 'Passport issued; verify with backend token.')
  if (status.includes('NATIONAL') || status.includes('终审')) return t('已通过核查机构复核，等待国家级终审与发证。', 'Agency verified, awaiting national review & issuance.')
  if (status === 'PENDING_AGENCY' || status === '复核中') return t('核查机构正在进行标准复核。', 'Agency verifying standards.')
  if (status === 'PENDING_GOV' || status === '省审中') return t('省厅智能初审中。', 'Provincial smart review in progress.')
  if (['RETURNED', 'REJECTED', '已退回'].includes(status)) return t('申请已退回，请按后端退回意见补充材料。', 'Application returned; supplement materials per backend feedback.')
  return t('申请已保存，提交后进入省厅初审队列。', 'Saved; enters provincial queue after submission.')
})

function formatTime(value: unknown) {
  if (!value) return ''
  return String(value).slice(0, 16).replace('T', ' ')
}

async function loadApps() {
  loading.value = true
  loadError.value = ''
  try {
    const res: any = await request.get('/v1/enterprise/passport/applications')
    const rows = Array.isArray(res?.data) ? res.data : []
    apps.value = rows.map((row: any) => {
      const status = String(row.status ?? '')
      return {
        no: String(row.no ?? row.passportNo ?? ''),
        period: String(row.period ?? ''),
        product: String(row.product ?? row.productName ?? ''),
        standard: String(row.standard ?? ''),
        status,
        percent: Number(row.progress ?? progressFor(status)),
        time: formatTime(row.applyTime ?? row.issueTime ?? row.updateTime),
        carbon: String(row.intensity ?? row.totalCo2e ?? ''),
        token: row.verifyToken || row.token ? String(row.verifyToken || row.token) : undefined,
        signer: row.signerName || row.signer ? String(row.signerName || row.signer) : undefined,
        dataPackageId: row.dataPackageId == null ? undefined : Number(row.dataPackageId),
        packageHasFile: typeof row.packageHasFile === 'boolean' ? row.packageHasFile : undefined,
        attachments: Array.isArray(row.attachments) ? row.attachments.map((item: any) => ({
          fileId: item.fileId == null ? undefined : Number(item.fileId),
          name: String(item.name ?? ''),
          hash: item.hash ? String(item.hash) : undefined,
          size: item.size == null ? undefined : Number(item.size),
          type: item.type ? String(item.type) : undefined,
          url: item.url ? String(item.url) : undefined
        })) : []
      }
    }).filter((row: AppRow) => row.no)
  } catch (e: any) {
    apps.value = []
    loadError.value = t('护照申请加载失败：', 'Failed to load passport apps: ') + (e?.message || t('请稍后重试', 'Please try again later'))
  } finally {
    loading.value = false
  }
}

async function loadProducts() {
  try {
    const res: any = await request.get('/v1/enterprise/passport/products')
    products.value = Array.isArray(res?.data) ? res.data : []
    if (!newApp.product && products.value.length) newApp.product = products.value[0].product_name
  } catch {
    products.value = []
  }
}

/** 可关联数据包：按产品过滤，默认选“最新且有文件”的一条。 */
async function loadPackages() {
  packagesLoading.value = true
  try {
    const res = await request.get('/v1/enterprise/passport/data-packages', {
      params: newApp.product ? { product: newApp.product } : undefined
    }) as { data?: DataPackageApiRow[] }
    const rows = Array.isArray(res?.data) ? res.data : []
    packages.value = rows.map((item) => ({
      id: Number(item.id),
      no: item.no ? String(item.no) : '',
      period: item.period ? String(item.period) : '',
      status: item.status ? String(item.status) : '',
      hasFile: Boolean(item.hasFile),
      fileName: item.fileName ? String(item.fileName) : '',
      items: item.items == null ? 0 : Number(item.items)
    }))
    const stillExists = packages.value.some(p => p.id === newApp.dataPackageId)
    if (!stillExists) {
      const preferred = packages.value.find(p => p.hasFile) ?? packages.value[0]
      newApp.dataPackageId = preferred ? preferred.id : ''
    }
  } catch {
    packages.value = []
    newApp.dataPackageId = ''
  } finally {
    packagesLoading.value = false
  }
}

function packageLabel(pkg: DataPackageOption): string {
  const parts = [pkg.period || '—', pkg.no, pkg.items ? `${pkg.items} 条` : '']
  const text = parts.filter(Boolean).join(' · ')
  return pkg.hasFile ? text : `${text} · ${t('无文件', 'no file')}`
}

function openApply() {
  applyVisible.value = true
  void loadPackages()
}

function openProductDialog() {
  productVisible.value = true
}

async function onProductCreate() {
  if (productSubmitting.value) return
  const name = newProduct.productName.trim()
  if (!name) {
    ElMessage.warning(t('请输入产品名称', 'Enter product name'))
    return
  }
  productSubmitting.value = true
  try {
    const res = await request.post('/v1/enterprise/passport/products', {
      productName: name,
      productCategory: newProduct.productCategory.trim() || undefined,
      functionUnit: newProduct.functionUnit.trim() || undefined
    }) as { code?: number; message?: string; data?: { id?: number } }
    if (res?.code !== 0 || res?.data?.id == null) {
      throw new Error(res?.message || t('后端未返回产品编号', 'Backend did not return product id'))
    }
    await loadProducts()
    newApp.product = name
    productVisible.value = false
    newProduct.productName = ''
    newProduct.productCategory = ''
    newProduct.functionUnit = '1 t'
    ElMessage.success(t('产品已创建并选中，可直接提交申请', 'Product created and selected; ready to apply'))
  } catch (e) {
    const message = e instanceof Error ? e.message : t('请稍后重试', 'Please try again later')
    ElMessage.error(t('产品创建失败：', 'Failed to create product: ') + message)
  } finally {
    productSubmitting.value = false
  }
}

async function onApply() {
  if (!newApp.product.trim()) {
    ElMessage.warning(t('请输入产品名称', 'Enter product name'))
    return
  }
  submitting.value = true
  try {
    const created: any = await request.post('/v1/enterprise/passport/apply', {
      product: newApp.product.trim(),
      standard: newApp.standard,
      dataPackageId: newApp.dataPackageId === '' ? undefined : newApp.dataPackageId
    })
    const no = created?.data?.no
    if (created?.code !== 0 || !no) throw new Error(created?.message || t('后端未返回申请编号', 'Backend did not return app no.'))
    try {
      const submitted: any = await request.post('/v1/enterprise/passport/submit/' + encodeURIComponent(no))
      if (submitted?.code !== 0 || !submitted?.data?.status) throw new Error(submitted?.message || t('后端未确认省审提交结果', 'Backend did not confirm submit'))
      ElMessage.success(submitted?.data?.msg || t('护照申请已提交省厅初审', 'Submitted to provincial review'))
      applyVisible.value = false
      newApp.product = ''
    } catch (e: any) {
      ElMessage.error(t('草稿已保存，但提交省审失败：', 'Draft saved but provincial submit failed: ') + (e?.message || t('请稍后重试', 'Please try again later')))
      applyVisible.value = false
    }
    await loadApps()
  } catch (e: any) {
    ElMessage.error(t('护照申请创建失败：', 'Failed to create app: ') + (e?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    submitting.value = false
  }
}

const publicBase = ref(location.origin)
const baseOrigin = computed(() => publicBase.value)
const baseHost = computed(() => publicBase.value.replace(/^https?:\/\//, ''))
const lanVisible = ref(false)
const lanInput = ref(getPublicOverride())

function verifyUrlFor(row: AppRow) {
  return row.token ? `${publicBase.value}/verify/${encodeURIComponent(row.token)}` : ''
}
function saveLan() {
  setPublicOrigin(lanInput.value)
  publicOrigin().then(value => { publicBase.value = value })
  lanVisible.value = false
  ElMessage.success(t('扫码地址已更新', 'QR address updated'))
}
function resetLan() {
  setPublicOrigin('')
  lanInput.value = ''
  publicOrigin().then(value => { publicBase.value = value })
  lanVisible.value = false
  ElMessage.info(t('已恢复自动检测的局域网地址', 'Auto-detected LAN address restored'))
}
function goVerify(row: AppRow) {
  if (!row.token) {
    ElMessage.info(t('后端未提供该护照的验真令牌', 'Backend did not provide verify token for this passport'))
    return
  }
  router.push('/verify/' + encodeURIComponent(row.token))
}

const detailVisible = ref(false)
const detailRow = ref<AppRow | null>(null)
function onDetail(row: AppRow) {
  detailRow.value = row
  detailVisible.value = true
}
function downloadAttachment(file: Attachment) {
  if (!file.fileId) return
  downloadFileById(file.fileId, file.name).catch(() =>
    ElMessage.error(t('附件下载失败，请确认登录状态', 'Download failed, please check login status')))
}

onMounted(async () => {
  publicBase.value = await publicOrigin()
  await Promise.all([loadApps(), loadProducts()])
  await loadPackages()
})

watch(() => newApp.product, () => {
  newApp.dataPackageId = ''
  if (applyVisible.value) void loadPackages()
})
</script>

<style scoped lang="scss">
.load-error { margin-bottom: 16px; }
.pp-grid { display: grid; grid-template-columns: minmax(0, 6fr) minmax(0, 7fr); gap: 16px; align-items: stretch; }
.issued-card { border-radius: var(--qn-radius); overflow: hidden; box-shadow: var(--qn-shadow); min-width: 0; display: flex; flex-direction: column; }
.ic-ribbon { background: linear-gradient(90deg, #00b581, #00d1ff); color: #05231d; font-size: 10.5px; font-weight: 700; letter-spacing: 3px; text-align: center; padding: 9px 0; }
.ic-main { flex: 1; display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 18px; padding: 28px 28px 22px; background: linear-gradient(150deg, #fbfdfc 0%, #e9f4ef 100%); position: relative; }
.ic-info { position: relative; z-index: 1; min-width: 0; }
.ic-title { font-size: 28px; font-weight: 800; letter-spacing: 6px; color: #063b31; }
.ic-sub { font-size: 11.5px; color: #667d7a; letter-spacing: 1.5px; margin: 6px 0 16px; }
.ic-row { display: flex; justify-content: space-between; gap: 12px; padding: 8px 0; border-bottom: 1px dashed #d6e6e0; font-size: 13px;
  label { color: #729089; white-space: nowrap; }
  b { color: #17332e; text-align: right; font-weight: 600; }
  b.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12.5px; letter-spacing: 1px; }
  b.carbon { color: #009c6d; font-size: 18px; } }
.ic-btn { margin-top: 18px; background: #00795c; border-color: #00795c; color: #fff; font-weight: 600; }
.ic-qr { position: relative; z-index: 1; display: flex; flex-direction: column; align-items: center; gap: 6px; align-self: start; }
.qr-svg { border-radius: 10px; background: #fff; padding: 6px; box-shadow: var(--qn-shadow); }
.ic-qr-tip { font-size: 12px; font-weight: 700; color: #063b31; letter-spacing: 2px; }
.ic-qr-token, .ic-qr-host { font-size: 10.5px; color: #7c948e; }
.ic-qr-lan { font-size: 10.5px; color: #64748b; }
.ic-qr-set { font-size: 11px; color: #64748b; height: auto; padding: 0; }
.ic-qr-empty { max-width: 130px; text-align: center; font-size: 11px; line-height: 1.6; color: #7c948e; padding: 20px 0; }
.ic-foot { display: flex; flex-wrap: wrap; gap: 8px 18px; padding: 12px 20px; background: #063b31; color: #8cd3bd; font-size: 11px; }
.issued-empty { display: grid; place-items: center; min-height: 260px; }
.flow-card { display: flex; flex-direction: column; min-width: 0; }
.fc-meta { display: flex; flex-wrap: wrap; gap: 6px 14px; font-size: 12.5px; color: var(--qn-text-2); margin-bottom: 18px; }
.fc-no { color: var(--qn-primary-dark); font-weight: 600; }
.fc-steps { margin: 4px 0 8px; }
.fc-tip { margin-top: 14px; padding: 11px 14px; border-radius: 10px; display: flex; align-items: center; gap: 8px; font-size: 12px; color: #5c6b82; background: #f2f5f9; border: 1px dashed var(--qn-border); }
.fc-btn { margin-top: 16px; align-self: flex-start; }
.rec-tags { display: flex; gap: 8px; flex-wrap: wrap; }
.rec-scroll { overflow-x: auto; }
.no-cell { font-family: ui-monospace, Consolas, monospace; font-size: 12px; color: var(--qn-text); }
.status-cell { display: flex; align-items: center; gap: 10px; }
.status-bar { flex: 1; min-width: 60px; }
.status-pct { font-size: 11.5px; color: #64748b; font-variant-numeric: tabular-nums; width: 36px; text-align: right; }
.lan-note { font-size: 12.5px; line-height: 1.7; color: #475569; margin-bottom: 12px; }
.lan-input { width: 100%; }
.lan-cur { margin-top: 10px; font-size: 12px; color: #64748b; }
.attach-block { margin-top: 16px; padding: 14px 16px; background: #f5f8fc; border: 1px dashed #c9d9e8; border-radius: 10px; }
.attach-title { font-size: 12px; color: var(--qn-text-2); margin-bottom: 10px; }
.attach-item { display: flex; align-items: center; gap: 8px; padding: 6px 0; font-size: 13px; color: var(--qn-text); }
.attach-icon { color: var(--qn-primary); }
.attach-name { flex: 1; }
.attach-empty { color: var(--qn-text-3); font-size: 12px; padding: 8px 0; }
.product-pick { display: flex; gap: 8px; width: 100%; align-items: center; }
.product-empty-tip { margin-top: 6px; font-size: 12px; line-height: 1.6; color: var(--qn-text-3); }
.package-warn { margin-top: 6px; font-size: 12px; line-height: 1.6; color: #9a5b00; }
.pkg-warn { margin-bottom: 10px; }
:deep(.el-tag--success) { background: #e6f9f2; color: #00795c; border-color: #b3ebd9; }
:deep(.el-tag--warning) { background: #fff7e6; color: #9a5b00; border-color: #ffe1a6; }
:deep(.el-tag--danger) { background: #fdecec; color: #a9271b; border-color: #f6c6c0; }
:deep(.el-tag--primary) { background: #e6f7ff; color: #00659a; border-color: #b3e3f7; }
:deep(.el-tag--info) { background: #eef2f7; color: #5c6b82; border-color: #d8e0ea; }
@media (max-width: 1100px) { .pp-grid { grid-template-columns: minmax(0, 1fr); } }
</style>
