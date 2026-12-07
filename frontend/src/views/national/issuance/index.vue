<template>
  <div class="page">
    <div class="hero-banner">
      <div class="title">{{ t('终审与发证中心', 'Final Review & Issuance Center') }}</div>
      <div class="sub">{{ t('终审决定与签发结果均由后端返回；接口失败时不生成护照号、防伪令牌或哈希', 'Final review decisions and issuance results are returned by the backend. When API fails, no passport number, anti-counterfeit token or hash is generated.') }}</div>
    </div>

    <el-alert v-if="pendingError" class="error-alert" :title="t('待终审清单加载失败', 'Failed to load pending review list')" type="error" show-icon :closable="false" />
    <el-alert v-if="issuedError" class="error-alert" :title="t('已签发护照加载失败', 'Failed to load issued passports')" type="error" show-icon :closable="false" />
    <el-alert v-if="certError" class="error-alert" :title="t('CBAM 证书加载失败', 'Failed to load CBAM certificates')" type="error" show-icon :closable="false" />

    <div class="stat-grid">
      <StatCard :label="t('待终审申请', 'Pending Review Applications')" :value="pending.length" icon="DocumentChecked" tint="#ff5f56" :suffix="t(' 件', ' items')" :animated="false" />
      <StatCard :label="t('今日已签发', 'Issued Today')" :value="todayIssued" icon="Medal" tint="#00b581" :suffix="t(' 本', ' passports')" :extra="t('按后端签发时间统计', 'Counted by backend issue time')" :animated="false" />
      <StatCard v-if="maxChainSeq !== null" :label="t('当前列表最大存证区块', 'Max BlockSeq in Current List')" :value="maxChainSeq ?? 0" icon="Link" tint="#00d1ff" :extra="t('来自已签发记录', 'From issued records')" :animated="false" />
      <StatCard :label="t('累计签发护照', 'Total Passports Issued')" :value="issuedList.length" icon="Stamp" tint="#ffb020" :suffix="t(' 本', ' passports')" :extra="t('当前签发接口返回值', 'Current issuance API return')" :animated="false" />
    </div>

    <div class="page-card">
      <el-tabs v-model="tab">
        <el-tab-pane :label="t('待终审清单', 'Pending Review List')" name="pending">
          <el-table :data="pending" size="small" v-loading="loading" :empty-text="t('暂无待终审申请', 'No pending review applications')">
            <el-table-column prop="applicationNo" :label="t('申请单号', 'Application No.')" width="160">
              <template #default="{ row }"><b class="mono">{{ row.applicationNo }}</b></template>
            </el-table-column>
            <el-table-column prop="entName" :label="t('申请企业', 'Applicant Enterprise')" min-width="180" />
            <el-table-column prop="productName" :label="t('产品 / 声明单位', 'Product / Declared Unit')" min-width="140" />
            <el-table-column prop="period" :label="t('核算期', 'Accounting Period')" width="110" />
            <el-table-column :label="t('碳足迹', 'Carbon Footprint')" width="130">
              <template #default="{ row }"><b class="green">{{ row.totalCo2e || '—' }}</b><span class="dim"> tCO2e</span></template>
            </el-table-column>
            <el-table-column :label="t('复核结论', 'Verifier Conclusion')" width="110">
              <template #default="{ row }">
                <el-tag :type="row.agencyConclusion === 'PASSED' ? 'success' : row.agencyConclusion === 'REJECTED' ? 'danger' : 'info'" size="small" round>
                  {{ row.agencyConclusion === 'PASSED' ? t('复核通过', 'Verified Passed') : row.agencyConclusion === 'REJECTED' ? t('复核退回', 'Verified Returned') : t('暂无结论', 'No Conclusion Yet') }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column :label="t('终审操作', 'Final Review Action')" width="220" fixed="right">
              <template #default="{ row }">
                <el-button link type="success" size="small" @click="openDecide(row, true)">{{ t('通过并签发', 'Approve & Issue') }}</el-button>
                <el-button link type="danger" size="small" @click="openDecide(row, false)">{{ t('驳回', 'Reject') }}</el-button>
              </template>
            </el-table-column>
          </el-table>
          <div class="note-row">
            <el-icon><InfoFilled /></el-icon>
            <span>{{ t('签发编号、防伪令牌与哈希链信息仅展示后端 /api/v1/national/issuance/decide 的真实返回结果。', 'Issuance No., anti-counterfeit token and hash chain info only show the real response from /api/v1/national/issuance/decide.') }}</span>
          </div>
        </el-tab-pane>

        <el-tab-pane :label="t('已签发护照', 'Issued Passports')" name="issued">
          <el-table :data="issuedList" size="small" v-loading="loading" :empty-text="t('暂无已签发护照', 'No issued passports')">
            <el-table-column prop="applicationNo" :label="t('申请单号', 'Application No.')" width="160">
              <template #default="{ row }"><b class="mono">{{ row.applicationNo }}</b></template>
            </el-table-column>
            <el-table-column prop="passportNo" :label="t('护照编号', 'Passport No.')" width="170">
              <template #default="{ row }"><el-tag type="success" size="small" effect="plain" round>{{ row.passportNo || '—' }}</el-tag></template>
            </el-table-column>
            <el-table-column prop="entName" :label="t('持证企业', 'Holder Enterprise')" min-width="180" />
            <el-table-column prop="productName" :label="t('产品', 'Product')" min-width="130" />
            <el-table-column :label="t('存证区块', 'Blockchain Seq')" width="120">
              <template #default="{ row }"><span class="mono">{{ row.chainSeq == null ? '—' : '#' + row.chainSeq }}</span></template>
            </el-table-column>
            <el-table-column :label="t('签发时间', 'Issue Time')" width="160"><template #default="{ row }">{{ fmt(row.issueTime) }}</template></el-table-column>
            <el-table-column :label="t('验真与文件', 'Verify & Files')" width="220" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" :disabled="!row.verifyToken" @click="openVerify(row.verifyToken)">{{ t('扫码验真', 'Scan to Verify') }}</el-button>
                <el-button link type="success" size="small" @click="downloadPassportDocument(row.applicationNo)">{{ t('护照文件', 'Passport File') }}</el-button>
              </template>
            </el-table-column>
          </el-table>
        </el-tab-pane>

        <el-tab-pane label="CBAM Certificates" name="cbamCert">
          <div class="cert-toolbar">
            <span class="note-row plain">{{ t('流程：登记核查报告 → 签发证书（自动渲染文件并上链）→ 下载 / 公开验真。验真码仅在签发时与证书文件中可见。', 'Process: register verifier report → issue certificate (auto-render file & chain upload) → download / public verification. Verify code only visible at issuance and in the certificate file.') }}</span>
            <div class="cert-actions">
              <el-button size="small" type="primary" plain @click="openReport">{{ t('登记核查报告', 'Register Verifier Report') }}</el-button>
              <el-button size="small" :loading="certLoading || cbamPendingLoading" @click="reloadCbam">{{ t('刷新', 'Refresh') }}</el-button>
            </div>
          </div>

          <div class="sub-title">{{ t('待签发核查报告', 'Pending Verifier Reports') }}（{{ pendingTotal }}）</div>
          <el-table :data="pendingReports" size="small" v-loading="cbamPendingLoading" :empty-text="t('暂无待签发报告，请先登记核查报告', 'No pending reports. Please register a verifier report first')">
            <el-table-column prop="report_no" :label="t('报告编号', 'Report No.')" width="170">
              <template #default="{ row }"><b class="mono">{{ row.report_no }}</b></template>
            </el-table-column>
            <el-table-column prop="org_name" :label="t('企业', 'Enterprise')" min-width="160" />
            <el-table-column prop="period_year" :label="t('年度', 'Year')" width="80" />
            <el-table-column :label="t('核查排放(kg)', 'Verified Emissions (kg)')" width="130">
              <template #default="{ row }">{{ Number(row.verified_co2e || 0).toLocaleString() }}</template>
            </el-table-column>
            <el-table-column :label="t('应购量(t)', 'Required Purchase (t)')" width="110">
              <template #default="{ row }"><b class="green">{{ fmtVolume(row.purchased_co2e) }}</b></template>
            </el-table-column>
            <el-table-column prop="eua_price_eur" label="EUA(€/t)" width="100" />
            <el-table-column :label="t('操作', 'Actions')" width="110" fixed="right">
              <template #default="{ row }">
                <el-button link type="success" size="small" @click="openIssue(row)">{{ t('签发证书', 'Issue Certificate') }}</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination v-if="pendingTotal > pendingSize" class="pagination" layout="total, prev, pager, next"
                         :total="pendingTotal" :current-page="pendingPage" :page-size="pendingSize"
                         @current-change="onPendingPage" />

          <div class="sub-title">{{ t('已签发证书', 'Issued Certificates') }}（{{ certTotal }}）</div>
          <el-table :data="certs" size="small" v-loading="certLoading" :empty-text="t('暂无 CBAM 证书', 'No CBAM certificates')">
            <el-table-column prop="cert_no" :label="t('证书编号', 'Certificate No.')" width="200">
              <template #default="{ row }"><b class="mono">{{ row.cert_no }}</b></template>
            </el-table-column>
            <el-table-column prop="org_name" :label="t('履约企业', 'Compliant Enterprise')" min-width="170" />
            <el-table-column prop="period_year" :label="t('覆盖年度', 'Covered Year')" width="90" />
            <el-table-column :label="t('产品 / CN 编码', 'Product / CN Code')" min-width="150">
              <template #default="{ row }">{{ row.product_name || '—' }}<span class="dim mono">{{ row.cn_code ? ' · ' + row.cn_code : '' }}</span></template>
            </el-table-column>
            <el-table-column :label="t('可抵销量', 'Deductible Volume')" width="110">
              <template #default="{ row }"><b class="green">{{ fmtVolume(row.volume_co2e) }}</b><span class="dim"> tCO₂e</span></template>
            </el-table-column>
            <el-table-column :label="t('状态', 'Status')" width="90">
              <template #default="{ row }">
                <el-tag :type="row.status === 'ISSUED' ? 'success' : row.status === 'REVOKED' ? 'danger' : 'info'" size="small" round>
                  {{ certStatusText(row.status) }}
                </el-tag>
              </template>
            </el-table-column>
            <el-table-column :label="t('签发时间', 'Issue Time')" width="160"><template #default="{ row }">{{ fmt(row.issue_time) }}</template></el-table-column>
            <el-table-column :label="t('操作', 'Actions')" width="220" fixed="right">
              <template #default="{ row }">
                <el-button link type="primary" size="small" :loading="downloadingId === row.id" @click="downloadCert(row)">{{ t('下载证书', 'Download') }}</el-button>
                <el-button link type="primary" size="small" @click="openCertVerify(row)">{{ t('验真页', 'Verify Page') }}</el-button>
                <el-button v-if="row.status === 'ISSUED'" link type="danger" size="small" @click="openRevoke(row)">{{ t('吊销', 'Revoke') }}</el-button>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination v-if="certTotal > certSize" class="pagination" layout="total, prev, pager, next"
                         :total="certTotal" :current-page="certPage" :page-size="certSize"
                         @current-change="onCertPage" />
        </el-tab-pane>

        <el-tab-pane :label="t('CBAM 申报审核', 'CBAM Declaration Review')" name="cbamDecl">
          <div class="cert-toolbar">
            <span class="note-row plain">{{ t('企业提交申报 → 国家受理（生成受理回执并上链）或驳回；回执文件由后端渲染，可在企业端下载。', 'Enterprise submits → national accepts (receipt rendered & chained) or rejects. Receipt file is rendered by backend and downloadable by the enterprise.') }}</span>
            <div class="cert-actions">
              <el-select v-model="declStatusFilter" :placeholder="t('全部状态', 'All statuses')" clearable style="width: 140px" @change="onDeclFilter">
                <el-option v-for="s in ['DRAFT', 'SUBMITTED', 'ACCEPTED', 'REJECTED']" :key="s" :label="dictLabel('CBAM_DECL_STATUS', s)" :value="s" />
              </el-select>
              <el-button size="small" :loading="declLoading" @click="loadDecls">{{ t('刷新', 'Refresh') }}</el-button>
            </div>
          </div>
          <el-alert v-if="declError" type="error" :closable="false" show-icon :title="t('CBAM 申报列表加载失败', 'Failed to load CBAM declarations')" class="error-alert" />
          <el-table :data="declList" size="small" v-loading="declLoading" :empty-text="t('暂无 CBAM 申报', 'No CBAM declarations')">
            <el-table-column :label="t('申报编号', 'Declaration No.')" width="185">
              <template #default="{ row }"><b class="mono">{{ declNo(row) }}</b></template>
            </el-table-column>
            <el-table-column prop="org_name" :label="t('申报企业', 'Enterprise')" min-width="160">
              <template #default="{ row }">{{ row.org_name }}<span class="dim">{{ row.city ? ' · ' + row.city : '' }}</span></template>
            </el-table-column>
            <el-table-column prop="period_year" :label="t('年度', 'Year')" width="80" />
            <el-table-column :label="t('产品 / CN 编码', 'Product / CN')" min-width="150">
              <template #default="{ row }">{{ row.product_name || '—' }}<span class="dim mono">{{ row.cn_code ? ' · ' + row.cn_code : '' }}</span></template>
            </el-table-column>
            <el-table-column :label="t('出口量(t)', 'Export (t)')" width="100">
              <template #default="{ row }">{{ Number(row.export_qty || 0).toLocaleString() }}</template>
            </el-table-column>
            <el-table-column :label="t('隐含排放(tCO₂e)', 'Embedded (tCO₂e)')" width="140">
              <template #default="{ row }">{{ Number(row.embedded_emission || 0).toLocaleString() }}</template>
            </el-table-column>
            <el-table-column :label="t('证书成本(€)', 'Cost (€)')" width="120">
              <template #default="{ row }">{{ Number(row.certificate_cost || 0).toLocaleString() }}</template>
            </el-table-column>
            <el-table-column :label="t('状态', 'Status')" width="100">
              <template #default="{ row }">
                <el-tooltip v-if="row.review_comment" :content="row.review_comment" placement="top">
                  <el-tag :type="statusTagType('CBAM_DECL_STATUS', row.status)" size="small">{{ dictLabel('CBAM_DECL_STATUS', row.status) }}</el-tag>
                </el-tooltip>
                <el-tag v-else :type="statusTagType('CBAM_DECL_STATUS', row.status)" size="small">{{ dictLabel('CBAM_DECL_STATUS', row.status) }}</el-tag>
              </template>
            </el-table-column>
            <el-table-column :label="t('报送时间', 'Submitted At')" width="160">
              <template #default="{ row }">{{ fmt(row.submit_time) }}</template>
            </el-table-column>
            <el-table-column :label="t('操作', 'Actions')" width="200" fixed="right">
              <template #default="{ row }">
                <template v-if="row.status === 'SUBMITTED'">
                  <el-button link type="success" size="small" :loading="declSubmitting === row.id" @click="approveDecl(row)">{{ t('受理', 'Accept') }}</el-button>
                  <el-button link type="danger" size="small" @click="openRejectDecl(row)">{{ t('驳回', 'Reject') }}</el-button>
                </template>
                <el-button v-if="row.receipt_file_id" link type="primary" size="small" @click="downloadDeclReceipt(row)">{{ t('受理回执', 'Receipt') }}</el-button>
                <span v-if="row.status === 'DRAFT'" class="dim">{{ t('待企业提交', 'Awaiting submission') }}</span>
              </template>
            </el-table-column>
          </el-table>
          <el-pagination v-if="declTotal > declSize" class="pagination" layout="total, prev, pager, next"
                         :total="declTotal" :current-page="declPage" :page-size="declSize"
                         @current-change="onDeclPage" />
        </el-tab-pane>
      </el-tabs>
    </div>

    <!-- 登记核查报告 -->
    <el-dialog v-model="reportVisible" :title="t('登记 CBAM 核查报告（国家端演示）', 'Register CBAM Verifier Report (National Demo)')" width="560px">
      <el-form label-width="130px" label-position="left">
        <el-form-item :label="t('企业', 'Enterprise')">
          <el-select v-model="reportForm.orgId" filterable :placeholder="t('选择企业', 'Select Enterprise')" style="width: 100%">
            <el-option v-for="o in orgs" :key="o.id" :label="`${o.name}（${o.city || '—'}）`" :value="o.id" />
          </el-select>
        </el-form-item>
        <el-form-item :label="t('覆盖年度', 'Covered Year')"><el-input-number v-model="reportForm.periodYear" :min="2024" :max="2040" /></el-form-item>
        <el-form-item :label="t('核查排放(kg)', 'Verified Emissions (kg)')"><el-input-number v-model="reportForm.verifiedCo2e" :min="0" :step="1000" style="width: 90%" /></el-form-item>
        <el-form-item :label="t('行业基准(kg)', 'Industry Benchmark (kg)')"><el-input-number v-model="reportForm.benchmarkCo2e" :min="0" :step="1000" style="width: 90%" /></el-form-item>
        <el-form-item :label="t('免费配额比例', 'Free Quota Ratio')"><el-input-number v-model="reportForm.freeQuotaPct" :min="0" :max="1" :step="0.005" :precision="3" /></el-form-item>
        <el-form-item label="EUA(€/t)"><el-input-number v-model="reportForm.euaPriceEur" :min="0" :step="1" :precision="2" /></el-form-item>
        <el-form-item :label="t('产品名称', 'Product Name')"><el-input v-model="reportForm.productName" :placeholder="t('如：钢坯/粗钢', 'e.g.: Billet / Crude Steel')" /></el-form-item>
        <el-form-item label="CN 编码"><el-input v-model="reportForm.cnCode" :placeholder="t('如：7206900000', 'e.g.: 7206900000')" /></el-form-item>
      </el-form>
      <div class="issue-tip"><el-icon><InfoFilled /></el-icon><span>{{ t('应购量 = max(核查排放 − 行业基准, 0) × (1 − 免费配额比例)，登记后进入待签发列表。', 'Required purchase = max(verified emissions − industry benchmark, 0) × (1 − free quota ratio). After registration it enters the pending issuance list.') }}</span></div>
      <template #footer>
        <el-button @click="reportVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="reportSubmitting" @click="submitReport">{{ t('登记', 'Register') }}</el-button>
      </template>
    </el-dialog>

    <!-- 签发证书 -->
    <el-dialog v-model="issueVisible" :title="t('签发 CBAM 应购证书', 'Issue CBAM Purchase Certificate')" width="520px">
      <el-descriptions :column="2" border size="small" v-if="issueRow">
        <el-descriptions-item :label="t('报告编号', 'Report No.')">{{ issueRow.report_no }}</el-descriptions-item>
        <el-descriptions-item :label="t('企业', 'Enterprise')">{{ issueRow.org_name }}</el-descriptions-item>
        <el-descriptions-item :label="t('年度', 'Year')">{{ issueRow.period_year }}</el-descriptions-item>
        <el-descriptions-item :label="t('应购量', 'Required Purchase')">{{ fmtVolume(issueRow.purchased_co2e) }} t</el-descriptions-item>
      </el-descriptions>
      <el-form label-width="90px" label-position="left" class="mt12">
        <el-form-item :label="t('产品名称', 'Product Name')"><el-input v-model="issueForm.productName" :placeholder="t('证书上展示的产品名', 'Product name shown on certificate')" /></el-form-item>
        <el-form-item label="CN 编码"><el-input v-model="issueForm.cnCode" :placeholder="t('海关 CN 编码（可选）', 'Customs CN code (optional)')" /></el-form-item>
      </el-form>
      <div class="issue-tip">
        <el-icon><Medal /></el-icon>
        <span>{{ t('签发后自动生成证书编号、6 位验真码与 verify_hash，渲染证书文件并写入哈希链。', 'After issuance, auto-generate certificate No., 6-digit verify code and verify_hash, render certificate file and write to hash chain.') }}</span>
      </div>
      <template #footer>
        <el-button @click="issueVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="primary" :loading="issueSubmitting" @click="submitIssue">{{ t('确认签发', 'Confirm Issuance') }}</el-button>
      </template>
    </el-dialog>

    <!-- 吊销证书 -->
    <el-dialog v-model="revokeVisible" :title="t('吊销 CBAM 证书', 'Revoke CBAM Certificate')" width="480px">
      <el-descriptions :column="1" border size="small" v-if="revokeRow">
        <el-descriptions-item :label="t('证书编号', 'Certificate No.')">{{ revokeRow.cert_no }}</el-descriptions-item>
        <el-descriptions-item :label="t('企业', 'Enterprise')">{{ revokeRow.org_name }}</el-descriptions-item>
      </el-descriptions>
      <el-input v-model="revokeReason" type="textarea" :rows="3" class="mt12" :placeholder="t('请填写吊销原因（将随证书状态留痕）', 'Please fill in revocation reason (will be recorded with certificate status)')" />
      <template #footer>
        <el-button @click="revokeVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="danger" :loading="revokeSubmitting" @click="submitRevoke">{{ t('确认吊销', 'Confirm Revoke') }}</el-button>
      </template>
    </el-dialog>

    <!-- 驳回 CBAM 申报 -->
    <el-dialog v-model="declRejectVisible" :title="t('驳回 CBAM 申报', 'Reject CBAM Declaration')" width="480px">
      <el-descriptions :column="1" border size="small" v-if="declRejectRow">
        <el-descriptions-item :label="t('申报编号', 'Declaration No.')">{{ declNo(declRejectRow) }}</el-descriptions-item>
        <el-descriptions-item :label="t('申报企业', 'Enterprise')">{{ declRejectRow.org_name }}</el-descriptions-item>
      </el-descriptions>
      <el-input v-model="declRejectReason" type="textarea" :rows="3" class="mt12" :placeholder="t('请填写驳回原因（将同步企业端）', 'Please fill in rejection reason (will be shown to enterprise)')" />
      <template #footer>
        <el-button @click="declRejectVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button type="danger" :loading="declRejectSubmitting" @click="submitRejectDecl">{{ t('确认驳回', 'Confirm Reject') }}</el-button>
      </template>
    </el-dialog>

    <!-- 终审决定 -->
    <el-dialog v-model="decideVisible" :title="decideApprove ? t('终审通过与签发确认', 'Final Approve & Issue Confirmation') : t('终审驳回', 'Final Reject')" width="560px">
      <el-descriptions :column="2" border size="small" v-if="current">
        <el-descriptions-item :label="t('申请单号', 'Application No.')">{{ current.applicationNo }}</el-descriptions-item>
        <el-descriptions-item :label="t('核算期', 'Accounting Period')">{{ current.period || '—' }}</el-descriptions-item>
        <el-descriptions-item :label="t('申请企业', 'Applicant Enterprise')" :span="2">{{ current.entName }}</el-descriptions-item>
        <el-descriptions-item :label="t('产品', 'Product')">{{ current.productName }}</el-descriptions-item>
        <el-descriptions-item :label="t('碳足迹', 'Carbon Footprint')">{{ current.totalCo2e || '—' }} tCO2e</el-descriptions-item>
      </el-descriptions>
      <div v-if="!decideApprove" class="reject-box">
        <el-input v-model="rejectReason" type="textarea" :rows="3" :placeholder="t('请填写驳回原因（将退回核查机构并同步企业）', 'Please fill in rejection reason (will return to verifier and notify enterprise)')" />
      </div>
      <div v-else class="issue-tip">
        <el-icon><Medal /></el-icon>
        <span>{{ t('确认后由后端完成护照编号生成、哈希链存证、防伪令牌与签发记录保存。', 'After confirmation, the backend will generate passport No., hash chain notarization, anti-counterfeit token and save issuance record.') }}</span>
      </div>
      <template #footer>
        <el-button @click="decideVisible = false">{{ t('取消', 'Cancel') }}</el-button>
        <el-button :type="decideApprove ? 'primary' : 'danger'" :loading="deciding" @click="doDecide">
          {{ decideApprove ? t('确认签发', 'Confirm Issue') : t('确认驳回', 'Confirm Reject') }}
        </el-button>
      </template>
    </el-dialog>

    <!-- 护照预览：仅使用后端签发响应 -->
    <el-dialog v-model="ppVisible" width="820px" class="pp-dialog" :title="t('碳足迹护照 · 已签发', 'Carbon Footprint Passport · Issued')">
      <div class="passport" :key="ppNonce">
        <div class="pp-left">
          <div class="pp-kicker">CARBON FOOTPRINT PASSPORT</div>
          <div class="pp-title">{{ t('碳足迹护照', 'Carbon Footprint Passport') }}</div>
          <div class="pp-sub">{{ t('中国国家级终审签发 · 欧盟/国际互认', 'Issued by China National Final Review · EU / International Mutual Recognition') }}</div>
          <div class="pp-field"><label>{{ t('护照编号', 'Passport No.') }}</label><b>{{ pp.passportNo }}</b></div>
          <div class="pp-field"><label>{{ t('持证企业', 'Holder Enterprise') }}</label><b>{{ pp.entName }}</b></div>
          <div class="pp-field"><label>{{ t('产品 / 声明单位', 'Product / Declared Unit') }}</label><b>{{ pp.productName }} · 1t</b></div>
          <div class="pp-field"><label>{{ t('签发日期', 'Issue Date') }}</label><b>{{ fmt(pp.issuedAt) }}</b></div>
          <div class="pp-field"><label>{{ t('有效期至', 'Valid Until') }}</label><b>{{ fmt(pp.validTo) }}</b></div>
          <div class="pp-field"><label>{{ t('存证区块', 'Blockchain Seq') }}</label><b class="big">{{ pp.chainSeq == null ? '—' : '#' + pp.chainSeq }}</b></div>
        </div>
        <div class="pp-right">
          <div class="qr-wrap">
            <qrcode-vue :value="verifyUrl" :size="180" level="M" render-as="svg" :margin="1" class="qr-svg" />
            <div class="qr-tip">{{ t('扫码验真 · 防伪令牌', 'Scan to Verify · Anti-counterfeit Token') }} {{ shortToken }}</div>
          </div>
          <div class="pp-meta">
            <div class="pm-row"><span>{{ t('存证哈希', 'Blockchain Hash') }}</span><b class="mono">{{ pp.hashValue || '—' }}</b></div>
            <div class="pm-row"><span>{{ t('签发信息', 'Issuer') }}</span><b>{{ pp.signer || '—' }}</b></div>
          </div>
          <img src="@/assets/seal/gov-seal.svg" class="pp-seal" alt="" />
        </div>
      </div>
      <template #footer>
        <el-button @click="ppVisible = false">{{ t('关闭', 'Close') }}</el-button>
        <el-button v-if="ppPassportFileId" type="success" plain @click="downloadPassportFileById(ppPassportFileId)">{{ t('下载护照文件', 'Download Passport File') }}</el-button>
        <el-button type="primary" plain :disabled="!pp.verifyToken" @click="openVerify(pp.verifyToken)">{{ t('打开公开验真页', 'Open Public Verify Page') }}</el-button>
      </template>
    </el-dialog>

    <!-- 扫码验真 -->
    <el-dialog v-model="verifyVisible" :title="t('扫码验真 · 公开验真页', 'Scan to Verify · Public Verify Page')" width="440px">
      <div class="verify-box" v-if="verifyToken">
        <qrcode-vue :value="verifyUrlFor" :size="190" level="M" render-as="svg" :margin="1" class="qr-svg" />
        <div class="verify-line">{{ t('防伪令牌', 'Anti-counterfeit Token') }}：<b class="mono">{{ verifyToken }}</b></div>
        <div class="verify-line dim">{{ t('验真地址', 'Verify URL') }}：{{ verifyUrlFor }}</div>
        <div class="verify-note">{{ t('使用微信 / 浏览器扫码即可打开公开验真页，核验护照哈希与签发记录。', 'Scan with WeChat / browser to open the public verify page and check the passport hash and issuance record.') }}</div>
        <div v-if="isLocalOrigin" class="verify-note lan-tip">{{ t('手机需与电脑连接同一 Wi-Fi；若扫码打不开，请配置可访问的公网或局域网地址。', 'Phone must be on the same Wi-Fi as the computer. If scanning fails, configure an accessible public or LAN address.') }}</div>
      </div>
      <template #footer>
        <el-button @click="verifyVisible = false">{{ t('关闭', 'Close') }}</el-button>
        <el-button type="primary" :disabled="!verifyToken" @click="goPublicVerify">{{ t('打开公开验真页', 'Open Public Verify Page') }}</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { InfoFilled, Medal } from '@element-plus/icons-vue'
import QrcodeVue from 'qrcode.vue'
import request, { unwrapData } from '@/utils/request'
import StatCard from '@/components/StatCard.vue'
import { downloadFileById } from '@/utils/file'
import { isLocalOrigin, publicOrigin } from '@/utils/publicUrl'
import { t } from '@/utils/i18n'
import { dictLabel, statusTagType } from '@/utils/statusDict'
import { errorMessage } from '@/types/api'

interface Row {
  id?: number
  applicationNo: string
  entName: string
  period: string
  productName: string
  totalCo2e: string | number
  intensity: string | number
  agencyConclusion: string
  status?: string
  passportNo?: string | null
  chainSeq?: number | null
  verifyToken?: string | null
  hashValue?: string
  signerName?: string
  issueTime?: string
  createTime?: string
}

interface Decision {
  applicationNo?: string
  approval?: boolean
  status?: string
  passportNo?: string
  verifyToken?: string
  hashChainSeq?: number | null
  hashValue?: string
  signer?: string
  issuedAt?: string
  validFrom?: string
  validTo?: string
  chainHash?: string
  validFrom?: string
  validTo?: string
  passportFileId?: number
  qrFileId?: number
  rejectReason?: string
}

const tab = ref('pending')
const pendingLoading = ref(false)
const issuedLoading = ref(false)
const loading = computed(() => pendingLoading.value || issuedLoading.value)
const pending = ref<Row[]>([])
const issuedList = ref<Row[]>([])
const pendingError = ref(false)
const issuedError = ref(false)

interface CertRow {
  id: number
  cert_no: string
  org_name: string
  period_year: number
  cn_code?: string
  product_name?: string
  volume_co2e: number
  status: string
  issue_time?: string
}
const certs = ref<CertRow[]>([])
const certLoading = ref(false)
const certPage = ref(1)
const certSize = ref(10)
const certTotal = ref(0)
const certError = ref(false)
const downloadingId = ref<number | null>(null)

interface PendingReport {
  id: number
  report_no: string
  org_name: string
  period_year: number
  verified_co2e: number
  benchmark_co2e: number
  purchased_co2e: number
  eua_price_eur?: number
  conclusion?: string
}
const pendingReports = ref<PendingReport[]>([])
const pendingPage = ref(1)
const pendingSize = ref(10)
const pendingTotal = ref(0)
const cbamPendingLoading = ref(false)
const orgs = ref<{ id: number; name: string; city?: string }[]>([])
const reportVisible = ref(false)
const reportSubmitting = ref(false)
const reportForm = reactive({
  orgId: null as number | null,
  periodYear: 2026,
  verifiedCo2e: 980000,
  benchmarkCo2e: 800000,
  freeQuotaPct: 0.975,
  euaPriceEur: 87.27,
  productName: '',
  cnCode: ''
})
const issueVisible = ref(false)
const issueSubmitting = ref(false)
const issueRow = ref<PendingReport | null>(null)
const issueForm = reactive({ productName: '', cnCode: '' })
const revokeVisible = ref(false)
const revokeSubmitting = ref(false)
const revokeRow = ref<CertRow | null>(null)
const revokeReason = ref('')

interface DeclRow {
  id: number
  org_id: number
  org_name: string
  city?: string
  period_year: number
  product_name?: string
  cn_code?: string
  export_qty?: number
  embedded_emission?: number
  certificate_cost?: number
  status: string
  submit_time?: string
  review_comment?: string
  receipt_file_id?: number | null
}
const declList = ref<DeclRow[]>([])
const declLoading = ref(false)
const declError = ref(false)
const declPage = ref(1)
const declSize = ref(10)
const declTotal = ref(0)
const declStatusFilter = ref('')
const declSubmitting = ref<number | null>(null)
const declRejectVisible = ref(false)
const declRejectSubmitting = ref(false)
const declRejectRow = ref<DeclRow | null>(null)
const declRejectReason = ref('')

interface DeclListResp {
  data?: DeclRow[]
  total?: number
}
interface DeclActionResp {
  code?: number
  msg?: string
  data?: { approved?: boolean; rejected?: boolean; already?: boolean; blockSeq?: number }
}

const decideVisible = ref(false)
const deciding = ref(false)
const decideApprove = ref(true)
const rejectReason = ref('')
const current = ref<Row | null>(null)

const ppVisible = ref(false)
const ppNonce = ref(0)
const ppPassportFileId = ref<number | null>(null)
const pp = reactive({
  passportNo: '',
  verifyToken: '',
  chainSeq: null as number | null,
  hashValue: '',
  entName: '',
  productName: '',
  issuedAt: '',
  validTo: '',
  signer: ''
})

const publicBase = ref(location.origin)
const verifyVisible = ref(false)
const verifyToken = ref('')
const verifyUrl = computed(() => pp.verifyToken ? `${publicBase.value}/verify/${encodeURIComponent(pp.verifyToken)}` : '')
const verifyUrlFor = computed(() => verifyToken.value ? `${publicBase.value}/verify/${encodeURIComponent(verifyToken.value)}` : '')
const shortToken = computed(() => (pp.verifyToken || '').slice(0, 12))

const todayIssued = computed(() => {
  const today = localDateString(new Date())
  return issuedList.value.filter((row) => String(row.issueTime || '').slice(0, 10) === today).length
})
const maxChainSeq = computed(() => {
  const values = issuedList.value.map((row) => row.chainSeq).filter((value): value is number => typeof value === 'number')
  return values.length ? Math.max(...values) : null
})

function fmt(value?: string | null) {
  return value ? String(value).replace('T', ' ').slice(0, 19) : '—'
}

function localDateString(date: Date) {
  const year = date.getFullYear()
  const month = String(date.getMonth() + 1).padStart(2, '0')
  const day = String(date.getDate()).padStart(2, '0')
  return `${year}-${month}-${day}`
}

function normalizeRow(value: Partial<Row> & { hashChainSeq?: number | null }): Row {
  return {
    id: value.id,
    applicationNo: value.applicationNo || '',
    entName: value.entName || '',
    period: value.period || '',
    productName: value.productName || '',
    totalCo2e: value.totalCo2e ?? '',
    intensity: value.intensity ?? '',
    agencyConclusion: value.agencyConclusion || '',
    status: value.status,
    passportNo: value.passportNo,
    chainSeq: value.hashChainSeq ?? value.chainSeq ?? null,
    verifyToken: value.verifyToken,
    hashValue: value.hashValue,
    signerName: value.signerName,
    issueTime: value.issueTime,
    createTime: value.createTime
  }
}

async function loadPending() {
  pendingLoading.value = true
  pendingError.value = false
  try {
    const data = unwrapData<Row[]>(await request.get('/v1/national/issuance/pending'))
    if (!Array.isArray(data)) throw new Error(t('待终审响应格式不正确', 'Invalid pending-review response'))
    pending.value = data.map((row) => normalizeRow(row))
  } catch {
    pending.value = []
    pendingError.value = true
  } finally {
    pendingLoading.value = false
  }
}

async function loadIssued() {
  issuedLoading.value = true
  issuedError.value = false
  try {
    const data = unwrapData<Row[]>(await request.get('/v1/national/issuance/issued'))
    if (!Array.isArray(data)) throw new Error(t('已签发响应格式不正确', 'Invalid issued list response'))
    issuedList.value = data.map((row) => normalizeRow(row))
  } catch {
    issuedList.value = []
    issuedError.value = true
  } finally {
    issuedLoading.value = false
  }
}

function openDecide(row: Row, approve: boolean) {
  current.value = row
  decideApprove.value = approve
  rejectReason.value = ''
  decideVisible.value = true
}

async function doDecide() {
  if (!current.value) return
  if (!decideApprove.value && !rejectReason.value.trim()) {
    ElMessage.warning(t('请填写驳回原因', 'Please fill in rejection reason'))
    return
  }

  deciding.value = true
  const application = current.value
  const approve = decideApprove.value
  const reason = rejectReason.value.trim()
  try {
    const data = unwrapData<Decision>(await request.post('/v1/national/issuance/decide', {
      applicationNo: application.applicationNo,
      approval: String(approve),
      entName: application.entName,
      period: application.period,
      productName: application.productName,
      totalCo2e: String(application.totalCo2e).replace(/,/g, ''),
      intensity: String(application.intensity),
      rejectReason: approve ? undefined : reason
    }))
    if (!data) throw new Error(t('终审接口未返回结果', 'Final review API returned no result'))

    if (approve) {
      if (data.status !== 'APPROVED' || !data.passportNo || !data.verifyToken) {
        throw new Error(t('后端未返回完整签发结果', 'Backend did not return complete issuance result'))
      }
      Object.assign(pp, {
        passportNo: data.passportNo,
        verifyToken: data.verifyToken,
        chainSeq: data.hashChainSeq ?? null,
        hashValue: data.hashValue || '',
        entName: application.entName,
        productName: application.productName,
        issuedAt: data.issuedAt || '',
        validTo: data.validTo || '',
        signer: data.signer || ''
      })
      decideVisible.value = false
      ppNonce.value += 1
      ppPassportFileId.value = data.passportFileId ?? null
      ppVisible.value = true
      ElMessage.success(t('国家终审通过，后端已签发护照并写入哈希链存证', 'National final review approved. Backend has issued passport and written to hash chain.'))
    } else {
      if (data.status !== 'REJECTED') throw new Error(t('后端未确认驳回结果', 'Backend did not confirm rejection result'))
      decideVisible.value = false
      ElMessage.warning(t('已驳回', 'Rejected') + '：' + (data.rejectReason || reason))
    }

    await Promise.all([loadPending(), loadIssued()])
  } catch (error: any) {
    ElMessage.error(t('终审操作失败', 'Final review operation failed') + '：' + (error?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    deciding.value = false
  }
}

function openVerify(token?: string | null) {
  if (!token) {
    ElMessage.info(t('该记录暂无后端签发的防伪令牌', 'This record has no anti-counterfeit token issued by backend'))
    return
  }
  verifyToken.value = token
  verifyVisible.value = true
}

function certStatusText(status?: string) {
  const map: Record<string, string> = { ISSUED: t('已签发', 'Issued'), REVOKED: t('已吊销', 'Revoked'), PENDING: t('待签发', 'Pending'), EXPIRED: t('已过期', 'Expired') }
  return map[status || ''] || status || '—'
}

function fmtVolume(kg?: number | string) {
  const n = Number(kg || 0) / 1000
  return n.toLocaleString(undefined, { maximumFractionDigits: 2 })
}

async function loadCerts() {
  certLoading.value = true
  certError.value = false
  try {
    const res: any = await request.get('/v1/national/cbam/cert/list', {
      params: { page: certPage.value, size: certSize.value }
    })
    const data = res?.data
    if (!Array.isArray(data)) throw new Error(t('证书响应格式不正确', 'Certificate response format is incorrect'))
    certs.value = data
    certTotal.value = Number(res?.total ?? data.length)
  } catch {
    certs.value = []
    certTotal.value = 0
    certError.value = true
  } finally {
    certLoading.value = false
  }
}

async function loadPendingReports() {
  cbamPendingLoading.value = true
  try {
    const res: any = await request.get('/v1/national/cbam/cert/pending', {
      params: { page: pendingPage.value, size: pendingSize.value }
    })
    const data = res?.data
    if (!Array.isArray(data)) throw new Error(t('待签发响应格式不正确', 'Pending issuance response format is incorrect'))
    pendingReports.value = data
    pendingTotal.value = Number(res?.total ?? data.length)
  } catch {
    pendingReports.value = []
    pendingTotal.value = 0
  } finally {
    cbamPendingLoading.value = false
  }
}

function onCertPage(next: number) {
  certPage.value = next
  void loadCerts()
}

function onPendingPage(next: number) {
  pendingPage.value = next
  void loadPendingReports()
}

async function loadOrgs() {
  try {
    const data = unwrapData<{ id: number; name: string; city?: string }[]>(await request.get('/v1/national/cbam/cert/orgs'))
    orgs.value = Array.isArray(data) ? data : []
  } catch {
    orgs.value = []
  }
}

async function reloadCbam() {
  await Promise.all([loadPendingReports(), loadCerts()])
}

function openReport() {
  reportVisible.value = true
  if (!orgs.value.length) void loadOrgs()
}

async function submitReport() {
  if (!reportForm.orgId) { ElMessage.warning(t('请选择企业', 'Please select enterprise')); return }
  if (!reportForm.periodYear) { ElMessage.warning(t('请填写覆盖年度', 'Please fill in covered year')); return }
  reportSubmitting.value = true
  try {
    const res: any = await request.post('/v1/national/cbam/cert/reports', { ...reportForm })
    if (res?.code !== 0) throw new Error(res?.message || t('登记失败', 'Registration failed'))
    ElMessage.success(t('核查报告 {no} 已登记，可签发证书', 'Verifier report {no} registered, can now issue certificate').replace('{no}', res.data?.reportNo || ''))
    reportVisible.value = false
    await loadPendingReports()
  } catch (e: any) {
    ElMessage.error(t('登记失败', 'Registration failed') + '：' + (e?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    reportSubmitting.value = false
  }
}

function openIssue(row: PendingReport) {
  issueRow.value = row
  issueForm.productName = ''
  issueForm.cnCode = ''
  issueVisible.value = true
}

async function submitIssue() {
  if (!issueRow.value) return
  issueSubmitting.value = true
  try {
    const res: any = await request.post('/v1/national/cbam/cert/issue', {
      reportId: issueRow.value.id,
      productName: issueForm.productName || undefined,
      cnCode: issueForm.cnCode || undefined
    })
    if (res?.code !== 0) throw new Error(res?.message || t('签发失败', 'Issuance failed'))
    issueVisible.value = false
    ElMessage.success(t('证书 {no} 已签发；验真码 {code}（仅本次显示，证书文件中可见）', 'Certificate {no} issued; verify code {code} (shown only this time, visible in certificate file)').replace('{no}', res.data?.certNo).replace('{code}', res.data?.verifyCode))
    await reloadCbam()
  } catch (e: any) {
    ElMessage.error(t('签发失败', 'Issuance failed') + '：' + (e?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    issueSubmitting.value = false
  }
}

function openRevoke(row: CertRow) {
  revokeRow.value = row
  revokeReason.value = ''
  revokeVisible.value = true
}

async function submitRevoke() {
  if (!revokeRow.value) return
  if (!revokeReason.value.trim()) { ElMessage.warning(t('请填写吊销原因', 'Please fill in revocation reason')); return }
  revokeSubmitting.value = true
  try {
    const res: any = await request.post(`/v1/national/cbam/cert/${revokeRow.value.id}/revoke`, { reason: revokeReason.value.trim() })
    if (res?.code !== 0) throw new Error(res?.message || t('吊销失败', 'Revocation failed'))
    revokeVisible.value = false
    ElMessage.success(t('证书已吊销', 'Certificate revoked'))
    await loadCerts()
  } catch (e: any) {
    ElMessage.error(t('吊销失败', 'Revocation failed') + '：' + (e?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    revokeSubmitting.value = false
  }
}

function openCertVerify(row: CertRow) {
  window.open(`/verify-cert?certNo=${encodeURIComponent(row.cert_no)}`, '_blank')
}

function declNo(row: DeclRow) {
  return `CBAM-DECL-${row.period_year || '2026'}-${String(row.id).padStart(6, '0')}`
}

async function loadDecls() {
  declLoading.value = true
  declError.value = false
  try {
    const res = await request.get('/v1/national/cbam/declarations', {
      params: { page: declPage.value, size: declSize.value, status: declStatusFilter.value || undefined }
    }) as DeclListResp
    const data = res?.data
    if (!Array.isArray(data)) throw new Error(t('申报列表响应格式不正确', 'Invalid declaration list response'))
    declList.value = data
    declTotal.value = Number(res?.total ?? data.length)
  } catch {
    declList.value = []
    declTotal.value = 0
    declError.value = true
  } finally {
    declLoading.value = false
  }
}

function onDeclFilter() {
  declPage.value = 1
  void loadDecls()
}

function onDeclPage(next: number) {
  declPage.value = next
  void loadDecls()
}

async function approveDecl(row: DeclRow) {
  declSubmitting.value = row.id
  try {
    const res = await request.post(`/v1/national/cbam/declarations/${row.id}/approve`, { comment: '' }) as DeclActionResp
    if (res?.code !== 0 || !res?.data?.approved) throw new Error(res?.msg || t('后端未确认受理结果', 'Backend did not confirm acceptance'))
    ElMessage.success(res.data.already
      ? t('该申报已受理', 'Already accepted')
      : t('已受理，受理回执已生成并写入哈希链（区块 #{seq}）', 'Accepted; receipt generated and written to hash chain (block #{seq})').replace('{seq}', String(res.data.blockSeq ?? '—')))
    await loadDecls()
  } catch (e) {
    ElMessage.error(t('受理失败', 'Accept failed') + '：' + errorMessage(e, t('请稍后重试', 'Please try again later')))
  } finally {
    declSubmitting.value = null
  }
}

function openRejectDecl(row: DeclRow) {
  declRejectRow.value = row
  declRejectReason.value = ''
  declRejectVisible.value = true
}

async function submitRejectDecl() {
  if (!declRejectRow.value) return
  if (!declRejectReason.value.trim()) {
    ElMessage.warning(t('请填写驳回原因', 'Please fill in rejection reason'))
    return
  }
  declRejectSubmitting.value = true
  try {
    const res = await request.post(`/v1/national/cbam/declarations/${declRejectRow.value.id}/reject`, { reason: declRejectReason.value.trim() }) as DeclActionResp
    if (res?.code !== 0 || !res?.data?.rejected) throw new Error(res?.msg || t('后端未确认驳回结果', 'Backend did not confirm rejection'))
    declRejectVisible.value = false
    ElMessage.success(t('申报已驳回', 'Declaration rejected'))
    await loadDecls()
  } catch (e) {
    ElMessage.error(t('驳回失败', 'Reject failed') + '：' + errorMessage(e, t('请稍后重试', 'Please try again later')))
  } finally {
    declRejectSubmitting.value = false
  }
}

async function downloadDeclReceipt(row: DeclRow) {
  if (!row.receipt_file_id) return
  try {
    await downloadFileById(row.receipt_file_id, `${declNo(row)}_CBAM申报受理回执.html`)
    ElMessage.success(t('受理回执已下载，可用浏览器「打印 → 另存为 PDF」归档', 'Receipt downloaded. Use browser "Print → Save as PDF" to archive.'))
  } catch (e) {
    ElMessage.error(t('回执下载失败', 'Receipt download failed') + '：' + errorMessage(e, t('请稍后重试', 'Please try again later')))
  }
}

async function downloadCert(row: CertRow) {
  downloadingId.value = row.id
  try {
    const res: any = await request.post(`/v1/national/cbam/cert/${row.id}/document`)
    if (res?.code !== 0 || !res.data?.fileId) throw new Error(res?.message || t('后端未返回证书文件', 'Backend did not return certificate file'))
    await downloadFileById(res.data.fileId, res.data.fileName || row.cert_no + '_CBAM Certificate.html')
    ElMessage.success(t('证书文件已下载，可用浏览器「打印 → 另存为 PDF」归档', 'Certificate file downloaded. Use browser "Print → Save as PDF" to archive.'))
    await loadCerts()
  } catch (e: any) {
    ElMessage.error(t('证书文件获取失败', 'Failed to get certificate file') + '：' + (e?.message || t('请稍后重试', 'Please try again later')))
  } finally {
    downloadingId.value = null
  }
}

async function downloadPassportFileById(fileId: number) {
  try {
    await downloadFileById(fileId, '碳足迹护照.html')
    ElMessage.success(t('护照文件已下载，可用浏览器「打印 → 另存为 PDF」归档', 'Passport file downloaded. Use browser "Print → Save as PDF" to archive.'))
  } catch (e) {
    ElMessage.error(t('护照文件下载失败', 'Passport download failed') + '：' + errorMessage(e, t('请稍后重试', 'Please try again later')))
  }
}

async function downloadPassportDocument(applicationNo: string) {
  try {
    const res = await request.get(`/v1/national/issuance/passport/${encodeURIComponent(applicationNo)}/document`) as {
      code?: number; msg?: string; data?: { passport_file_id?: number; file_name?: string }
    }
    if (res?.code !== 0 || !res.data?.passport_file_id) {
      throw new Error(res?.msg || t('后端未返回护照文件', 'Backend did not return passport file'))
    }
    await downloadFileById(res.data.passport_file_id, res.data.file_name || '碳足迹护照.html')
    ElMessage.success(t('护照文件已下载', 'Passport file downloaded'))
  } catch (e) {
    ElMessage.error(t('护照文件获取失败', 'Failed to get passport file') + '：' + errorMessage(e, t('请稍后重试', 'Please try again later')))
  }
}

function goPublicVerify() {
  if (!verifyToken.value) return
  window.open(verifyUrlFor.value, '_blank')
  verifyVisible.value = false
}

onMounted(async () => {
  publicBase.value = await publicOrigin()
  await Promise.all([loadPending(), loadIssued(), loadCerts(), loadPendingReports(), loadDecls()])
})
</script>

<style scoped lang="scss">
.mono { font-family: ui-monospace, Consolas, monospace; font-size: 12.5px; }
.green { color: var(--qn-primary); }
.dim { color: var(--qn-text-3); font-size: 12px; }
.note-row { margin-top: 14px; display: flex; align-items: center; gap: 8px; font-size: 12.5px; color: var(--qn-text-3); }
.note-row.plain { margin: 0; }
.cert-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 12px; margin-bottom: 10px; }
.cert-actions { display: flex; gap: 8px; }
.sub-title { margin: 14px 0 8px; font-size: 13px; font-weight: 700; color: var(--qn-text-2); }
.mt12 { margin-top: 12px; }
.reject-box { margin-top: 6px; }
.issue-tip { display: flex; align-items: center; gap: 10px; margin-top: 10px; padding: 12px 14px; border-radius: 10px; font-size: 13px; color: #0d7a5f; background: rgba(0, 181, 129, 0.08); border: 1px solid rgba(0, 181, 129, 0.2); }
.stat-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; margin-bottom: 16px; }
.error-alert { margin-bottom: 14px; }

.passport {
  display: grid;
  grid-template-columns: 7fr 5fr;
  border-radius: 18px;
  overflow: hidden;
  box-shadow: 0 24px 60px rgba(8, 34, 60, 0.22);
  min-height: 430px;
  animation: pp-in 0.8s cubic-bezier(0.22, 1, 0.36, 1) both;
}
@keyframes pp-in { from { opacity: 0; transform: translateY(18px) rotateX(8deg); } to { opacity: 1; transform: none; } }
.pp-left {
  padding: 34px;
  color: #eaf6f2;
  background:
    radial-gradient(360px 220px at 110% -10%, rgba(0, 209, 255, 0.4), transparent 60%),
    linear-gradient(150deg, #052e26 0%, #064a3d 48%, #073d33 100%);
  position: relative;
  &::before { content: ''; position: absolute; inset: 0; background-image: repeating-linear-gradient(108deg, transparent 0 18px, rgba(255,255,255,0.012) 18px 19px); }
}
.pp-kicker { font-size: 10px; letter-spacing: 4px; color: #70dfc0; }
.pp-title { font-size: 34px; font-weight: 800; letter-spacing: 10px; margin: 9px 0 4px; }
.pp-sub { font-size: 12px; color: #9ac8b8; letter-spacing: 2px; margin-bottom: 22px; }
.pp-field { display: flex; justify-content: space-between; align-items: baseline; gap: 12px; padding: 9px 0; border-bottom: 1px dashed rgba(120, 220, 190, 0.25); font-size: 13px;
  label { color: #86c5b1; white-space: nowrap; }
  b { color: #fff; font-variant-numeric: tabular-nums; text-align: right; &.big { color: #4ce6b8; font-size: 19px; } } }
.pp-right { background: #fdfefe; padding: 34px 28px; display: flex; flex-direction: column; align-items: center; gap: 14px; position: relative; }
.qr-wrap { text-align: center;
  .qr-svg { border-radius: 10px; box-shadow: 0 10px 26px rgba(8, 34, 60, 0.14); background: #fff; }
  .qr-tip { margin-top: 10px; font-size: 11.5px; color: var(--qn-text-3); letter-spacing: 1px; } }
.pp-meta { width: 100%; font-size: 12px; color: var(--qn-text-2);
  .pm-row { display: flex; justify-content: space-between; gap: 10px; padding: 7px 0; border-bottom: 1px dashed #e3ebf2;
    b { color: var(--qn-text); text-align: right; } .mono { font-size: 11px; } } }
.pp-seal { width: 106px; height: 106px; position: absolute; right: 22px; bottom: 18px; opacity: 0.9; transform: rotate(-8deg); }
@media (max-width: 700px) {
  .passport { grid-template-columns: 1fr; min-height: 0; }
  .pp-left, .pp-right { padding: 22px 18px; }
  .pp-right { align-items: flex-start; }
  .pp-title { font-size: 24px; letter-spacing: 4px; }
  .pp-seal { position: static; align-self: flex-end; margin-top: 6px; }
}

.verify-box { display: flex; flex-direction: column; align-items: center; gap: 10px; padding: 8px 0 4px; text-align: center;
  .qr-svg { border-radius: 10px; box-shadow: 0 8px 22px rgba(8, 34, 60, 0.14); background: #fff; padding: 6px; } }
.verify-line { font-size: 12.5px; color: var(--qn-text); &.dim { color: var(--qn-text-3); font-size: 11.5px; word-break: break-all; } }
.verify-note { margin-top: 4px; font-size: 11.5px; color: var(--qn-text-3); line-height: 1.7; }
.lan-tip { color: #64748b; padding-top: 4px; border-top: 1px dashed var(--qn-border); }
.pagination { margin-top: 14px; justify-content: flex-end; }
@media (max-width: 1100px) { .stat-grid { grid-template-columns: 1fr 1fr; } }
</style>
