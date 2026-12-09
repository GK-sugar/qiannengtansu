# 黔能碳溯 · 贵州省能源碳足迹溯源与全流程可信存证平台

前后端分离的碳足迹「双轨合规 + 多级溯源」系统，覆盖 **碳数据采集 → 智能核算 → 哈希链验真 → 电子护照 → 绿色金融** 全链路，面向贵州省重点产业（煤矿 / 新能源材料工厂），按 **企业端 / 省生态环境厅端 / 第三方核查机构端 / 国家级审批部门端 / 超级管理员端** 五端隔离，数据按国家 / 省 / 市 / 企业四级权限管控。

> 法规对齐：双碳工作意见（2030 碳达峰 / 2060 碳中和）、生态环境部《碳排放权交易管理办法（试行）》、环气候〔2025〕23 号（钢铁/水泥/铝冶炼纳入全国碳市场）、环气候〔2024〕30 号（碳足迹管理体系）、温室气体自愿减排交易管理办法（令第 31 号）、GB/T 32150/32151 核算系列；行业参考交规划发〔2022〕56 号、JR/T 0227—2021。

- 项目性质：两周极速开发课程实践 · 企业级 / 政务级 SaaS 演示平台。
- 文档单一入口：功能、数字与状态以本文件为准；原《功能清单与需求分析》《可持续优化方案》《产业链说明》已并入并删除。
- 数据库：Flyway V1~V56 连续迁移（V21 预留），单库 `qnct`。
- 部署：Nginx + Docker Compose，HTTPS/HSTS + SSE 流式 + 安全响应头。

## 角色功能模块树

权限三层：前端路由 `meta.roles` → 侧边栏菜单过滤 → 后端 Spring Security URL 级隔离（`/api/v1/{admin,gov,agency,enterprise,national}/**`）+ JWT 无状态鉴权；数据按 `data_scope` / `org_id` 做四级隔离。

### 企业端（18 个视图页 / 菜单 20 项）

```text
企业端
├─ 数据看板：活动数据、排放趋势、核算概览
├─ 碳数据填报：范围一/二/三月度活动数据录入、凭证留存
├─ 化验单识别：qwen3-vl-plus 读图抽取灰分/硫分/低位发热量；人工确认入库 + 商品煤阈值校验（未配 Key 明确返回 503）
├─ 碳排核算与报告：F1~F5 汇总、ECharts 饼/柱/趋势、国标/行标/团标切换全页联动重算、报告下载并写哈希链
├─ 能效对标：8 条现行国标 3 级限定值 + 平台四档判定（复用 `/energy` 接口）
├─ AI 碳管家：带企业上下文的 SSE 流式问答，未配 Key 走知识库降级
├─ 护照申请：填报 → 省审 → 复核 → 终审 → 发证状态机
├─ 供应链协同：供应商、物料流与采购数据协同
├─ Scope 3 分摊：7 条规则 + 物料流计算
├─ 物流追踪：公路/铁路/水运/航空/管道多式联运，默认 Canvas 底图绘轨迹，F4 折算
├─ 绿色金融：信誉分雷达图 + 预授信额度（F7/F8）
├─ ESG 披露：E/S/G 三栏实时聚合
├─ 出海数据包：按 CBAM 模板拼装并导出 Excel
├─ 整改计划与预算：AI 生成整改措施 + 分项预算（含 10% 预备费）
├─ 碳账户与履约：配额/履约/交易建模 + 履约自动对账
├─ 产品碳足迹与 EPD：足迹计算、声明与 EPD 核查
├─ CBAM 申报：设施注册、年度申报、50t 豁免与合规日历
├─ 瓦斯与合规：抽采/VAM/利用/销毁台账 + GB 21522 浓度/流量双阈值
├─ 证据链管理：发票/磅单/运单/化验单/照片逐条挂接业务对象
└─ 标准与政策库：方法学、政策、合规日历（共享页）
```

### 省生态环境厅端（10 页 + 移动执法 H5）

```text
省厅监管端
├─ 态势感知大屏：贵州 GeoJSON 热力图（F12）、滚动数字、行业排行；窄屏保持 1180px 横向滚动
├─ 市州碳排放详情：市州 / 行业下钻
├─ 智能初审台：与历史/行业基准比对，超 ±20% 标红并给出预警原因（F6）
├─ 核查派单：异常企业派单、任务跟踪、归档
├─ 核查工作台：抽样、发现项、整改（CAP）、EPD 核查
├─ 因子库管理：省级因子版本维护
├─ 电子签章：盖章叠加审批单并回传意见书
├─ 注册审批：企业/机构申请省级初审，通过后转报国家
├─ 标准与政策库：共享查询页
└─ 移动执法 H5：GPS 定位校验企业范围，打卡判定（F9）
```

### 第三方核查机构端（4 页；能效对标复用企业端页面）

```text
核查机构端
├─ 数据看板：待办与复核进度
├─ 数据包接收：接收并下载企业出海数据包
├─ 国际标准复核：核对方法学/因子/边界，通过或退回
├─ 护照签发 / 复核结论：提交结论并推送国家级终审
└─ 能效对标：同企业端基准库
```

### 国家级审批部门端（7 页，标准库共享）

```text
国家级端
├─ 终审与发证中心：护照编号 → 哈希链（F10）→ 防伪二维码（F11）
├─ 注册终审：企业/机构账号终审开通，写 REGISTER 链
├─ 跨国互认监控：海外扫码回流、来源国 Top5、异常令牌处置（待处理 → 核查中 → 已处置/已驳回）
├─ 宏观预测驾驶舱：全国排放回放 + 2030 情景外推 + 省域排行 + 达峰结论
├─ 国际关税预警：CBAM 规则库与影响测算（F13）
├─ 企业黑名单通报：跨省通报、权限冻结/解除、留痕审计
└─ 标准与政策库：共享页
```

### 超级管理员端（7 页）

```text
超管端
├─ 运营看板：平台运行与业务概览
├─ RBAC 权限控制中心：用户/角色/菜单 + 角色-菜单/接口权限树，四级数据隔离 data_scope
├─ 审计与可信存证中心：全量操作日志 + 字段级修改前后快照比对 + SHA-256 验链异常标红
├─ 数据字典与基础配置：字典、参数与开关维护
├─ 开放 API 管理：Key 签发/吊销、scope 与限流配置
├─ 系统运行与接口监控：服务器负载、API 频率、健康度
└─ 标准与政策库：共享页
```

### 全站 AI 助手「小碳」与公开页

```text
全站 AI 助手（登录后任意页面右下角）
├─ 知识问答：基于 ai/project-knowledge.md、角色页面目录与数据库实况
├─ 站内导航：支持「打开核算报告」「注册审批」等跳转
└─ 会话与降级：无 Key 规则降级、中英双语、按 tab 会话写入 ai_conversation/ai_message，刷新可恢复

公开页（无需登录）
├─ 护照扫码验真 /verify：护照信息、核算汇总、存证哈希、是否被篡改
├─ CBAM 证书验真 /verify-cert：证书编号 + 验真码复算 verify_hash，展示存证区块与吊销状态
└─ 注册申请 /register：企业/机构提交证照，省级初审 → 国家终审 → 自动开通；申请单号 + 预留手机号可查进度
```

## 工程指标

| 指标 | 数值 | 说明 |
|------|------|------|
| 前端 `.vue` 文件 | src 下共 58 个 | views 页面 52 个（企业 18 + 省厅 10 + 核查 4 + 国家 6 + 超管 7 + 公共 7）+ 公共组件 4 + MainLayout + App.vue |
| 后端控制器 | 53 个 | `controller/**/*Controller.java` |
| REST 接口 | 196 个 | `@Get/Post/Put/Delete/PatchMapping` 合计 |
| 数据库表 | 67 张业务表 | 不含 `flyway_schema_history`；建表 76 − 删表 9 |
| 排放因子 | 38 条生效 | 能源燃烧 20 / 材料隐含 4 / 工业过程 10 / 运输 4 |
| 数据库迁移 | 53 个 SQL 脚本 + V35/V44 Java 迁移 | Flyway V1~V56（V21 预留） |
| 测试 | 后端 104 个测试类（437 个 @Test + 1 个 @ParameterizedTest，全量 445 用例）；前端 Vitest 18 文件 56 用例 | 核算/CBAM、AI 隔离、哈希链、RBAC、MockMvc、Scope 3、审计脱敏等回归 |

## 技术栈

| 层 | 选型 |
| --- | --- |
| 运行与框架 | JDK 17（Temurin）· Spring Boot 3.3.5 · Spring MVC / Validation / SSE |
| 数据访问 | MyBatis-Plus 3.5.7 · MySQL 8.0（`qnct`，utf8mb4）· Redis 7（可选：哈希链锁、令牌吊销黑名单） |
| 安全 | Spring Security + JWT（JJWT 0.12.6）· BCrypt · SHA-256 哈希链 |
| 前端 | Vue 3.5 · Vite 6 · TypeScript 5.7 · Vue Router 4 · Pinia 2 · Axios |
| UI / 图表 | Element Plus 2.9 · ECharts 6.1 · qrcode.vue · Sass |
| 地图 / AI | 高德 JS API 2.0（可选）· 百炼 DashScope qwen-plus / qwen3-vl-plus |
| 存储 / 监控 | 阿里云 OSS（可选，降级本机磁盘）· Actuator + Micrometer |
| 部署 | Nginx + Docker Compose（HTTPS/HSTS/CSP、SSE 长连接） |

## 目录结构

```text
黔能碳溯/
├─ backend/                         Spring Boot 3.3 单体服务（端口 8082）
│  ├─ pom.xml
│  └─ src/main/
│     ├─ java/com/qnct/
│     │  ├─ controller/             53 个控制器、196 个接口
│     │  ├─ service/                核算引擎 / 哈希链 / AI 网关 / 视觉网关
│     │  ├─ mapper/ entity/ dto/    MyBatis-Plus 数据访问（67 张业务表）
│     │  ├─ config/ security/       JWT、URL 角色隔离、数据域拦截
│     │  └─ common/ task/ util/     统一响应体 / 定时任务 / 工具
│     ├─ java/db/migration/         V35 / V44 Java 迁移
│     └─ resources/
│        ├─ application*.yml        公共 / dev / prod 配置（环境变量占位）
│        ├─ ai/                     项目知识 project-knowledge.md + 页面目录
│        └─ db/migration/           Flyway V1~V56（53 个 SQL 脚本）
├─ frontend/                        Vue 3 + Vite + TS（端口 5175）
│  ├─ vite.config.ts                /api 代理到 8082
│  └─ src/
│     ├─ views/                     views 页面 52 个（五端 + 公共页）
│     ├─ components/ layout/        公共组件（StatCard 等）与主布局
│     ├─ router/ stores/ utils/     路由守卫 / Pinia / Axios / 演示账号
│     ├─ config/ styles/ assets/    配置 / 全局样式 / 自绘素材
│     └─ **/*.test.ts               前端 Vitest 18 文件 56 用例
├─ sql/                             运维脚本 + snapshot 整库快照
├─ deploy/                          docker-compose / nginx / .env.example
├─ scripts/                         build-backend / start-backend / gen-assets
├─ docs/                            注册审批状态机等补充文档
└─ README.md                        唯一文档入口
```

## 快速开始

环境：JDK 17 · Maven 3.9+ · Node.js 18+（推荐 20/24）· MySQL 8.0+ · Redis 7（可选）· 端口 8082 / 5175。

### 1. 初始化数据库

```powershell
mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS qnct DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
```

- Flyway 是唯一初始化入口：后端首启自动按 V1→V56 执行，创建 67 张业务表并写入演示组织/用户、CEADS 排放、因子库、标准库、CBAM 基准与市州演示数据。
- 不要手工执行 `sql/schema.sql`、`base-data.sql`、`demo-seed.sql`（已删除），也不要挂载到 `docker-entrypoint-initdb.d`，否则会与迁移重叠。
- `sql/snapshot/qnct_full_20261209.sql` 仅作整库归档，不参与初始化，恢复时手工导入。

### 2. 配置密钥

```bash
cp backend/.env.example backend/.env   # 本机模板；Compose 用 deploy/.env.example
```

- `backend/.env` 已被 Git 忽略，需回填 MySQL / `JWT_SECRET` / `HASH_SALT`（必填）及 `DASHSCOPE_API_KEY` / `AMAP_WEB_KEY` / `OSS_*`（可选）。未配置时启动会报占位符未解析，避免误用演示密钥。
- 前端高德 Key 在 `frontend/.env.development` 的 `VITE_AMAP_JS_KEY`（公开 Key，可入库）。JSAPI 默认关闭（2.0 需 eval/blob worker，与严格 CSP 冲突）；确需真实底图时设 `VITE_AMAP_JSAPI_ENABLED=true` 并同步放宽 nginx CSP。

### 3. 启动后端

```powershell
powershell -ExecutionPolicy Bypass -File scripts\build-backend.ps1
powershell -ExecutionPolicy Bypass -File scripts\start-backend.ps1
```

手动方式：设置 `JAVA_HOME` 指向 Temurin 17 → `cd backend` → `mvn -DskipTests package` → `java -jar target\qnct-backend.jar`；或在 IDEA 运行 `com.qnct.QnctApplication`。服务 http://127.0.0.1:8082 ，健康检查 `/actuator/health`。同一时间只能运行一个后端。

### 4. 启动前端

```bash
cd frontend
npm install
npm run dev        # http://localhost:5175
```

Dev 代理将 `/api` 转发到 8082；生产构建 `npm run build`，产物 `frontend/dist` 由 Nginx 托管。

## 演示账号

| 端 | 账号 | 密码 | 首页 |
| --- | --- | --- | --- |
| 超级管理员 | `superadmin` | `admin888` | `/admin/dashboard` |
| 省生态环境厅 | `gov` | `gov888` | `/gov/big-screen` |
| 第三方核查机构 | `agency` | `agency888` | `/agency/dashboard` |
| 国家级审批部门 | `national` | `nat888` | `/national/issuance` |
| 企业（贵州黔能矿业） | `enterprise` | `ent888` | `/enterprise/dashboard` |

- 登录一律走后端 `/auth/login` + JWT（BCrypt），前后端已关闭 Mock；后端不可达时直接报错。
- 注册开通演示账号：`qntnew` / `ent888`（企业）、`qnjgnew` / `agency888`（核查机构）；全新库需先经省厅「注册审批」、再经国家「注册终审」才会自动创建。
- 生产：`prod` profile 首启会把仍使用公开默认口令的演示账号置为 `DISABLED`；如需超级管理员，设置 `APP_BOOTSTRAP_ADMIN_PASSWORD`（≥12 位、非默认口令）。
- 开放 API 使用 `X-API-Key`；V40 已移除占位演示 Key，由超管在「开放 API 管理」签发（默认 scope `open:read,open:passport,open:verify`，365 天过期）。

## 推荐演示路线

1. **填报 → 识别 → 核算**：`enterprise` 录入月度活动数据 → 上传化验单照片由 qwen3-vl-plus 抽取灰分/硫分/低位发热量 → 人工确认入库 → 查看 F1~F5 核算明细。
2. **标准切换**：核算报告页切换国标 / 行标 / 团标，EF、排放量、占比、图表与报告口径全页联动重算。
3. **AI 碳管家**：企业上下文流式问答；右下角「小碳」可全站问答、查数据库实况并跳转页面。
4. **物流追踪**：登记车牌与起终点 → 高德路径规划返回真实折线 → 按 F4 折算范围三排放；未配 Key 时列表为空，不伪造轨迹。
5. **护照申请 → 省审**：企业提交申请 → `gov` 智能初审比对基准、异常标红 → 电子签章盖初审意见书。
6. **派单 → 核查 → 复核**：省厅派单 → 移动执法 H5 GPS 打卡（F9）→ `agency` 接收数据包、国际标准复核并提交结论。
7. **终审发证 → 验真**：`national` 终审 → 护照编号 + 哈希链（F10）+ 防伪二维码（F11）→ 公开 `/verify` 扫码验真。
8. **国家级监管**：宏观预测驾驶舱 2030 情景外推、CBAM 关税影响测算（F13）、跨国互认异常扫码处置、黑名单通报与权限冻结。
9. **超管治理**：RBAC 四级隔离配置 → 审计中心看操作日志与字段级快照 → SHA-256 一键验链异常标红 → 运行监控。
10. **注册审批**：`/register` 提交企业/机构申请 → 省初审转报 → 国家终审 → 自动建组织/账号并写 REGISTER 链；省、国家级账号不开放注册。状态机与 curl 示例见 [`docs/注册审批状态机.md`](docs/注册审批状态机.md)。

## 数据库与 SQL 脚本

| 文件 | 用途 | 结论 |
| --- | --- | --- |
| `backend/src/main/resources/db/migration/V1~V56` | Flyway 迁移：53 个 SQL 脚本 + V35/V44 Java 迁移（V21 预留） | 唯一初始化入口，自动创建 `flyway_schema_history` |
| `sql/update_emission_factor_yearly.sql` | 排放因子年度换版模板 | 手工执行：旧版置 EXPIRED + 新版 INSERT；示例值按当期公告替换 |
| `sql/cleanup_demo_data.sql` | 演示业务数据清理 | 手工执行、默认不跑；重置哈希链与证书序列，保留账号/字典/标准库 |
| `sql/snapshot/qnct_full_20261209.sql` | V56 全量快照（68 表 = 67 业务表 + `flyway_schema_history`） | 仅归档，恢复时手工导入 |

- V1 建 60 张业务表，V5~V49 净增，V17/V27/V45 删除 9 张；已应用的历史迁移不可修改，任何变更都新增版本号。
- 空壳表清理（V45）：仅种子数据、无代码读写的 `ent_facility` / `sc_supplier_contract` / `ent_rectify_budget` / `sys_server_metric` 已删除；`sys_permission` 等已接入动态 RBAC。
- V56 幂等补齐旧基线库缺失的 `CBAM_FACTOR_YEAR` 9 个年度字典项与 `cbam.eua.price`（对齐 V2 种子）。
- V35/V44 Java 迁移按运行时 `HASH_SALT` 重算种子链，换盐后启动验链仍应通过。
- 迁移幂等；MySQL 8.0/8.1 建议锁定生产小版本（Flyway 10.22 已兼容 8.4）。V25 等权限种子使用 `INSERT IGNORE`，重复键告警已收敛到 error 级别。

## 核心规则与算法

核算引擎与存证均由 Java 实现（JDK 自带 SHA-256），F1~F13 与需求状态一致：

- **F1 基本公式**：`E = AD × EF × GWP`。
- **F2 化石燃料燃烧**：`E = FC × NCV × CC × OF × 44/12`，NCV 来自化验单识别字段。
- **F3 外购电力**：`E = AD电 × EF电网 / 1000`（Scope 2，省级因子版本化）。
- **F4 运输**：`E = Σ(载重 t × 里程 km) × EF运输`（Scope 3）。
- **F5 总量与碳强度**：`E总 = Σ范围1+2+3`，`I = E总 ÷ Q产品`。
- **F6 智能初审波动**：`r = |X本期 − X基准| ÷ max(X基准, ε)`，超 ±20% 判异常。
- **F7 绿色金融信誉分**：`S = 40×完整度 + 25×及时性 + 20×稳定性 + 15×历史合规`。
- **F8 预授信额度**：`Q = Q基准 × k`（S≥90→1.0，80~89→0.85，70~79→0.7，<70→0.5）。
- **F9 打卡离场判定**：Haversine 球面距离，`d ≤ radius_m` 判有效打卡。
- **F10 哈希链**：`h_i = SHA256(salt ‖ h_{i−1} ‖ SHA256(data_i ‖ salt))`，任意篡改整链断裂。
- **F11 护照验真签名**：`token = SHA256(passport_no + ":" + site_salt)` 取前 16 位。
- **F12 大屏热力分级**：市州排放 ÷ 全省总量映射五级着色。
- **F13 CBAM 关税影响**：`影响额 ≈ Q出口 × I产品 × (1 − CBAM 因子) × EUA 参考价`；EUA 参考价 87.27 €/tCO₂e，因子 2026 年 97.5% → 2034 年 0%。

## API 摘要

共 **53 个控制器、196 个接口**，统一前缀 `/api/v1`，按端做 URL 级角色隔离：

| 分组 | 前缀 | 代表性控制器 |
| --- | --- | --- |
| 认证 / 公开 | `/auth` `/public` `/files` `/notify` | Auth、Register、Public、File、Notification |
| 公共能力 | `/standards` `/ai` `/energy` | Standards、AiAssistant、EnergyBenchmark |
| 企业端 | `/enterprise/**` | EnergyData、LabVision、CarbonCalc、Report、Passport、Scope3、Logistics、Finance、Cbam 等 |
| 省厅端 | `/gov/**` | Screen、Review、Inspection、Checkin、Factor、Seal、GovVerification、GovRegister、GovPassport |
| 核查机构端 | `/agency/**` | AgencyPackage、AgencyReview |
| 国家级端 | `/national/**` | FinalIssue、Register、Monitor、Forecast、Tariff、Blacklist、CbamCert、CbamDeclaration |
| 超管端 | `/admin/**` | Rbac、AuditCenter、Dict、ApiKey、AdminFinance、Monitor |
| 开放 API | `/open` | X-API-Key 鉴权 + 护照/报告/因子/CN 产品查询 |

统一响应体 `{ code, msg, data }`，`code=0` 成功；错误码 401 未登录/过期、403 越权、400 参数/业务校验、500 服务器异常。SSE 异步 dispatch 已放行二次鉴权，避免流式回答中途截断。

## 构建与部署

```bash
# 后端（脚本自动选择 JDK 17）
powershell -ExecutionPolicy Bypass -File scripts\build-backend.ps1
# 前端
cd frontend && npm run build      # 产物 frontend/dist
# Docker Compose
cd deploy && cp .env.example .env
openssl rand -hex 32              # JWT_SECRET / HASH_SALT
openssl rand -hex 24              # MYSQL_*_PASSWORD / REDIS_PASSWORD
docker compose --env-file .env up -d --build
```

- 访问 http://localhost/（Nginx 托管 `frontend/dist` + `/api` 反代 8082）；nginx 已关闭 SSE 代理缓冲并放大超时。
- `deploy/.env` 给 Compose（`MYSQL_HOST=mysql`、`prod` profile，须提供 `CORS_ORIGINS` / `REDIS_PASSWORD`），`backend/.env` 给本机 jar（`127.0.0.1` + `dev`），两者不能互用。
- 生产 HTTPS：证书放 `deploy/ssl/cert.pem`/`key.pem`，`docker compose -f docker-compose.yml -f docker-compose.https.yml up -d`，无需改 compose。
- 备份/恢复：`deploy/backup.ps1|sh` 生成含 Flyway 历史的备份与 `.sha256`；`deploy/restore.ps1|sh` 校验后恢复到独立库（恢复前自动备份当前库）。CI `migration` job 在全新 MySQL 8.0 上空库执行 V1→latest 并 validate。
- 回滚：保留上一版 jar 与 dist，切换后重启；数据库升级前必须备份。

### 生产上线要点

- 在目标服务器 + 真实域名验证证书链、80→443 跳转、HSTS/CSP 响应头，以及登录页、健康检查、公开验真公网可达。
- 确认 8082 / 3306 / 6379 仅内网可达；证书续期方式写入运维记录。
- 生产强制随机 `JWT_SECRET` / `HASH_SALT` 与强数据库口令；`deploy/.env` 与 `backend/.env` 分别管理。
- 配置 `APP_BOOTSTRAP_ADMIN_PASSWORD` 初始化超管；其余演示账号改强密码后重新启用或新建正式账号。

## 测试

- **后端**：`mvn test`，445 用例全通过；覆盖核算/CBAM、AI 隔离、哈希链、RBAC、Screen、CBAM 验真/证书四值/文件下载授权、证据链隔离、Scope 3 分摊、404 映射、审计过滤/脱敏/快照、开放 API 机构隔离、JWT 吊销等。
- **前端**：`npm run test`（Vitest 18 文件 56 用例）+ `npm run type-check`。
- **关键链路**：真实 JWT 登录 → 化验单识别 → 确认入库 → AI 流式回答 → 核算标准切换 → 物流路径与 Canvas 轨迹（严格 CSP 下无 eval/worker 违规）。
- **降级与存证**：MySQL / Redis / 大模型 / 地图 / OSS 不可用时返回明确错误或空状态，不注入演示数据；哈希链一键验链，篡改任意区块整链断裂并标红；公开验真页比对 token 与存证。

## 后期优化（尚未交付）

当前版本以真实数据库、后端 API 与软件存证为主；以下能力依赖现场硬件、外部系统或后续产品定义，均有可演示的替代方案，不阻塞当前验收。

**软件优化**

| 项目 | 当前状态 | 后期方案 |
| --- | --- | --- |
| 管理端用户 | 角色/菜单/接口权限已完成，用户 CRUD 未开放 | 用户新增/编辑、组织绑定、密码策略 |
| 在线会话 | JWT 无状态，无真实会话源 | Redis/会话表记录在线 Token，支持强制下线 |
| 证据链列表 | 需手输业务主键 | 按机构/报告/护照分页、批量挂接、预览 |
| 国家级派单 | 支持国家级直接处置 | 国家派单 → 省厅核查 → 国家确认状态机 |
| AI 流式 | 整段生成后分块下发 | 接入模型 streaming SSE，降低首字延迟 |
| 多实例 | 限流与吊销黑名单为单机内存 | Redis 共享计数/黑名单，支持水平扩容 |
| 前端包体 | Element / ECharts vendor 较大 | 按需引入、路由级分包、长缓存/CDN |
| 实时大屏 | REST 轮询 | WebSocket/MQTT 推送 |

**硬件与外协依赖**

| 方向 | 依赖硬件或系统 | 当前替代方案 |
| --- | --- | --- |
| 计量采集 | 电表/水表/气表、地磅、DCS/PLC、边缘网关 | 人工填报 + 数据库记录 |
| 化验室直连 | LIMS、量热仪、工业分析仪 | 化验单 OCR + 人工确认 |
| 环保监测 | CEMS、VOCs/粉尘、无人机/遥感 | 活动数据核算 + 排污因子 |
| 运输物流 | 北斗/GPS、OBD、电子锁、称重传感器 | 路径规划 + 手工航点 |
| 可信存证 | 国密 HSM、UKey、TSA、区块链节点 | 软件 SHA-256 + 平台盐 |
| 外部系统 | 碳市场交易 API、CBAM 电子签、银行直连 | 手工配额、哈希存证、开放 API |

> 受信任 HTTPS 证书属部署动作，不在代码交付范围。

## 数据来源与政策依据

- **宏观排放**（CEADs 中国碳核算数据库）：`nat_emission_year` 全国 1997-2022 年连续序列、`prov_emission_year` 31 省、`nat_sector_emission` 8 个行业；宏观驾驶舱用其历史数据内生外推到 2030。
- **因子库**（`emission_factor`，38 条）：能源燃烧取《省级温室气体清单编制指南》+ IPCC 2006 缺省值；电网取公告 2024 年第 33 号（全国 0.5366、贵州 0.4989 kgCO₂e/kWh）；材料/工业过程取 GB/T 24067、GB/T 32150/32151、IPCC 2006 Vol.3；F-gas 取 IPCC AR5 GWP100。按 `factor_code + version` 版本化，旧版置 EXPIRED。
- **能效对标**（`energy_benchmark`，8 条）：取现行国标 **3 级限定值**，标准号 GB 29445-2025、GB 21342-2025、GB 21346-2022、GB 21256-2025、GB 16780-2021、GB 21258-2024、GB 21344-2023。`upper_*` 阈值为平台按 1.0×/1.2×/1.5× 生成的对标线，**不是国标分档**。
- **CBAM 基准**（`ref_cn_product`，27 条）：采用 CEADS 行业均值作为过渡基准，覆盖贵州主导产业；钢铁/铝/水泥/化肥/电力/氢已标记 `cbam_phase1=1`。EUA 参考价 87.27 €/tCO₂e，CBAM 因子按欧盟年度表逐年下降。
- **Scope 3 规则**（`sc_scope3_rule`，7 条）：物理/金额/活动量/默认因子四种分摊方法，挂接 GHG Protocol 类别 1/3/4/5；贵州电网默认因子 0.4989 已预置。

| 国内政策 | 本系统落地 |
| --- | --- |
| 双碳工作意见 / 《2030 年前碳达峰行动方案》 | 10 个重点行业覆盖，2030 达峰 / 2060 中和导向 |
| 《碳排放权交易管理办法（试行）》 | `ent_carbon_account` 配额/履约/交易 + 自动对账 |
| 《温室气体自愿减排交易管理办法（试行）》 | 瓦斯台账 + 甲烷排放/利用表，CCER 申报雏形 |
| GB/T 32150/32151 核算系列 | 方法学库 24 条，F1~F5 按通则实现 |
| 交规划发〔2022〕56 号 | 公路/铁路/水运多式联运 + 各方式因子 |

| 国际规则 | 本系统落地 |
| --- | --- |
| CBAM（EU 2023/956、2025/2083 简化修订） | `CbamController` + 关税预警 + `ref_cn_product` 基准库 |
| ISO 14067:2018 / ISO 14064 | 产品足迹与组织核查工作台 |
| GHG Protocol Scope 1/2/3 | 核算引擎 + Scope 3 规则库与分摊计算 |
| IPCC 2006 / AR5 | `emission_factor.GWP`（CO₂=1、CH₄=28、N₂O=265） |

## AI 使用说明

- 开发过程使用 AI 助手辅助样板代码、文档编写与问题排查；F1~F13 核心算法按需求设计、AI 辅助实现，均经人工评审与浏览器实测。

## FAQ

- **Windows 下 npm 找不到**：PowerShell 用 `npm.cmd run dev`，Git Bash 用 `npm`。
- **后端编译报 JDK 版本错误**：必须显式指定 Temurin 17。
- **端口 8082 被占用**：同时只能运行一个后端，先停掉 IDEA Run 或后台实例。
- **接口 500 / 无数据**：检查 MySQL 连接与首次 Flyway 迁移（V1~V56）；数据库故障不会切换演示数据。
- **AI 回答是固定话术**：未配 `DASHSCOPE_API_KEY`，走本地知识库降级；配置后为 qwen-plus 实时回答。
- **地图白屏 / CSP 报错**：默认 Canvas 底图；确需高德时开启 `VITE_AMAP_JSAPI_ENABLED` 并同步放宽 nginx CSP。
