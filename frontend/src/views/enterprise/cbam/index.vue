<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">CBAM 正式期申报</div>
      <div class="sub">安装设施注册 · 年度申报 · 应购证书测算（2026-01-01 正式期，50 t 以下豁免，EUA 参考价联动）</div>
    </div>

    <div class="top-row">
      <el-card class="rule-card" shadow="never">
        <div class="rule-line">
          <span>申报年度</span>
          <el-select v-model="year" style="width: 110px" @change="loadRule">
            <el-option v-for="y in years" :key="y" :label="y + ' 年'" :value="y" />
          </el-select>
          <el-tag type="success" round>CBAM 因子 {{ rule.freeAllowancePct }}%</el-tag>
          <el-tag type="warning" round>EUA {{ rule.euaPrice }} €/t</el-tag>
          <el-tag type="info" round>豁免线 {{ rule.exemptThreshold }} t/年</el-tag>
        </div>
      </el-card>
      <el-alert type="info" :closable="false" show-icon class="xborder"
        title="跨境合规：正式申报前需按欧盟要求做字段最小化、标识脱敏与第三方核查；本页数据仅用于测算与内部留档" />
    </div>

    <div class="grid">
      <div class="page-card">
        <div class="page-card-title">
          <h3>安装设施</h3>
          <el-button size="small" type="primary" plain @click="instVisible = true">注册设施</el-button>
        </div>
        <el-table :data="installations" size="small" stripe v-loading="loadingInst" max-height="300">
          <el-table-column prop="installation_code" label="设施编号" width="150" />
          <el-table-column prop="name" label="名称" min-width="140" />
          <el-table-column prop="cn_code" label="CN 编码" width="100" />
          <el-table-column prop="capacity" label="产能(t/a)" width="110" />
          <el-table-column prop="status" label="状态" width="100" />
        </el-table>
      </div>

      <div class="page-card">
        <div class="page-card-title"><h3>年度申报测算</h3></div>
        <el-form label-width="110px" label-position="left">
          <el-form-item label="产品名称"><el-input v-model="decl.productName" /></el-form-item>
          <el-form-item label="CN 编码"><el-input v-model="decl.cnCode" placeholder="如 7207 10 00" /></el-form-item>
          <el-form-item label="出口量"><el-input-number v-model="decl.exportQty" :min="0" :step="10" style="width:55%" /><span class="unit">t</span></el-form-item>
          <el-form-item label="直接排放"><el-input-number v-model="decl.directEmission" :min="0" :step="10" style="width:55%" /><span class="unit">tCO₂e</span></el-form-item>
          <el-form-item label="间接排放"><el-input-number v-model="decl.indirectEmission" :min="0" :step="10" style="width:55%" /><span class="unit">tCO₂e</span></el-form-item>
          <el-form-item>
            <el-button type="primary" :loading="computing" @click="compute">测算并保存申报</el-button>
          </el-form-item>
        </el-form>
        <el-descriptions v-if="declResult" :column="2" border size="small" class="result">
          <el-descriptions-item label="隐含排放">{{ declResult.embeddedEmission }} tCO₂e</el-descriptions-item>
          <el-descriptions-item label="CBAM 因子">{{ declResult.freeAllowancePct }}%</el-descriptions-item>
          <el-descriptions-item label="年度累计出口">{{ declResult.annualExportQty }} t</el-descriptions-item>
          <el-descriptions-item label="50t 豁免">{{ declResult.exempt ? '是（免购证书）' : '否' }}</el-descriptions-item>
          <el-descriptions-item label="间接排放计入">{{ declResult.indirectIncluded ? '是' : '否（钢铁/铝仅直接）' }}</el-descriptions-item>
          <el-descriptions-item label="应购证书成本">{{ declResult.certificateCost }} €</el-descriptions-item>
        </el-descriptions>
      </div>
    </div>

    <div class="page-card decl-list">
      <div class="page-card-title"><h3>申报记录</h3><el-button size="small" @click="loadDeclarations">刷新</el-button></div>
      <el-table :data="declarations" size="small" stripe max-height="320">
        <el-table-column prop="period_year" label="年度" width="80" />
        <el-table-column prop="product_name" label="产品" min-width="140" />
        <el-table-column prop="export_qty" label="出口量(t)" width="110" />
        <el-table-column prop="embedded_emission" label="隐含排放(tCO₂e)" width="140" />
        <el-table-column prop="certificate_cost" label="证书成本(€)" width="130" />
        <el-table-column prop="exempt" label="豁免" width="80">
          <template #default="{ row }">{{ row.exempt ? '是' : '否' }}</template>
        </el-table-column>
        <el-table-column prop="status" label="状态" width="100" />
      </el-table>
    </div>

    <el-dialog v-model="instVisible" title="注册 CBAM 安装设施" width="520px">
      <el-form label-width="100px">
        <el-form-item label="设施编号"><el-input v-model="inst.installationCode" placeholder="留空自动生成" /></el-form-item>
        <el-form-item label="名称"><el-input v-model="inst.name" /></el-form-item>
        <el-form-item label="CN 编码"><el-input v-model="inst.cnCode" /></el-form-item>
        <el-form-item label="所在地区"><el-input v-model="inst.countryRegion" /></el-form-item>
        <el-form-item label="年产能"><el-input-number v-model="inst.capacity" :min="0" style="width:60%" /><span class="unit">t/a</span></el-form-item>
        <el-form-item label="工艺路线"><el-input v-model="inst.processRoute" /></el-form-item>
        <el-form-item label="母公司"><el-input v-model="inst.parentCompany" /></el-form-item>
        <el-form-item label="核查机构"><el-input v-model="inst.verifier" /></el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="instVisible = false">取消</el-button>
        <el-button type="primary" :loading="savingInst" @click="saveInstallation">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import request from '@/utils/request'

const years = [2026, 2027, 2028, 2029, 2030, 2031, 2032, 2033, 2034]
const year = ref(2026)
const rule = reactive<any>({ freeAllowancePct: 97.5, euaPrice: 87.27, exemptThreshold: 50 })
const installations = ref<any[]>([])
const declarations = ref<any[]>([])
const loadingInst = ref(false)
const computing = ref(false)
const savingInst = ref(false)
const instVisible = ref(false)
const declResult = ref<any>(null)

const decl = reactive({ productName: '粗钢（钢坯）', cnCode: '7207', exportQty: 120, directEmission: 2100, indirectEmission: 340 })
const inst = reactive({ installationCode: '', name: '贵阳钢厂一厂', cnCode: '7207', countryRegion: '中国', capacity: 1200000, processRoute: '高炉-转炉', parentCompany: '黔能钢铁集团', verifier: '中环低碳核查中心' })

async function loadRule() {
  try {
    const r: any = await request.get('/v1/enterprise/cbam/rule', { params: { year: year.value } })
    Object.assign(rule, r?.data ?? {})
  } catch { /* 保留默认 */ }
}
async function loadInstallations() {
  loadingInst.value = true
  try {
    const r: any = await request.get('/v1/enterprise/cbam/installations')
    installations.value = Array.isArray(r?.data) ? r.data : []
  } catch { installations.value = [] } finally { loadingInst.value = false }
}
async function loadDeclarations() {
  try {
    const r: any = await request.get('/v1/enterprise/cbam/declarations')
    declarations.value = Array.isArray(r?.data) ? r.data : []
  } catch { declarations.value = [] }
}
async function saveInstallation() {
  savingInst.value = true
  try {
    await request.post('/v1/enterprise/cbam/installations', { ...inst })
    ElMessage.success('安装设施已注册')
    instVisible.value = false
    await loadInstallations()
  } catch (e: any) {
    ElMessage.error('注册失败：' + (e?.message || '请稍后重试'))
  } finally { savingInst.value = false }
}
async function compute() {
  computing.value = true
  try {
    const r: any = await request.post('/v1/enterprise/cbam/declarations', { ...decl, periodYear: year.value })
    declResult.value = r?.data ?? null
    ElMessage.success('申报已保存')
    await loadDeclarations()
  } catch (e: any) {
    ElMessage.error('申报失败：' + (e?.message || '请稍后重试'))
  } finally { computing.value = false }
}
onMounted(() => { loadRule(); loadInstallations(); loadDeclarations() })
</script>

<style scoped lang="scss">
.top-row { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 16px; margin-bottom: 16px; align-items: stretch; }
.rule-card { min-width: 0; :deep(.el-card__body) { padding: 14px 18px; } }
.rule-line { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.xborder { height: 100%; }
.grid { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: 16px; align-items: start; }
.page-card { min-width: 0; overflow: hidden; }
.decl-list { margin-top: 16px; }
.unit { margin-left: 10px; color: var(--qn-text-3); font-size: 12px; }
.result { margin-top: 10px; }
@media (max-width: 1200px) { .top-row, .grid { grid-template-columns: 1fr; } }
</style>
