# 黔能碳溯 · 贵州省能源碳足迹溯源与全流程可信存证平台

前后端分离的碳足迹「双轨合规 + 多级溯源」智能系统，覆盖 **碳数据采集 → 智能核算 → 区块链式哈希验真 → 电子护照 → 绿色金融** 全链路，面向贵州省重点产业（煤矿 / 新能源材料工厂），按 **企业端 / 省生态环境厅端 / 第三方核查机构端 / 国家级审批部门端 / 超级管理员端** 五端隔离，数据按国家 / 省 / 市 / 企业四级权限管控。

> 本项目严格对齐**国内碳市场与"双碳"政策**设计，法规依据包括：《中共中央 国务院关于完整准确全面贯彻新发展理念做好碳达峰碳中和工作的意见》（2030 碳达峰 / 2060 碳中和）、生态环境部《碳排放权交易管理办法（试行）》（全国碳市场 2.0）、生态环境部《全国碳排放权交易市场覆盖钢铁、水泥、铝冶炼行业工作方案》（环气候〔2025〕23号）、15 部门《关于建立碳足迹管理体系的实施方案》（环气候〔2024〕30号）、《温室气体自愿减排交易管理办法（试行）》（生态环境部、市场监管总局令第31号，2023-10-19 发布，2024-01-22 全国温室气体自愿减排交易市场正式启动；2026-09-20 修正）、GB/T 32150/32151 工业企业温室气体核算系列标准；行业参考：交规划发〔2022〕56号《交通运输部等四部门贯彻落实〈中共中央 国务院关于完整准确全面贯彻新发展理念做好碳达峰碳中和工作的意见〉的实施意见》、JR/T 0227—2021《金融机构环境信息披露指南》（推荐性金融行业标准）。

- 项目性质：两周极速开发课程实践 · 企业级 / 政务级 SaaS 演示平台
- **文档单一入口**：功能、数字与状态以本文「文档汇总」章节为准；原《可持续优化方案》《黔能碳溯_产业链说明》《功能清单与需求分析.pdf》的内容已并入本文，原文件已删除。
- 数据库设计：Flyway V1~V56 连续迁移（V21 预留）（见 `backend/src/main/resources/db/migration/`）；单一数据库 `qnct`（不再提供 `-demo` 独立演示库模式）
- 部署：Nginx + Docker Compose，已配 HTTPS/HSTS + SSE 流式 + 安全响应头

## 功能概览

系统按角色隔离功能入口，五端 + 公开验真 / 注册页：

- **企业端**（煤矿 / 新能源材料工厂，菜单 20 项 · views 下 18 个页面，能效对标复用 agency/benchmark 路由）：碳数据填报（按范围一/二/三存储）、化验单识别（多模态读图抽出灰分/硫分/低位发热量等字段，人工确认后入库，并按商品煤阈值自动校验；**需配置 DASHSCOPE_API_KEY，未配时明确提示 503**）、碳排核算与报告（F1~F5 汇总，ECharts 饼/柱/趋势图，**国标 / 行标 / 团标切换全页联动重算**，一键生成可下载报告并写哈希链）、能效对标（8 条现行国标 3 级限定值 + 平台四档判定，非国标分档）、AI 碳管家（带企业上下文的流式问答，未配 Key 走知识库降级）、护照申请（状态机：填报 → 省审 → 复核 → 终审 → 发证）、供应链协同、Scope 3 分摊（7 条规则 + 物料流计算）、物流追踪（默认 Canvas 地理底图绘轨迹，显式开启 AMap 且放宽 CSP 后才加载高德真实底图，F4 折算；支持公路/铁路/水运/航空/管道多式联运手工航点）、绿色金融（信誉分雷达图 + 预授信额度）、ESG 披露（E/S/G 三栏实时聚合）、出海数据包（按 CBAM 模板拼装 Excel）、整改计划与预算（AI 生成整改措施 + 分项预算，含 10% 预备费）、瓦斯与合规（GB 21522）、CBAM 正式期申报、碳账户与履约（含履约自动对账）、产品碳足迹与 EPD、证据链管理（发票/磅单/运单/化验单/照片逐条挂接）、数据看板、标准与政策库。
- **省厅监管端**（监管 10 页，移动执法 H5 另计）：态势感知大屏（贵州 GeoJSON 热力图 F12、滚动数字、行业排行；窄屏保持 1180px 设计宽度并横向滚动，小屏地图不再塌陷）、智能初审台（与历史/行业基准比对，异常标红 + 预警原因 F6）、核查派单、因子库管理（省级因子版本）、注册审批（企业/核查机构申请初审，通过后转报国家）、电子签章（盖章叠审批单）、移动执法 H5（GPS 定位校验是否在企业范围内，打卡 F9）。
- **第三方核查机构端**（国际合规复核，4 页）：出海数据包接收与下载、国际标准复核（核对方法学/因子/边界，通过或退回）、复核结论提交（推送国家级终审）、能效对标（同企业端基准库）。
- **国家级审批部门端**（终审发证，7 页）：终审与发证中心（护照编号 → 哈希链 F10 → 防伪二维码 F11）、注册终审（企业/机构账号终审开通，写 REGISTER 哈希链）、跨国互认监控（海外扫码回流趋势/来源国 Top5/异常令牌预警 + 异常扫码国家级直接处置）、宏观预测驾驶舱（全国排放历史回放 + 2030 情景内生外推 + 省域排行 + 达峰结论）、国际关税预警（欧盟 CBAM 规则库与影响测算 F13）、企业黑名单通报（跨省通报、权限冻结/解除、留痕审计）、标准与政策库。
- **超级管理员端**（系统运营，7 页）：RBAC 权限控制中心（用户/角色/菜单 + 角色-菜单/接口权限树，登录下发 + 前端过滤 + 后端接口拦截，四级数据隔离 `data_scope`）、全链路操作审计与可信存证中心（全量操作日志 + 修改前后字段级快照比对 + SHA-256 哈希校验异常标红）、系统数据字典与基础配置、开放 API 管理（Key 签发/吊销 + scope/限流配置）、系统运行与接口监控（服务器负载/API 频率/健康度）、运营看板、标准与政策库。
- **全站 AI 助手「小碳」**（登录后所有页面右下角悬浮）：基于 `ai/project-knowledge.md` 项目知识、角色页面目录与数据库实况回答，支持“打开核算报告 / 注册审批”等站内跳转；无大模型 Key 时走规则降级，中英双语话术随界面语言切换；对话按 tab 会话写入 `ai_conversation/ai_message`，刷新后可恢复。
- **公开验真页**（无需登录）：护照扫码验真（护照信息、核算汇总、存证哈希、是否被篡改）；CBAM 证书验真（证书编号 + 验真码复算 verify_hash，展示存证区块与吊销状态）。
- **公开注册页**（无需登录）：企业 / 第三方核查机构在线提交注册申请与证照，省级初审 → 国家终审 → 审批通过自动开通账号；省级、国家级监管账号不开放注册；申请单号 + 预留手机号可查进度。

## 文档汇总（单一入口）

> 原《功能清单与需求分析.pdf》《可持续优化方案》《黔能碳溯_产业链说明》的内容已并入本节，原文件已删除。以下数字与状态均为 2026-12-02 对代码/数据库的实测值。

### 1. 工程指标（实测）

| 指标 | 数值 | 说明 |
|------|------|------|
| 前端 `.vue` 文件 | src 下共 58 个 | views 页面 52 个（企业 18 + 省厅 10 + 核查 4 + 国家 6 + 超管 7 + 登录/验真/注册等公共 7）+ 公共组件 4（StatCard/EmptyState/FormulaHelp/AiAssistant）+ MainLayout + App.vue |
| 后端控制器 | 53 个 | `backend/.../controller` 下 `*Controller.java` |
| REST 接口 | 196 个 | 控制器上的 `@Get/Post/Put/Delete/PatchMapping` 合计 |
| 数据库表 | 67 张业务表 | 不含 `flyway_schema_history`；V1 初始 60 + V5/V6/V7/V12/V19/V33/V49 新增 16 − V17/V27/V45 删除 9 |
| 排放因子 | 38 条生效 | 能源燃烧 20 / 材料隐含 4 / 工业过程 10 / 运输 4（`emission_factor`，版本化扩展；V18 新增 14 种燃料/煤气 + 5 种 F-gas） |
| 方法学 / 政策 / 合规日历 | 24 / 10 / 10 条 | V6 初始 + V8 扩种 |
| 测试 | 后端 104 个测试类（437 个 @Test + 1 个 @ParameterizedTest，全量 445 用例） + 前端 Vitest 18 文件 56 用例 | 含 MockMvc 接口测试（CBAM 验真）、证据链机构隔离、Scope3 分摊、404 映射、审计过滤/脱敏/快照注册、AI 助手角色页面隔离与导航匹配、开放 API 机构隔离失败关闭、数据包接收状态白名单、AI 降级公式编号、JWT 登出吊销、动态 RBAC 接口拦截；前端 statusDict / formulas / domI18n 单元测试 |

### 2. 能力基线与优化路线（原《可持续优化方案》）

**代码层已完成（经实测）**：JWT 五端隔离 + 数据域四级（ALL/REGION/ORG/SELF）、JWT 登出吊销（Redis 共享指纹黑名单，Redis 不可用降级本地内存）、动态 RBAC（菜单 + 接口级，登录下发/前端过滤/后端 PermissionInterceptor/角色权限树）、注册三级审批、哈希链（Redis SETNX 锁 + 启动验链 83 块全 OK（种子库；演示库随业务增长后更多）+ 5 分钟巡检 + P0 告警）、AlertService 四级 + 60s 去重 + Webhook、Actuator 仅 health 公开/其余超管 + Prometheus + traceId、nginx HTTPS 配置（80→443/TLS1.2-1.3/HSTS/CSP，缺证书时属部署动作）、GitHub Actions CI（后端测试、前端类型检查与 Vitest、构建均阻塞）、CBAM CN 基准 27 条 + 报告登记 → 签发/吊销 → 公开验真全链路、开放 API Key 签发/列表/吊销 + scope 校验 + 分钟级限流 + 机构隔离失败关闭、字典动态加载已接线、合规日历每日 08:00 扫描、履约自动对账、ESG 三栏披露、AI 轻量 RAG、AI 全入口限流与入参上限、AI 会话历史入库与刷新恢复、旧 AI 页导航统一、CBAM 证书文件（签发即渲染 + 落 sys_file + 上链）、能效对标去占位并返回无数据状态、Scope 3 分摊计算、多式联运手工航点、煤质合规校验（字典可配）、证据链管理（上传/下载 + 机构隔离 + 归属校验）、省厅核查写接口市州隔离、数据包接收真实落库、跨国互认异常扫码国家级处置（待处理→核查中→已处置/已驳回）、EPD 核查 Tab。

**v7 已落地的 8 项历史优化**：① CBAM 证书文件生成与下载；② 排放因子年度更新脚本（`sql/update_emission_factor_yearly.sql`）；③ 方法学库扩至 24 条；④ 合规日历扩至 10 条；⑤ 演示数据清理脚本（`sql/cleanup_demo_data.sql`，默认不执行）；⑥ 履约自动对账；⑦ ESG 三栏披露；⑧ AI 碳管家轻量 RAG。

**需要知道的边界（避免高估）**：

| 能力 | 实际状态 |
|------|----------|
| Scope 3 分摊口径 | 按物料类型 + 规则默认因子估算，未接入供应商级实测排放 |
| 煤质校验口径 | 化验单缺项按「缺失（不通过）」处理，避免漏检放行 |
| 中英切换 | 菜单/顶栏/品牌/角色/时钟、Element Plus 组件文案，以及 **views 下全部 52 个页面正文** + 4 个公共组件（StatCard/EmptyState/FormulaHelp/AiAssistant）+ MainLayout 均已中英切换（持久化到 localStorage；状态枚举、日期、图表与模板文案由 Vitest 词典/状态字典/模板覆盖扫描回归；后端入库的公司名、车牌、地址、Scope 3 类别名等数据值按库中原样展示，不属于界面文案） |
| RBAC 权限生效 | 菜单 + 接口级已生效；默认按端授予接口权限，可在权限树中细化。权限变更后接口下一次请求生效，已登录用户的前端菜单需重新登录刷新 |
| 国家级异常处置 | 当前仅处理跨国扫码 `DISCREPANCY`，由国家级直接处置；省厅派单联动已列入后期优化 |
| AI 会话历史 | 按浏览器 tab 的 `sessionId` 写入 `ai_conversation/ai_message`，刷新可恢复；关闭 tab 后开始新会话，跨 tab 会话列表未实现 |

**部署即插即用（0 代码改动）**：D-1 Prometheus 抓取、D-2 Grafana 大盘、D-3 SkyWalking（可选）、D-4 Loki 日志集中；C-1 钉钉/飞书/企微 Webhook、C-2 告警值班分级、C-3 自签名证书、C-4 Let's Encrypt 证书。环境变量见 `application.yml` 的 `app.alert.*` / `app.hash.*` / `app.audit.*`（审计开关与请求/快照体上限）。

#### 2.1 后期可优化（尚未交付）

> 当前版本以真实数据库、后端 API 和软件存证为主。下列能力依赖现场硬件、外部系统或后续产品定义，暂不纳入本轮交付，作为后期优化路线保留；当前均有可演示的替代方案，不挡验收。

**软件优化（无需新增硬件）**

| 项目 | 当前状态 | 后期方案 |
|------|----------|----------|
| 用户新增 / 编辑 | RBAC 角色-菜单/接口权限已完成；用户创建、资料编辑接口仍未开放 | 新增管理端用户 CRUD、组织绑定、密码策略与操作审计 |
| 管理员在线会话 | JWT 无状态，监控页无真实会话源 | 引入 Redis/会话表记录在线 Token 与心跳，支持强制下线 |
| 证据链列表 | 证据链页面需手输业务主键 | 增加按机构/报告/护照分页列表、批量挂接与预览 |
| 国家级异常派单扩展 | 已支持国家级直接处置，未联动省厅核查任务 | 增加“国家派单 → 省厅核查 → 国家确认”状态机与跨端流转 |
| AI 真流式 | 模型整段生成后分块下发 | 接入大模型 streaming SSE，降低首字延迟 |
| 多实例部署 | 限流与 JWT 登出黑名单为单机内存 | 统一替换为 Redis 共享计数/黑名单，支持水平扩容 |
| 前端包体 | Element/ECharts vendor 约 968KB/823KB | 按需引入、路由级分包、长缓存/CDN |
| 实时大屏 | 当前 REST 轮询 | WebSocket/MQTT 推送，结合硬件采集做实时刷新 |
| AI 会话管理 | 已落库并支持刷新恢复 | 增加会话列表、重命名、清空与长上下文压缩 |
| 生产安全配置 | 本地开发仍可使用演示 JWT/HASH 盐；权限变更后前端菜单需重新登录刷新 | 生产强制 `prod` profile、随机 `JWT_SECRET/HASH_SALT` 与密钥管理；多实例统一 Redis |

**硬件与外协依赖（需现场改造 / 接口协议 / 商务授权）**

| 方向 | 依赖硬件或系统 | 当前替代方案 | 后期价值 |
|------|----------------|--------------|----------|
| 企业计量采集 | 智能电表/水表/气表、电子地磅、皮带秤、流量计、DCS/PLC/SCADA、边缘网关（Modbus/OPC UA/MQTT/IEC 104） | 人工填报 + 数据库记录 | 自动采集活动数据，减少人工干预与填报误差 |
| 化验室直连 | LIMS、量热仪、工业分析仪、煤质在线检测设备 | 化验单拍照 OCR + 人工确认 | 低位发热量等指标自动入核算，缩短“识别→核算”链路 |
| 环保监测 | CEMS 烟气在线监测、VOCs/粉尘/厂界监测、无人机/遥感 | 活动数据核算 + 排污因子 | 实时排放与异常预警，支撑精准监管 |
| 运输物流 | 北斗/GPS 车载终端、OBD、电子锁、温控/称重传感器 | 高德路径规划 + 手工航点 | 真实轨迹、油耗与在途排放，完善 Scope 3 实测口径 |
| 可信存证硬件 | 国密 HSM/加密机、UKey/硬件密钥、TSA 可信时间戳服务器、区块链节点 | 软件 SHA-256 + 平台盐 + 服务器时间 | 硬件级密钥保护与可信时间戳，提升司法/审计采信度 |
| 现场核查终端 | 防爆手机/平板、蓝牙测距/称重、电子封签、便携打印 | 手机 GPS 打卡 + 现场照片 | 核查数据自动采集与防篡改，减少人工回填 |
| 外部业务系统 | 碳市场交易 API、CBAM 欧盟机构电子签、铁路/港口运单、银行信贷直连 | 手工配额、哈希链存证、开放 API、手工单据 | 需部委/机构/企业授权后打通，形成完整外部闭环 |
| 网络与边缘 | 5G/工业专网、边缘计算网关 | 本地部署 + HTTP 同步 | 现场断网续传、边缘预处理与低时延上报 |

受信任 HTTPS 证书仍属部署动作（购买/申请后在 nginx 配置），不在代码交付范围。

### 3. 产业链摘要（原《产业链说明》）

- **上游 · 数据产生**：煤矿 / 新能源材料工厂记录活动数据、化验单、瓦斯台账、物流运单，在线填报并留存证据文件。
- **平台 · 核算与存证**：F1~F5 核算、因子库版本管理、F6 异常初审、F10 哈希链存证、F11 护照验真。
- **下游 · 核查与签发**：第三方核查机构复核数据包与国际标准 → 省级初审 / 派单核查 → 国家级终审签发护照与 CBAM 证书。
- **监管与金融**：省厅态势大屏 / 智能初审 / 因子管理；绿色金融信誉分（F7）与预授信（F8）；开放 API 供银行/合作方拉取。

### 4. 需求状态（FR-01 ~ FR-16，更新至当前代码）

| 编号 | 需求 | 当前状态 |
|------|------|----------|
| FR-01 | 核算方法学库 | ✅ 24 条（GB/T 32150/32151、发电设施指南、ISO 14064/14067、IPCC、CCER 方法学等） |
| FR-02 | 因子年度 / 地域 | 🟡 38 条现行因子 + `factor_year/geo_scope`；年度换版走脚本人工执行 |
| FR-03 | 煤矿瓦斯逃逸 | ✅ 抽采/VAM/利用/销毁台账 + GWP |
| FR-04 | GB 21522 合规 | ✅ 浓度/流量双阈值 + 新建/现有矿井执行日 |
| FR-05 | CBAM 正式期 | 🟡 设施/申报/50t 豁免/因子/EUA 已做；第三方核查电子签不在范围 |
| FR-06 | 碳账户 / 碳市场 | 🟡 手工配额 + 自动对账闭环；交易 API 不在范围 |
| FR-07 | 产品足迹 / EPD | 🟡 计算与声明页已做，EPD 模板较简 |
| FR-08 | 核查工作台 | 🟡 抽样/发现/CAP/声明主流程可用 |
| FR-09 | 煤质合规 | ✅ 化验单录入/确认时按字典阈值校验（灰分 30% / 硫分 1.0% / 发热量 18MJ/kg，可配） |
| FR-10 | 能效对标 | ✅ 企业端/核查端页面 + 实际值对标计算 |
| FR-11 | 政策库 / 合规日历 | ✅ 10 + 10 条 + 每日 08:00 站内提醒 |
| FR-12 | 证据链 | ✅ 发票/磅单/运单/化验单/照片逐条挂接业务对象，支持上传与下载 |
| FR-13 | 多语言 | ✅ 菜单/框架 + views 52 页 + 公共组件中英切换（数据值按库中原样展示） |
| FR-14 | 自动化测试 | 🟡 后端 JUnit 全量（surefire 汇总）+ 前端 Vitest；注册/审批状态机全覆盖仍可继续 |
| FR-15 | 构建 / 部署 | ✅ JDK17 脚本 + Flyway V1~V56 + Docker Compose + README |
| FR-16 | 注册与二级审批 | ✅ 省级初审 → 国家终审 → 自动开通 + REGISTER 上链 |

### 5. 历史审计问题处理状态

《剩余问题与风险清单》（2026-11-30）原文件已不在仓库；其中大部分问题已在本轮迭代修复：数据域强制隔离、日志轮转 + traceId、定时任务（因子到期/信誉分/合规日历）、Flyway 与 CI、F1 编号一致、前端 errorHandler、大屏真实数据、注册审批链、CBAM 证书文件。仍开放项以本文「需求状态」与「需要知道的边界」为准。

## 技术栈

| 层次 | 技术 | 版本 | 选型理由 |
| --- | --- | --- | --- |
| 运行环境 | JDK（Temurin） | 17 | 需求指定，Spring Boot 3 最低要求 |
| 构建工具 | Maven | 3.9.16 | 依赖管理与可执行 jar 打包 |
| 后端框架 | Spring Boot | 3.3.5 | 单体应用，一个进程一个端口（8082） |
| Web / 校验 / SSE | Spring MVC + Validation | 随 Boot | REST 接口、DTO 校验、AI 流式回答 |
| ORM | MyBatis-Plus | 3.5.7 | 单表零 SQL + 分页插件，两周出活最快 |
| 数据库 | MySQL（connector-j 随 Boot） | 8.0 | 库名 `qnct`，字符集 `utf8mb4`；演示数据由迁移 V3/V10/V14 写入，清理用 `sql/cleanup_demo_data.sql` |
| 缓存 / 分布式锁 | Redis（spring-data-redis） | 7（可选） | 生产启用哈希链写入分布式锁（SETNX），未启动自动回退 JVM 锁 |
| 鉴权 | Spring Security + JWT（JJWT） | 0.12.6 | 无状态令牌 + URL 级角色隔离 |
| 密码加密 | BCrypt | 随 Security | `sys_user` 密码哈希 |
| 哈希存证 | SHA-256 | JDK 自带 | F10 哈希链 / F11 验真签名，零第三方库 |
| 对象存储 | 阿里云 OSS SDK | 3.18.1 | 可选，未配 Key 降级本机磁盘 |
| 代码简化 | Lombok | 随 Boot | `@Data`、`@Slf4j` 减少样板代码 |
| 运行监控 | Spring Actuator + Micrometer | 随 Boot | `/actuator/health` + `/actuator/prometheus` 指标导出 |
| 前端运行环境 | Node.js + npm | 18+（实测 24） | Vite 运行与依赖安装 |
| 前端框架 | Vue + Vite | 3.5.13 / 6.0.7 | 组合式 API，开发体验好 |
| 开发语言 | TypeScript | 5.7.2 | 类型安全 |
| 路由 / 状态 | Vue Router + Pinia | 4.5.0 / 2.3.0 | `meta.roles` 守卫 + Token/用户/权限码 |
| 请求 | Axios | 1.7.9 | 拦截器注入 JWT、统一错误、401 跳登录 |
| UI / 图表 | Element Plus + ECharts | 2.9.3 / 6.1.0 | 表单表格组件齐全 + 全部图表/大屏热力 |
| 图标 | @element-plus/icons-vue | 2.3.1 | Element Plus 图标组件 |
| 二维码 | qrcode.vue | 3.6.0 | 护照页 / 验真页二维码 |
| 样式 | Sass | 1.83.0 | SCSS 变量统一主题 |
| 地图 | 高德地图 JS API | 2.0 | 可选真实底图；默认 Canvas（AMap 需 eval/blob worker，严格 CSP 下默认关闭） |
| 大模型 / 视觉 | 阿里云百炼 DashScope | qwen-plus / qwen3-vl-plus | AI 碳管家对话 / 化验单多模态读图 |
| 部署 | Nginx + Docker Compose | — | 托管 dist + `/api` 反代 + SSE 长连接 |

## 目录结构

```text
黔能碳溯/
├─ backend/                         Spring Boot 3.3 单体服务（端口 8082）
│  ├─ pom.xml
│  ├─ .env                          真实密钥（DASHSCOPE_API_KEY 等，已被 Git 忽略）
│  └─ src/main/
│     ├─ java/com/qnct/
│     │  ├─ controller/             53 个控制器、196 个接口（五端 + 公开 + 注册 + 开放 API + 全站 AI 助手）
│     │  ├─ service/                业务服务（核算引擎 / 哈希链 / AI 网关 / 视觉网关 / 降级）
│     │  ├─ mapper/ entity/ dto/    MyBatis-Plus 数据访问（67 张业务表）
│     │  ├─ config/                 SecurityConfig（JWT + URL 角色隔离 + SSE ASYNC 放行）
│     │  ├─ security/               JwtAuthFilter / LoginUser
│     │  └─ common/ task/ util/     统一响应体 / 定时采集 / 工具
│     ├─ java/db/migration/        Flyway Java 迁移（V35__RepairDemoChain / V44__RepairChainSalt）
│     └─ resources/
│        ├─ application.yml         公共配置（${ENV} 占位，入库）
│        ├─ application-dev.yml     开发配置（演示默认值，入库）
│        ├─ application-prod.yml    生产配置（仅环境变量注入，入库）
│        ├─ ai/                     AI 助手项目知识（project-knowledge.md）+ 五端页面目录（pages.json）
│        └─ assets/seal/            签章素材
├─ frontend/                        Vue 3 + Vite + TS 前端（端口 5175）
│  ├─ package.json  vite.config.ts  /api 代理到 8082
│  ├─ .env.development / .env.production   VITE_API_BASE_URL / VITE_AMAP_JS_KEY / VITE_AMAP_JSAPI_ENABLED
│  └─ src/
│     ├─ views/                     52 个页面文件（企业 18 + 省厅 10 + 核查 4 + 国家 6 + 超管 7 + 公共/通用 7）
│     ├─ components/ layout/        StatCard / EmptyState / FormulaHelp / AiAssistant（全站小碳）/ 主布局
│     ├─ router/ stores/ utils/     路由守卫 / Pinia / Axios 封装 / 演示账号
│     ├─ config/ styles/            配置 / 全局样式
│     └─ assets/                    自绘 Logo / 签章 / 插画（SVG/Canvas，零版权）
├─ backend/src/main/resources/db/migration/   Flyway V1~V56 自动迁移（首次启动按版本顺序执行）
│   ├─ V1__init_schema.sql                   初始 60 张业务表
│   ├─ V2__base_data.sql                     角色/字典/配置/基础排放因子
│   ├─ V3__demo_seed.sql                     5 端演示账号 + 演示业务记录（活动/护照/化验/供应链/物流）
│   ├─ V4__fill_empty_tables.sql             补齐空表（物流运单/监管快照/权限树等）
│   ├─ V5__ceads_emission_data.sql           CEADS 国家 1997-2022 年 + 31 省 + 分行业排放
│   ├─ V6__standards_and_policy_library.sql  方法学库 + 政策库 + 合规日历
│   ├─ V7__gap_fixes.sql                     字典补全 + CBAM CN 基准 + 能效对标 + API Key + Scope 3
│   ├─ V8__standards_calendar_expansion.sql  方法学/政策/合规日历扩种 + CEA 参考价配置
│   ├─ V9__hash_chain_payload_text.sql       哈希链 payload 改 LONGTEXT（指纹稳定性修复）
│   ├─ V10__city_coverage_seed.sql           市州覆盖演示数据（黔西南/黔东南企业 + 4 州活动数据）
│   ├─ V11__activity_2025_backfill.sql       2025 年度活动数据回填（同比口径）
│   ├─ V12__evidence_chain.sql               证据链表 ent_evidence_chain（FR-12）
│   ├─ V13__epd_verification.sql             EPD 核查：发现项 finding_type 列
│   ├─ V14__evidence_chain_demo.sql          证据链演示数据（V16 重挂真实业务对象）
│   ├─ V15__coal_threshold_seed.sql          商品煤质量阈值字典（灰分/硫分/发热量/水分）
│   ├─ V16__evidence_demo_relink.sql         证据链演示数据改挂真实报告/护照/足迹
│   ├─ V17__drop_unused_tables.sql           删除 4 张被取代的无引用表（快照/OCR 任务/核算批次）
│   ├─ V18__emission_factor_expansion.sql    排放因子扩充（14 种燃料/煤气 + 5 种 F-gas，共 38 条）
│   ├─ V19__audit_snapshot.sql               审计快照表 sys_audit_snapshot
│   ├─ V20__register_active_unique.sql       注册活动申请 username / org_code 唯一键（生成列 + 唯一索引）
│   ├─ V22__passport_chain_anchor.sql        已有链上区块的护照 hash_value 对齐链尾 data_hash（F10 锚点）
│   ├─ V23__passport_chain_backfill.sql      为其余护照补写 PASSPORT 链上区块并统一锚点（空库启动验链 83 块全 OK）
│   ├─ V24__sys_file_sha256.sql              sys_file 增加 SHA-256 摘要（CBAM 证书四值锚点）
│   ├─ V25__rbac_menu_api_permissions.sql    菜单 + 接口级权限与角色授权
│   ├─ V26__national_discrepancy_disposition.sql  跨国互认异常扫码处置字段
│   ├─ V27__drop_schema_version.sql          删除历史版本表 qnct_schema_version（与线上库对齐）
│   ├─ V28__passport_issue_backfill.sql      终审签发护照持久化回填（补齐 carbon_passport + 链块核对）
│   ├─ V29__passport_application_snapshot.sql 护照申请保留产品名/标准快照列
│   ├─ V30__passport_review_flow.sql         护照申请自动流转 + 单位注释修正 + 省厅初审菜单/接口权限
│   ├─ V31__finding_org_scope.sql            核查发现项补 org_id 并回填（EPD 发现项纳入市州数据范围）
│   ├─ V32__carbon_report_archive_key.sql    报告按 (org_id, product_id, period) 去重 + 唯一键
│   ├─ V33__hash_chain_sequence.sql          哈希链序号表 sys_chain_sequence（行锁串行分配）
│   ├─ V34__seed_data_repairs.sql            种子数据修正（报告 hash/物流/证据/CBAM/碳账户/日历）
│   ├─ V36__activity_product_backfill.sql    活动数据按设施/期间/主产品回填 product_id
│   ├─ V37__schema_integrity.sql             统一 collation、补关键索引、清理冗余索引
│   ├─ V38__key_foreign_keys.sql             护照/报告/活动/物流/CBAM 关键链路外键
│   ├─ V39__query_indexes.sql                审计分页与活动数据年度查询索引
│   ├─ V40__api_key_expiry.sql               API Key 365 天过期 + 清理占位演示 Key
│   ├─ V41__gov_inspector_scope.sql          收敛省厅执法员权限（只保留大屏/派单/打卡/标准库）
│   ├─ V42__user_token_version.sql           sys_user.token_version 令牌版本吊销
│   ├─ V43__ent_user_org_scope.sql           ENT_USER 数据范围改为 ORG
│   ├─ V45__drop_dead_tables.sql             删除 4 张无读写空壳表
│   ├─ V46__business_closure.sql             EPD 证书 + CBAM 报送/审核字段
│   ├─ V47__closure_fields.sql               金融审批 / 整改闭环 / 核查归档字段
│   ├─ V48__user_last_active.sql             在线会话 last_active_time
│   ├─ V49__cbam_cert_sequence.sql           CBAM 证书流水序列表
│   ├─ V50__audit_time_index.sql             审计索引幂等兜底
│   ├─ V51__national_final_issue_reconcile.sql 国家级终审队列按申请单实况对齐
│   ├─ V52__admin_finance_permission.sql     超管端绿色金融菜单/接口权限
│   ├─ V53__energy_benchmark_standard_fix.sql 能效对标标准号/限额校正
│   ├─ V54__legal_citation_and_grid_factor_fix.sql 政策文号/CBAM/Scope3/贵州电网因子
│   ├─ V55__policy_citation_audit_fix.sql     发电指南/三项规则/CBAM 生效日自查修正
│   └─ V56__restore_cbam_dict_and_config.sql  旧基线库补齐 CBAM 年度字典与 EUA 参考价配置
├─ sql/                             运维脚本（cleanup_demo_data / update_emission_factor_yearly）+ snapshot 整库快照
├─ README.md                        唯一文档入口（含文档汇总 / 需求状态 / 审计状态）
├─ deploy/                                   docker-compose.yml + nginx.conf + .env.example
├─ scripts/                         gen-assets.mjs / build-backend.ps1 / start-backend.ps1
```

## 环境要求

JDK 17 · Maven 3.9+ · Node.js 18+（推荐 20/24 LTS）· MySQL 8.0+ · Redis 7（可选）· 端口 8082（后端）/ 5175（前端）

> 生产环境建议锁定 MySQL 8.1.x（本项目 Flyway 10.22 已兼容 8.4，但生产按已在 CI 验证的小版本锁定更稳）。
>
> **生产账号安全**：使用 `prod` profile 首次启动时，若 `enterprise / gov / agency / national / superadmin` 仍启用且密码仍是 README 公布的演示默认值，后端会自动把这些账号置为 `DISABLED` 并记录 WARN，启动继续进行，不会带着公开口令运行。首启若需超级管理员，可设置 `APP_BOOTSTRAP_ADMIN_PASSWORD`（≥12 位、非默认口令），后端会用它初始化 `superadmin` 并保持启用；其余账号请改为强 BCrypt 密码后重新启用，或直接创建正式账号。

> MySQL 不可用时认证和业务查询直接失败，不再返回演示账号或假数据；外部能力未配 Key 时：AI 走知识库降级、地图走 Canvas 兜底、OSS 走本地磁盘，**化验单识别会明确返回 503「服务未配置」**。

## 快速开始

### 1. 初始化数据库

```powershell
# 创建空库（不要在 MySQL 初始化目录预加载任何 sql/ 脚本）
mysql -uroot -p -e "CREATE DATABASE IF NOT EXISTS qnct DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci"
```

> **Flyway 是唯一数据库初始化入口**：后端首次启动时，Flyway 会自动按 V1→V56 顺序执行迁移脚本（`backend/src/main/resources/db/migration/`），幂等、已执行过的不重复。包含 67 张业务表、CEADS 历史排放、审计快照、演示组织/用户、演示业务记录、字典配置、38 条平台排放因子、方法学/政策/合规日历、能效对标、CBAM CN 基准、Scope 3 规则与市州覆盖演示数据。
>
> `sql/schema.sql`、`base-data.sql`、`demo-seed.sql` 已删除，不要再手工执行或挂载到 `docker-entrypoint-initdb.d`；否则会与 Flyway 迁移重叠（例如 V24 重复加列）。
>
> `sql/snapshot/qnct_full_20261209.sql` 仅作整库备份归档，不参与初始化；需要恢复时手工导入。
### 2. 配置密钥（外部能力可选，数据库配置必填）

```bash
# 后端真实密钥：复制模板为 backend/.env（已被 .gitignore 忽略，不要提交）
cp backend/.env.example backend/.env   # 本机模板；docker compose 用 deploy/.env.example
# 按需回填 DASHSCOPE_API_KEY / AMAP_WEB_KEY / OSS_* 等
```

- 本机数据库配置集中在 `backend/.env`（已被 Git 忽略）；部署时可用进程环境变量覆盖。
- 前端高德 JS Key 在 `frontend/.env.development` 的 `VITE_AMAP_JS_KEY`（浏览器公开 Key，可入库；建议在控制台配域名白名单）。JSAPI 默认关闭：高德 2.0 需要 `eval` 与 blob worker，严格 CSP 下会产生违规并被拦截；确需真实底图时设 `VITE_AMAP_JSAPI_ENABLED=true`，并同步在 nginx CSP 增加 `worker-src 'self' blob:`、`script-src` 的 `'unsafe-eval'` 等指令（安全权衡由部署方确认）。
- 所有填 Key 位置均带中文注释 `【此处需填入API Key】`，全局搜索即定位。
- 仓库不再内置默认 MySQL 密码、`JWT_SECRET` 或 `HASH_SALT`；未配置 `backend/.env` / 环境变量时，后端启动会直接报占位符未解析，避免误用演示密钥。

### 3. 启动后端

```powershell
# 一键构建（脚本自动选择 JDK 17）
powershell -ExecutionPolicy Bypass -File scripts\build-backend.ps1

# 启动（脚本自动使用 JDK 17 的 java）
powershell -ExecutionPolicy Bypass -File scripts\start-backend.ps1
```

手动构建/启动：

```powershell
$env:JAVA_HOME = 'D:\jdk\temurin-17\jdk-17.0.20.1+1'
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
cd backend
mvn -DskipTests package          # → target\qnct-backend.jar
& "$env:JAVA_HOME\bin\java.exe" -jar target\qnct-backend.jar
```

或直接在 IDEA 运行 `com.qnct.QnctApplication`（`application.yml` 已配 `spring.config.import` 自动读取 `backend/.env`，无需手动配环境变量）。服务：http://127.0.0.1:8082 ，健康检查 `/actuator/health`。

> **同一时间只能运行一个后端**：IDEA Run 与后台常驻实例（`scripts/start-backend.ps1`）共用 8082，端口冲突时先停掉另一个。

### 4. 启动前端

```bash
cd frontend
npm install
npm run dev        # http://localhost:5175 或 http://127.0.0.1:5175（dev profile 默认均放行）
```

Dev 代理自动把 `/api` 转发到后端 8082。生产构建：`npm run build`，产物 `frontend/dist`，由 Nginx 托管并将 `/api` 反代到 8082。

## 数据库与 SQL 脚本

| 文件 | 用途 | 实跑结论 |
| --- | --- | --- |
| `backend/src/main/resources/db/migration/V1~V56` | Flyway 迁移（**53 个 SQL 脚本 + V35/V44 Java 迁移**，V21 预留） | 唯一数据库初始化入口，自动创建 `flyway_schema_history` |
| `sql/update_emission_factor_yearly.sql` | 排放因子年度换版模板 | 手工执行：旧版置 EXPIRED + 新版 INSERT；示例值需按当期公告替换（全国 0.5366 / 贵州 0.4989 为当前示例） |
| `sql/cleanup_demo_data.sql` | 演示业务数据清理 | 手工执行，默认不跑；清业务数据（含证据链/审计快照）并重置哈希链、CBAM 证书序列，保留账号/字典/标准库 |
| `sql/snapshot/qnct_full_20261209.sql` | 整库备份归档（V56 全量，68 表 = 67 业务表 + `flyway_schema_history`） | 不参与初始化；需要恢复时手工导入 |

`sql/` 只保留两个人工运维脚本 + 一个整库快照归档，不再承担建库、建表或种子数据初始化。

Flyway V1~V56 迁移内容（按实际文件名，后端首次启动自动执行）：

| 版本 | 文件名 | 内容 |
|------|--------|------|
| V1 | `V1__init_schema.sql` | 初始 60 张业务表（sys_* / ent_* / sc_* / carbon_* / nat_* / fin_* 等域） |
| V2 | `V2__base_data.sql` | 角色字典、系统配置、基础字典、演示 5 端账号 |
| V3 | `V3__demo_seed.sql` | 演示业务记录（活动数据/护照/化验/供应链/物流/整改） |
| V4 | `V4__fill_empty_tables.sql` | 补齐空表数据（物流运单、监管快照、权限树等） |
| V5 | `V5__ceads_emission_data.sql` | CEADS 国家 1997-2022 年排放（26 年）+ 31 省排放 + 分行业排放 |
| V6 | `V6__standards_and_policy_library.sql` | 方法学库 12 条 + 政策库 7 条 + 合规日历 6 条 |
| V7 | `V7__gap_fixes.sql` | 字典补全 10 组 + CBAM CN 基准 27 条 + CBAM 核查报告/证书表 + 能效对标 9 条（V53 校正为 8 条现行标准）+ API Key 表 + Scope 3 规则 7 条 |
| V8 | `V8__standards_calendar_expansion.sql` | 方法学扩至 24 条 + 政策扩至 10 条 + 日历扩至 10 条 + CEA 参考价配置 |
| V9 | `V9__hash_chain_payload_text.sql` | `sys_hash_chain.payload_json` 改 LONGTEXT，消除 JSON 规范化导致的指纹漂移 |
| V10 | `V10__city_coverage_seed.sql` | 黔西南/黔东南演示企业 + 4 个市州 2025/2026 月度活动数据（大屏全覆盖） |
| V11 | `V11__activity_2025_backfill.sql` | 2025 年度活动数据回填（同比口径一致，约 +8.4%） |
| V12 | `V12__evidence_chain.sql` | 证据链表 `ent_evidence_chain`（FR-12 逐条关联） |
| V13 | `V13__epd_verification.sql` | 核查发现项增加 `finding_type`（EPD 整改 / CAP / 抽样等） |
| V14 | `V14__evidence_chain_demo.sql` | 证据链演示数据（V16 修正为真实业务对象） |
| V15 | `V15__coal_threshold_seed.sql` | 商品煤质量阈值字典（可配置，默认 灰分30%/硫分1.0%/发热量18MJ/kg/水分15%） |
| V16 | `V16__evidence_demo_relink.sql` | 清理 V14 悬空重复行，改挂真实报告 5320/5314、护照 6004、足迹 4 |
| V17 | `V17__drop_unused_tables.sql` | 删除已被取代且无读写的表：`gov_summary_snapshot` / `ocr_task` / `carbon_task` / `carbon_result_item` |
| V18 | `V18__emission_factor_expansion.sql` | 排放因子扩充至 38 条：汽油/煤油/燃料油/LPG/原油/石脑油/石油焦、无烟煤/烟煤/次烟煤/褐煤、焦炉/高炉/转炉煤气、SF₆/HFC-134a/HFC-32/R410A/R404A（IPCC 2006 缺省值 × NCV、AR5 GWP100） |
| V19 | `V19__audit_snapshot.sql` | 审计快照表 `sys_audit_snapshot`（写请求字段级前后快照，配合 `app.audit.*`：AUDIT_ENABLED / AUDIT_MAX_BODY_BYTES / AUDIT_MAX_SNAPSHOT_BYTES） |
| V20 | `V20__register_active_unique.sql` | `sys_register_apply` 活动申请唯一约束（生成列 `active_username` / `active_org_code` + 唯一键），防并发重复注册 |
| V22 | `V22__passport_chain_anchor.sql` | 将「已有链上区块」的护照 `hash_value` 对齐为链尾区块真实 `data_hash`，修复公开验真恒为差异的历史占位值 |
| V23 | `V23__passport_chain_backfill.sql` | 为其余无链上区块的演示护照按全局链尾顺序补写 PASSPORT 区块（h(i)=SHA256(salt‖h(i−1)‖SHA256(payload‖salt))），随后统一对齐锚点；48 张护照全部可验真，空库启动验链 83 块全 OK |
| V24 | `V24__sys_file_sha256.sql` | `sys_file` 增加 SHA-256 摘要，CBAM 证书文件、哈希链 payload 与公开验真 verify_hash 形成四值一致锚点 |
| V25 | `V25__rbac_menu_api_permissions.sql` | 补齐菜单权限 + 46 条接口权限（api:*），按端/角色授权；登录下发权限、前端菜单过滤、后端 PermissionInterceptor 校验 |
| V26 | `V26__national_discrepancy_disposition.sql` | `nat_mutual_scan` 增加处置状态/处置人/意见/时间，异常扫码支持待处理 → 核查中 → 已处置/已驳回 |
| V27 | `V27__drop_schema_version.sql` | 删除已被 `flyway_schema_history` 取代的历史版本表 `qnct_schema_version`，使空库迁移结果与线上库一致 |
| V28 | `V28__passport_issue_backfill.sql` | 终审签发护照持久化回填：为可确定申请单的历史 APPROVED 记录补建 `carbon_passport` 行（t→kg 换算），仅挂接真实链块，不伪造存证 |
| V29 | `V29__passport_application_snapshot.sql` | `passport_application` 增加 `product_name` / `standard` 快照列，保留企业申请时填写的产品与适用标准 |
| V30 | `V30__passport_review_flow.sql` | 核查任务支持待领取（agency_id 可空）；修正足迹表单位注释；新增省厅「护照初审」菜单与接口权限 |
| V31 | `V31__finding_org_scope.sql` | `gov_verification_finding` 增加 `org_id` 并按任务/企业名回填；EPD 审批/驳回（task_id 为 NULL）的发现项纳入 REGION 数据范围与 summary 统计 |
| V32 | `V32__carbon_report_archive_key.sql` | 核算报告按 `(org_id, product_id, period)` 去重并加唯一键，修复报告归档 500 与多产品互相覆盖 |
| V33 | `V33__hash_chain_sequence.sql` | 新增 `sys_chain_sequence` 单行序列表，哈希链并发写入改为数据库行锁串行分配序号 |
| V34 | `V34__seed_data_repairs.sql` | 修正演示报告 hash、物流 sc_flow_id、证据错挂、CBAM 设施归属、2025 碳账户、demo API Key、合规日历 deadline |
| V35 | `V35__RepairDemoChain`（Java） | 按运行时 `HASH_SALT` 重写 15 个 PASSPORT 链块 payload 并重算 401–483 种子链哈希，仅对原始种子链执行 |
| V36 | `V36__activity_product_backfill.sql` | 活动数据按设施/期间报告/主产品回填 `product_id`，为按产品拆分报告做准备 |
| V37 | `V37__schema_integrity.sql` | 统一 12 张表 collation；`carbon_report.task_id` 置空废弃；补关键索引、删前缀冗余索引 |
| V38 | `V38__key_foreign_keys.sql` | 为护照/报告/活动/物流/CBAM 关键链路补外键 |
| V39 | `V39__query_indexes.sql` | 审计分页 `idx_audit_operate_time(operate_time,id)`、活动数据年度 `idx_act_period(period)` 索引 |
| V40 | `V40__api_key_expiry.sql` | 存量 API Key 补 365 天过期、清理 V7 占位演示 Key、默认 scope 增加 `open:passport` |
| V41 | `V41__gov_inspector_scope.sql` | 收敛 GOV_INSPECTOR：保留大屏/派单/打卡/标准库，收回初审、因子库、签章等写权限 |
| V42 | `V42__user_token_version.sql` | `sys_user.token_version`：改密/停用/锁定后旧 JWT 立即失效 |
| V43 | `V43__ent_user_org_scope.sql` | ENT_USER 数据范围由 SELF 改为 ORG（企业内协作共享本企业数据） |
| V44 | `V44__RepairChainSalt`（Java） | 按运行时 `HASH_SALT` 重算 V3 种子链 + V23 补链范围（401–516）的哈希 |
| V45 | `V45__drop_dead_tables.sql` | 删除无读写的空壳表：`ent_facility` / `sc_supplier_contract` / `ent_rectify_budget` / `sys_server_metric` |
| V46 | `V46__business_closure.sql` | EPD 证书文件/哈希/签发人时间字段；CBAM 申报提交与国家级审核、回执字段 |
| V47 | `V47__closure_fields.sql` | 金融批复额度/审批意见、整改闭环确认、核查任务归档文件与时间字段 |
| V48 | `V48__user_last_active.sql` | `sys_user.last_active_time`，JWT 过滤器分钟级刷新，用于在线会话统计 |
| V49 | `V49__cbam_cert_sequence.sql` | 新增 `cbam_cert_sequence`：CBAM 证书编号按「年度-企业」行锁串行分配 |
| V50 | `V50__audit_time_index.sql` | `idx_audit_operate_time` 幂等兜底：V39 已建时跳过，缺失才补建 |
| V51 | `V51__national_final_issue_reconcile.sql` | 国家级终审队列按申请单实况对齐：已签发 → APPROVED 回填护照/链号，已退回 → REJECTED，未到终审阶段 → 删除 |
| V52 | `V52__admin_finance_permission.sql` | 超管端绿色金融审批：新增 `admin:finance` 菜单 + `api:admin:finance` 接口权限并授予 `SUPER_ADMIN` |
| V53 | `V53__energy_benchmark_standard_fix.sql` | 能效对标标准号/限额校正：按现行国标 3 级限定值更新 8 条，删除无现行标准的 NCM 前驱体基准；修正煤炭、焦炭、电解铝、粗钢、水泥、火电、磷酸二铵标准号与指标口径 |
| V54 | `V54__legal_citation_and_grid_factor_fix.sql` | 政策文号（环气候〔2025〕23号、环气候〔2024〕30号、CCER 令第31号、发改环资〔2022〕622号）与 CBAM (EU) 2025/2083/2023-1773 生效日修正；合规日历正式期节点；Scope 3 类别编号；贵州电网因子 0.4989（公告2024年第33号） |
| V55 | `V55__policy_citation_audit_fix.sql` | 政策库自查：发电设施指南改 环办气候函〔2022〕485号（并注明 2026 年 237 号更新）、三项规则改 生态环境部公告2021年第21号、CBAM 2023/956 公布/生效日与 2023/1773 公布日修正 |
| V56 | `V56__restore_cbam_dict_and_config.sql` | 幂等补齐旧基线库缺失的 `CBAM_FACTOR_YEAR` 9 个年度字典项与 `cbam.eua.price` 配置（对齐 V2 种子） |

> **V21 说明**：V21 为预留版本，未创建迁移文件；Flyway `out-of-order=false` 下不要补建 V21，V1→V56 连续迁移允许缺 V21。
> **空壳表清理（V45）**：`ent_facility`、`sc_supplier_contract`、`ent_rectify_budget`、`sys_server_metric` 仅有种子数据、无代码读写，已删除；`sys_permission` / `sys_role_permission` / `sys_user_role` 已接入动态 RBAC，`ai_conversation` / `ai_message` 已接入 AI 会话历史，`sys_verify_log` 已接入公开验真留痕。
> **业务闭环字段（V46）**：`ent_product_footprint` 增加 EPD 证书字段 `epd_file_id` / `epd_verify_hash` / `epd_issue_by` / `epd_issue_time`；`ent_cbam_declaration` 增加报送/审核字段 `submit_time` / `review_by` / `review_time` / `review_comment` / `receipt_file_id` / `receipt_hash`。仅扩列，不新增表。
> **审批与归档字段（V47）**：`fin_credit_apply` 增加批复额度与审批意见字段（审批通过回写 `fin_credit_profile.credit_quota`）；`ent_rectify_issue` 增加闭环确认字段；`gov_inspection_task` 增加归档文件与归档时间。仅扩列，不新增表。
> **在线会话字段（V48）**：`sys_user` 增加 `last_active_time`，JWT 过滤器按分钟级节流刷新，管理端据此统计最近 30 分钟在线会话；不引入模拟会话表。

启动后端时，Flyway 自动检测版本并依次执行（幂等，已执行过的不重复）。

> **迁移日志**：V25 等权限种子使用 `INSERT IGNORE`，MySQL 会返回非致命的重复键告警；`application.yml` 已将 `DefaultSqlScriptExecutor` 收敛到 error 级别，避免启动日志噪声，迁移结果与幂等性不变。MySQL 8.4 由 Flyway 10.22 支持，生产仍建议按 CI 已验证的 8.0/8.1 小版本锁定部署。

## 演示账号

| 端 | 账号 | 密码 | 首页 |
| --- | --- | --- | --- |
| 超级管理员（系统运营端） | `superadmin` | `admin888` | `/admin/dashboard` |
| 省生态环境厅（监管端） | `gov` | `gov888` | `/gov/big-screen` |
| 第三方核查机构（国际核查端） | `agency` | `agency888` | `/agency/dashboard` |
| 国家级审批部门（终审端） | `national` | `nat888` | `/national/issuance` |
| 企业（贵州黔能矿业） | `enterprise` | `ent888` | `/enterprise/dashboard` |

> 登录一律走后端 `/auth/login` + JWT（BCrypt 校验），前后端均已关闭 Mock 模式（`VITE_USE_MOCK=false`），后端不可达时直接报错而不是降级本地假登录。
>
> **生产安全**：生产构建默认隐藏登录页“演示账号一键进入”（仅 `VITE_DEMO_LOGIN=true` 的演示部署显示）；`prod` profile 首启会把仍使用公开默认口令的演示账号自动置为 `DISABLED`。如需首启拿到超级管理员，请设置 `APP_BOOTSTRAP_ADMIN_PASSWORD`（≥12 位、非默认口令），应用会用它初始化 `superadmin` 密码并保持启用。
>
> 注册开通演示账号（当前本地库已走完两级审批）：`qntnew` / `ent888`（企业，org #1016 / user #19）、`qnjgnew` / `agency888`（核查机构，org #1017 / user #20）。全新初始化的库中，需先在省厅「注册审批」通过 9001/9002，再到国家「注册终审」通过，账号才会自动创建。

### 演示 API Key

开放 API 使用请求头 `X-API-Key`。V40 已移除 V7 中不可用的占位演示 Key，生产/演示环境请由超级管理员在「开放 API 管理」中签发；新建 Key 默认 scope 为 `open:read,open:passport,open:verify`，默认 365 天过期。

## 角色与界面入口

三层权限控制：前端路由 `meta.roles` → 侧边栏菜单过滤 → 后端 Spring Security URL 级角色隔离（`/api/v1/{admin,gov,agency,enterprise,national}/**`）+ JWT 无状态鉴权；数据按 `data_scope` / `org_id` 做国家—省—市—企业四级隔离。企业管理员（`ENT_ADMIN`）与企业普通用户（`ENT_USER`）均为企业内 `ORG` 范围，共享本企业填报/核算数据；`SELF` 仅用于需要个人隔离的角色（如执法员个人打卡）。五端侧边栏均按业务分组展示（分组标题 + 子项，折叠时仅显示图标）。

- **企业端**：数据看板、碳数据填报、化验单识别、碳排核算与报告、能效对标、AI 碳管家、护照申请、供应链协同、Scope 3 分摊、物流追踪（含多式联运）、绿色金融、ESG 披露、出海数据包、整改计划与预算、碳账户与履约、产品碳足迹、CBAM 申报、证据链管理、标准与政策库。
- **省厅监管端**：态势大屏、市州碳排放详情、智能初审台、核查派单、核查工作台、因子库管理、意见书回传、注册审批、标准与政策库、移动执法 H5（`/checkin`）。
- **核查机构端**：数据看板、数据包接收、国际标准复核、护照签发、能效对标。
- **国家级审批部门端**：终审与发证中心、注册终审、跨国互认监控、宏观预测驾驶舱、国际关税预警、企业黑名单通报、标准与政策库。
- **超级管理员端**：运营看板、RBAC 权限控制（角色-菜单/接口权限树）、审计与可信存证中心、数据字典、开放 API 管理、系统运行与接口监控、标准与政策库（共享页）。
- **公开页**：护照扫码验真（`/verify`）、CBAM 证书验真（`/verify-cert`）、注册申请与进度查询（`/register`），均无需登录。

## 推荐演示路线

1. **填报 → 识别 → 核算**：`enterprise` 登录 → 碳数据填报月度活动数据 → 化验单识别上传照片（qwen3-vl-plus 读图抽出灰分/硫分/低位发热量）→ 人工确认入库 → 碳排核算与报告查看 F1~F5 明细。
2. **标准切换**：核算报告页切换「国家标准 / 行业标准 / 团体标准」→ EF、排放量、占比、图表、报告口径全页联动重算。
3. **AI 碳管家**：自然语言提问 → 带企业上下文流式（SSE）回答，政策解读 / 核算方法问答；登录后任意页面右下角「小碳」可全站问答、查数据库实况并直接跳转页面。
4. **物流追踪**（需配 `AMAP_WEB_KEY`）：登记车牌与起终点 → 后端调用高德驾车路径规划，返回真实道路折线 → 真实里程并按 F4 折算范围三排放；前端默认用 Canvas 绘制地理底图与轨迹（严格 CSP），未配 Key 或取不到数据时列表为空而不是伪造轨迹。
5. **护照申请 → 省审**：企业提交护照申请（状态机填报 → 省审）→ `gov` 智能初审台比对历史/基准，异常标红 + 预警原因 → 电子签章盖初审意见书。
6. **核查派单 → 复核**：省厅对异常企业派单 → 移动执法 H5 GPS 打卡（F9 离场判定）→ `agency` 接收出海数据包、国际标准复核 → 提交复核结论推送国家级。
7. **终审发证 → 验真**：`national` 终审通过 → 生成护照编号、写哈希链（F10）、生成防伪二维码（F11）→ 公开 `/verify` 扫码验真，展示存证哈希与是否被篡改。
8. **绿色金融 / 整改 / 出海 / ESG**：企业端绿色金融看信誉分雷达 + 预授信（F7/F8）；整改计划与预算 AI 生成措施 + 10% 预备费；出海数据包按 CBAM 模板导出 Excel；ESG 披露页查看 E/S/G 三栏实时指标。
9. **国家级宏观监管**：宏观预测驾驶舱 2030 情景外推 + 达峰结论；国际关税预警 CBAM 影响测算（F13，CN¥/€ 双币种）；跨国互认监控海外扫码回流与异常扫码处置（待处理 → 核查中 → 已处置/已驳回）；黑名单跨省通报与权限冻结。
10. **超管治理**：`superadmin` RBAC 配置四级隔离 → 审计与可信存证中心看操作日志、修改前后快照比对、SHA-256 一键验链异常标红 → 系统运行与接口监控。
11. **注册审批 → 自动开通**：`/register` 提交企业或核查机构申请（含证照）→ `gov` 在「注册审批」通过并转报 → `national` 在「注册终审」通过 → 自动创建组织与账号并写入 REGISTER 哈希链 → 用新账号登录对应端；省级/国家级账号不开放注册。四态迁移矩阵、409/401/403 口径与 curl 示例见 [`docs/注册审批状态机.md`](docs/注册审批状态机.md)。

## 核心规则与算法

后端全部由 Java 实现（JDK 自带 SHA-256，核算引擎为纯 Java 计算），F1~F13 与「文档汇总」中的需求状态一致：

- **F1 基本公式**：`E = AD × EF × GWP`，活动数据 × 排放因子 × 全球变暖潜势。
- **F2 化石燃料燃烧**（IPCC 完全氧化法）：`E = FC × NCV × CC × OF × 44/12`，NCV 来自化验单识别字段，体现「识别 → 核算」闭环。
- **F3 外购电力**：`E = AD电 × EF电网 / 1000`，省级因子库版本管理（Scope 2）。
- **F4 运输**：`E = Σ(载重 t × 里程 km) × EF运输`，物流轨迹求和里程（Scope 3）。
- **F5 总量与碳强度**：`E总 = Σ范围1+2+3`，`I = E总 ÷ Q产品`（功能单位 1t/1kWh/1kg）。
- **F6 智能初审波动**：`r = |X本期 − X基准| ÷ max(X基准, ε)`，超 ±20% 判异常。
- **F7 绿色金融信誉分**：`S = 40×完整度 + 25×及时性 + 20×稳定性 + 15×历史合规`。
- **F8 预授信额度**：`Q = Q基准 × k等级`（S≥90→1.0，80~89→0.85，70~79→0.7，<70→0.5）。
- **F9 打卡离场判定**：Haversine 球面距离，`d ≤ radius_m` 判有效打卡。
- **F10 哈希链防篡改**：`h_i = SHA256(salt ‖ h_{i−1} ‖ SHA256(data_i ‖ salt))`，链式牵制，任意篡改整链断裂。
- **F11 护照验真签名**：`token = SHA256(passport_no + ":" + site_salt)` 取前 16 位，二维码防伪。
- **F12 大屏热力分级**：市州排放 ÷ 全省总量映射五级着色（ECharts GeoJSON + visualMap）。
- **F13 CBAM 关税影响**：`影响额 ≈ Q出口 × I产品 × (1 − CBAM 因子) × EUA 参考价`，EUA 参考价按 87.27 €/tCO₂e（2026-11-19）配置，CBAM 因子按欧盟年度表 2026 年 97.5% → 2034 年 0。

## API 一览

共 **53 个控制器、196 个接口**，统一前缀 `/api/v1`，按端做 URL 级角色隔离：

| 端 | 控制器 | 前缀 | 接口数 | 主要职责 |
| --- | --- | --- | --- | --- |
| 认证 / 公开 | AuthController | `/auth` | 2 | 登录 / 登出 |
| 公开 / 注册 | RegisterController | `/auth/register` | 3 | 注册申请 / 进度查询 / 证照上传 |
| 认证 / 公开 | PublicController | `/public` | 3 | 护照扫码验真 + CBAM 证书验真（免登录） |
| 通用 | FileController | `/files` | 2 | 交付物与证照鉴权下载 |
| 通用 | NotificationController | `/notify` | 4 | 站内通知列表 / 未读数 / 已读 |
| 通用 | StandardsController | `/standards` | 3 | 方法学库 + 政策库 + 合规日历查询（V6） |
| 通用 | AiAssistantController | `/ai` | 2 | 全站 AI 助手「小碳」：项目知识 + 角色页面目录 + 数据库实况 + 导航指令（SSE）+ 会话历史（ai_conversation/ai_message） |
| 企业端 | EnergyDataController | `/enterprise/energy-data` | 3 | 碳数据填报 |
| 企业端 | LabVisionController | `/enterprise/lab-report` | 3 | 化验单多模态识别 / 确认入库 / 煤质合规校验 |
| 企业端 | CarbonCalcController | `/enterprise/calc` | 2 | 碳排核算 |
| 企业端 | ReportController | `/enterprise/report` | 3 | 核算报告生成 / 存证 / 归档列表 |
| 企业端 | AiController | `/enterprise/ai` | 1 | AI 碳管家流式问答（SSE） |
| 企业端 | PassportController | `/enterprise/passport` | 3 | 护照申请状态机 |
| 企业端 | SupplierController | `/enterprise/supply` | 6 | 供应链协同 |
| 企业端 | LogisticsController | `/enterprise/logistics` | 3 | 运单列表 / 公路运单 / 多式联运手工航点 |
| 企业端 | Scope3Controller | `/enterprise/scope3` | 2 | Scope 3 分摊汇总 / 重算（V12） |
| 企业端 | EvidenceController | `/enterprise/evidence` | 5 | 证据链新增/查询/删除（V12） |
| 企业端 | FinanceController | `/enterprise/finance` | 2 | 绿色金融信誉分 / 授信申请 |
| 企业端 | PackageController | `/enterprise/package` | 2 | 出海数据包（CBAM） |
| 企业端 | RectifyController | `/enterprise/rectify` | 4 | 整改计划 / 预算预估 / 提交 |
| 企业端 | VamController | `/enterprise/vam` | 3 | 瓦斯台账 / GB 21522 合规 |
| 企业端 | CarbonAccountController | `/enterprise/carbon-account` | 3 | 碳账户 / 履约登记 / 自动对账 |
| 企业端 | EsgController | `/enterprise/esg` | 1 | ESG 三栏披露（v7） |
| 企业端 | ProductFootprintController | `/enterprise/product-footprint` | 3 | 产品碳足迹 / EPD |
| 企业端 | CbamController | `/enterprise/cbam` | 5 | CBAM 设施注册 / 年度申报 |
| 省厅端 | ScreenController | `/gov/screen` | 4 | 态势大屏 |
| 省厅端 | ReviewController | `/gov/review` | 3 | 智能初审 / 预警原因 |
| 省厅端 | InspectionController | `/gov/inspection` | 8 | 核查派单 / 打卡 / 归档 |
| 省厅端 | CheckinController | `/gov/checkin` | 1 | 移动执法 GPS 打卡 |
| 省厅端 | FactorController | `/gov/factors` | 5 | 省级因子库管理 |
| 省厅端 | SealController | `/gov/seal` | 3 | 电子签章 / 盖章回传 |
| 省厅端 | GovVerificationController | `/gov/verification` | 8 | 核查工作台 / 发现项 / 整改 / EPD 核查（V13） |
| 省厅端 | GovRegisterController | `/gov/register` | 3 | 注册申请初审 / 通过 / 驳回 |
| 省厅端 | GovPassportController | `/gov/passport` | 2 | 护照初审待办 / 初审决定（通过·退回） |
| 省厅端 | GovRectifyController | `/gov/rectify` | 2 | 整改问题列表 / 整改闭环确认 |
| 核查机构端 | AgencyPackageController | `/agency/packages` | 2 | 数据包接收 / 下载 |
| 核查机构端 | AgencyReviewController | `/agency/review` | 3 | 国际标准复核 / 结论提交 |
| 通用 | EnergyBenchmarkController | `/energy` | 3 | 能效对标查询 / 分级 / 计算（企业端 + 核查端页面已接入） |
| 国家级端 | NationalFinalIssueController | `/national/issuance` | 3 | 终审发证 / 哈希链 / 二维码 |
| 国家级端 | NationalRegisterController | `/national/register` | 3 | 注册终审 / 自动开通账号 / 驳回 |
| 国家级端 | NationalMonitorController | `/national/monitor` | 3 | 跨国互认概览 / 扫码记录 / 异常扫码处置 |
| 国家级端 | NationalForecastController | `/national/forecast` | 2 | 宏观预测驾驶舱 |
| 国家级端 | NationalTariffController | `/national/tariff` | 3 | 国际关税预警（CBAM） |
| 国家级端 | NationalBlacklistController | `/national/blacklist` | 4 | 企业黑名单通报 |
| 国家级端 | CbamCertController | `/national/cbam/cert` | 7 | CBAM 核查报告登记 / 待签发 / 签发 / 列表 / 文件 / 吊销（v7+v9） |
| 国家级端 | CbamDeclarationController | `/national/cbam/declarations` | 3 | CBAM 申报国家级审核列表 / 通过 / 驳回 |
| 超管端 | RbacController | `/admin/rbac` | 10 | 用户 / 角色 / 菜单 / 角色-接口权限 / 四级隔离 |
| 超管端 | AuditCenterController | `/admin/audit-center` | 4 | 操作审计 / 快照比对 / 验链 |
| 超管端 | DictController | `/admin/dict` | 9 | 数据字典 / 基础配置 |
| 超管端 | AdminApiKeyController | `/admin/api-key` | 3 | 开放 API Key 签发 / 列表 / 吊销（v9） |
| 超管端 | AdminFinanceController | `/admin/finance` | 3 | 绿色金融申请列表 / 通过 / 驳回（授信批复） |
| 超管端 | MonitorController | `/admin/monitor` | 1 | 系统指标快照 |
| 开放 API | OpenApiController | `/open` | 4 | X-API-Key 鉴权 + 护照 / 核算报告 / 因子 / CN 产品查询（V7） |

统一响应体：`{ code, msg, data }`，`code=0` 成功；错误码：401 未登录 / Token 过期、403 越权、400 参数/业务校验、500 服务器异常。SSE/异步 dispatch 已放行二次鉴权，避免流式回答中途被截断。

## 构建与部署

```bash
# 后端打包
# 后端构建（脚本自动选择 JDK 17）
powershell -ExecutionPolicy Bypass -File scripts\build-backend.ps1

# 前端构建
cd frontend && npm run build      # 产物 frontend/dist

# Docker Compose 一键部署
cd deploy
cp .env.example .env              # 按需回填 API Key（不填也能起）
# 生成强密钥并填入 .env（prod 守卫会拒绝模板占位/短密钥）
openssl rand -hex 32              # JWT_SECRET / HASH_SALT
openssl rand -hex 24              # MYSQL_*_PASSWORD / REDIS_PASSWORD
# 如宿主机 3306/6379/80 被占用，修改 MYSQL_BIND_PORT / REDIS_BIND_PORT / HTTP_PORT
docker compose --env-file .env up -d --build
```

- 访问 http://localhost/ （Nginx 托管 `frontend/dist` + `/api` 反代后端）。
- 种子哈希链会在 V44 迁移中按 `HASH_SALT` 统一重算，自定义盐后启动验链仍应通过；更换盐后需保持 `.env` 不变。
- **`deploy/.env` 与 `backend/.env` 不能互用**：前者给 Compose（`MYSQL_HOST=mysql`、`MYSQL_PORT=3306`、`SPRING_PROFILES_ACTIVE=prod`，且必须显式提供 `CORS_ORIGINS` / `REDIS_PASSWORD`），后者给本机 jar（`127.0.0.1` + `dev`）。直接拿 `backend/.env` 跑 `docker compose` 会在变量插值阶段失败。
- 默认 `deploy/nginx.conf` 为 HTTP 直接服务，开箱即可启动；生产 HTTPS 用覆盖文件启用：证书放到 `deploy/ssl/cert.pem`/`key.pem`，执行 `docker compose -f docker-compose.yml -f docker-compose.https.yml up -d`（`${HTTPS_PORT:-443}` → 8443，TLS 实例使用 `nginx.ssl.conf`），无需手改 compose。
- `deploy/nginx.conf` 已针对 **SSE 长连接（AI 碳管家流式回答）** 关闭代理缓冲、放大超时。
- 后端 Docker 构建默认使用 `backend/docker-maven-settings.xml` 中的阿里云 Maven 镜像；海外构建可把 url 换成 Maven Central。
- MySQL 容器只创建空库，不再挂载 `sql/` 初始化脚本；后端首次启动由 Flyway 从空库顺序执行 V1→V56，Docker 与单独 jar 的初始化路径完全一致。
- 回滚：保留上一版 jar 与 dist，切换后重启即可；数据库升级前必须备份。

### 生产上线验证清单

> 以下步骤必须在**目标服务器 + 真实域名**执行；本地自签名证书/WSL Docker 的结果不能替代。执行前准备：域名 `DOMAIN`、证书路径、服务器 SSH、云安全组权限。

```bash
DOMAIN=app.example.com

# 1) DNS 与证书链
getent hosts "$DOMAIN"
openssl s_client -connect "$DOMAIN:443" -servername "$DOMAIN" </dev/null 2>/dev/null \
  | openssl x509 -noout -subject -issuer -dates

# 2) 80 → 443、HSTS、CSP
curl -sSI "http://$DOMAIN/" | head -5
curl -sSI "https://$DOMAIN/" | grep -Ei 'strict-transport-security|content-security-policy'

# 3) 公网可达性（登录页 / 健康检查 / 公开验真）
curl -sS -o /dev/null -w 'login=%{http_code}\n' "https://$DOMAIN/login"
curl -sS "https://$DOMAIN/actuator/health"
curl -sS "https://$DOMAIN/api/v1/public/verify/<真实护照token>"

# 4) 端口与防火墙（宿主机 + 云安全组）
ss -lntp | grep -E ':(80|443|8082)\b'
# 云控制台确认：443 对公网开放；8082/3306/6379 不直接暴露公网
```

- [ ] 证书链完整、域名匹配、剩余有效期 ≥30 天
- [ ] HTTP 自动跳转 HTTPS，HSTS/CSP 响应头存在（默认 CSP 不含 `unsafe-eval` / blob worker；企业看板、核算报告等 ECharts 页面控制台无 CSP 违规）
- [ ] 登录页、健康检查、公开验真接口从公网可达
- [ ] 8082/3306/6379 仅内网可达
- [ ] 证书续期方式已配置（如 `certbot renew --dry-run`）并写入运维记录
- [ ] 记录域名、证书签发方/到期日、端口映射、安全组规则

### 备份与恢复演练

生产升级或恢复前，按以下步骤完成一次演练（脚本位于 `deploy/`）。备份脚本优先使用 `.env` 中的 `MYSQL_BACKUP_HOST/PORT/USER/PASSWORD`（宿主机可达地址），backend 容器内部仍使用 `MYSQL_HOST/PORT` + `MYSQL_APP_USER/PASSWORD`。

```bash
# 1) 备份当前库（deploy/.env 或 MYSQL_* 环境变量提供连接信息）
#    备份包含 flyway_schema_history，并生成 .sha256 校验文件
powershell -ExecutionPolicy Bypass -File deploy/backup.ps1 -OutDir deploy/backups
# Linux / WSL / macOS：
# deploy/backup.sh deploy/backups

# 2) 恢复到独立演练库（目标库不存在时自动创建；会先清空该库全部表）
powershell -ExecutionPolicy Bypass -File deploy/restore.ps1 -Latest -Db qnct_restore -AutoConfirm
# Linux / WSL / macOS（恢复前自动校验 SHA256，并先备份当前库）：
# deploy/restore.sh deploy/backups/<备份文件>.sql

# 3) 对比核心表行数与最新业务时间
mysql -uroot -p qnct_restore -e "SELECT COUNT(*) FROM sys_org; SELECT MAX(operate_time) FROM sys_audit_log;"

# 4) 用恢复库启动后端，确认 Flyway 校验通过
#    日志应出现：Successfully validated ... / Schema `qnct_restore` is up to date
#    （spring.flyway.schemas 跟随 MYSQL_DB，恢复到独立库也能正确 validate）

# 5) 回滚演练：在测试库制造一次变更，再用发布前备份恢复
powershell -ExecutionPolicy Bypass -File deploy/restore.ps1 -File deploy/backups/<发布前备份>.sql -Db qnct -AutoConfirm
#    启动上一版 jar / dist，确认 /actuator/health = UP，再切回新版本
```

> WSL 通过 `/mnt/c/...` 直接执行仓库内 `.sh` 时，仓库已用 `.gitattributes` 固定 `*.sh` 为 LF。若本地是旧检出（`core.autocrlf=true` 导致 CRLF），先执行 `git add --renormalize . && git checkout -- '*.sh'`，或对 `deploy/*.sh scripts/*.sh` 执行 `dos2unix`。

`restore.ps1` / `restore.sh` 不再删除 `flyway_schema_history`：恢复后历史版本与 schema 一致，Flyway 直接 validate；只有备份文件本身缺少历史表时才会提示重新 backup。CI 另有 `migration` job，在全新 MySQL 8.0 上空库执行 V1→最新并 validate。备份/恢复脚本的数据库密码写入 0600/临时 option file，不出现在进程命令行；恢复前强制校验 `.sha256` 并自动做一次当前库备份。

## 测试

- **关键链路浏览器实测**：真实 JWT 登录 → 化验单上传识别（配置 `DASHSCOPE_API_KEY` 后使用 qwen3-vl-plus，字段精确匹配）→ 确认入库 → AI 碳管家流式回答 → 核算标准切换（国标 / 行标 / 团标联动）→ 物流路径规划与 Canvas 轨迹（严格 CSP 下无 eval/worker 违规）。
- **接口冒烟**：196 个接口 × 五端角色权限矩阵，未登录 / 越权访问受保护接口返回 401 / 403。
- **注册链路**：13/13 接口端到端 + 重启冒烟 7/7，企业与核查机构各开通 1 个账号，哈希链 460—464 对账 0 处不一致。
- **自动化回归**：后端 `mvn test`（104 个测试类、437 个 @Test + 1 个 @ParameterizedTest，全量 445 用例：核算/CBAM、AI 隔离、哈希链、RBAC、Screen、CBAM 验真/证书四值/文件下载授权 MockMvc、证据链隔离、Scope3 分摊、404 映射、审计过滤/脱敏/快照注册、开放 API 机构隔离、数据包接收状态、文件存储路径穿越/畸形 Base64、JWT 吊销、RBAC 接口拦截等）；前端 `npm run test`（Vitest 18 文件 56 用例）+ `npm run type-check`。
- **降级验证**：MySQL / Redis / 大模型 / 地图 / OSS 任一不可用时返回明确错误或空状态，不注入演示数据，页面不白屏。
- **存证回归**：哈希链一键验链，篡改任意区块导致整链断裂并标红；公开验真页比对 token 与存证。
- **页面走查**：五端 52 个页面 + 公共组件全角色回归（推荐演示路线即回归清单）。

## AI 使用说明

本项目开发过程中使用 AI 编程助手（Qoder 等）辅助：① 样板代码生成（CRUD 骨架、Vue 页面骨架、Excel/CSV 导出）；② 文档与 README 编写；③ 问题排查（SSE 异步鉴权截断、Mock Token 401 跳登录、高德底图白屏、核算标准联动）。核心算法（F1~F13 核算/哈希链/信誉分/CBAM 测算）按需求文档设计、AI 辅助实现，均经人工评审与浏览器实测验证。

## Git 提交说明

分支策略：`main`（可发布）+ 功能分支 `feature/<模块>`；提交信息格式 `type(scope): 摘要`，type ∈ feat/fix/docs/style/refactor/test/chore。

**不入库**（`.gitignore` 已排除）：`backend/.env`、`deploy/.env`（真实数据库密码 / API Key）、`node_modules/`、`dist/`、`backend/target/`、`uploads/`、`backend/data/`、`*.log`、`.idea/`、`.vscode/`。`application.yml` / `-dev.yml` / `-prod.yml` 仅含 `${ENV}` 占位或演示默认值，可安全入库；前端 `VITE_AMAP_JS_KEY` 为浏览器公开 Key，可入库（建议配域名白名单）。

## 常见问题（FAQ）

- **Windows 下 npm 命令找不到**：PowerShell 用 `npm.cmd run dev`（Git Bash 用 `npm` 即可）。
- **后端编译报 JDK 版本错误**：必须显式指定 Temurin17，系统默认 JDK 不可用。
- **IDEA 报「Port 8082 was already in use」**：已有另一个后端实例占用 8082，先停掉它（同一时间只能跑一个后端）。
- **接口报 500 / 无数据**：检查 MySQL 连接；首次启动 Flyway 已自动执行 V1~V56；数据库故障不再自动切换演示数据。
- **AI 回答是固定话术**：未填 `DASHSCOPE_API_KEY`，自动走本地知识库降级；填入后即 qwen-plus 实时回答。
- **物流地图白屏 / CSP 报错**：前端默认 Canvas 地理底图，不加载高德 JSAPI（2.0 需要 eval/blob worker，与最小权限 CSP 冲突）；确需高德底图时设 `VITE_AMAP_JSAPI_ENABLED=true` 并同步放宽 nginx CSP。

---

## 国家碳数据来源与政策依据

本项目所有种子数据均来自**公开权威渠道**，可追溯可审计。

### 一、碳排放原始数据

| 数据表 | 内容 | 来源 | 年份覆盖 |
|--------|------|------|----------|
| `nat_emission_year` | 全国年度 CO₂ 排放（26 年连续序列） | **中国碳核算数据库 CEADs**（国家统计局 + 中科院地理所 + 英中心） | 1997-2022 |
| `prov_emission_year` | 31 个省（自治区/直辖市）年度 CO₂ 排放 | **CEADs 省域排放账户**（含 2000/2005/2010/2015 四个基准年普查数据） | 1997-2022 |
| `nat_sector_emission` | 全国分行业排放（煤炭/电力/钢铁/化工/建材/有色/交通/建筑） | **CEADs 行业账户 + 国家发改委宏观经济研究院** | 2005-2022 |

> **CEADs**（中国碳核算数据库，China Carbon Accounting Database）是国内最权威的碳核算与气候变化研究数据库，由国家发改委能源研究所和英国可持续发展研究所联合建设，覆盖国家 / 省 / 城市 / 行业 / 企业五个层级。系统宏观预测驾驶舱使用 CEADs 历史排放数据做内生外推到 2030 年。

### 二、排放因子库（`emission_factor` 表，38 条平台因子）

| 因子类别 | 数据来源 | 覆盖范围 |
|----------|----------|----------|
| 能源燃烧 | 生态环境部《省级温室气体清单编制指南》+ IPCC 2006 清单指南（2019 修订）缺省值 | 原煤（及无烟煤/烟煤/次烟煤/褐煤）、焦炭、汽油、煤油、柴油、燃料油、LPG、原油、石脑油、石油焦、天然气、焦炉/高炉/转炉煤气 |
| 电网 | 生态环境部、国家统计局公告 2024 年第 33 号 | 全国电网 0.5366 kgCO₂e/kWh；贵州电网 0.4989 kgCO₂e/kWh（2022 年省级因子） |
| 材料隐含碳 | GB/T 24067 / ISO 14067 产品碳足迹方法 | 碳酸锂、磷酸、LFP 前驱体、三元前驱体 |
| 工业过程 | GB/T 32150/32151 系列 + IPCC 2006 Vol.3 | 石灰石分解、电解铝（含 PFC）、电弧炉炼钢、水泥熟料、煤制氢 |
| 逸散 / F-gas | IPCC AR5 (2014) GWP100 | SF₆、HFC-134a、HFC-32、R410A、R404A |
| 运输 | 交通运输部指南 + IPCC 2006 | 公路货运、铁路、水运、航空 |

> 因子表按 `factor_code + version` 版本化，带 `factor_year / geo_scope / valid_from / status` 字段，旧版置 EXPIRED、新版 INSERT 即可回溯历史核算期；年度换版模板见 `sql/update_emission_factor_yearly.sql`。V18 扩充的燃料因子为 IPCC 缺省 EF × NCV 折算值（计算式见迁移注释），F-gas 为 AR5 GWP100；查不到权威公开值的区域电网/省级因子未添加。

### 三、能效对标基准（`energy_benchmark` 表，8 条现行国标）

> `benchmark_value` 统一取对应现行国家标准的 **3 级限定值**（现有企业合规底线），标准号与数值经全国标准信息公共服务平台 / 国家标准全文公开系统核对（2026-12）。
>
> **平台口径声明**：`upper_alert` / `upper_warning` / `upper_blacklist` 是平台按基准值劣化方向生成的对标阈值（默认 1.0× / 1.2× / 1.5×），**不是国标分档**，不得表述为「国标四档阈值」。转炉工序为负值指标（回收能源大于消耗），平台阈值按 -10 / -5 / 0 递增设置，避免乘负数导致判定方向反转。系统自动计算企业实际值属于哪档，映射到 `ENERGY_LEVEL` 字典（BENCHMARK/ATTENTION/WARNING/BLACKLIST）。
>
> **说明**：能效对标已提供企业端 / 核查端页面，输入实际值即可调用 `/api/v1/energy/benchmark/calc` 输出平台四档判定。

| 行业 | 产品 | 指标 | 单位 | 3级限定值 | 标准号（依据） |
|------|------|------|------|--------|--------|
| 煤炭采选 | — | 吨原煤生产综合能耗（井工） | kgce/t | 10.8 | GB 29445-2025 |
| 煤炭采选 | 原煤（露天开采） | 吨原煤生产综合能耗（露天） | kgce/t | 8.0 | GB 29445-2025 |
| 炼焦 | 焦炭 | 吨焦炭生产综合能耗（顶装焦炉） | kgce/t | 135.0 | GB 21342-2025 |
| 电解铝 | 电解铝 | 铝液交流电耗 | kWh/t | 13350.0 | GB 21346-2022 |
| 钢铁 | 粗钢 | 转炉工序单位产品能耗 | kgce/t | -10.0 | GB 21256-2025 |
| 水泥 | 熟料 | 水泥熟料综合能耗 | kgce/t | 117.0 | GB 16780-2021 |
| 火力发电 | — | 供电标准煤耗（600MW 超超临界） | gce/kWh | 291.0 | GB 21258-2024 |
| 基础化工 | 磷酸二铵 | 吨 DAP 综合能耗（传统法粒状） | kgce/t | 275.0 | GB 21344-2023 |

### 四、CBAM CN 产品基准（`ref_cn_product` 表，27 条）

> 当前全国碳市场 2.0 尚未发布完整产品级基准，CBAM 模块采用 **CEADS 行业均值**作为过渡基准值（单位产品 kgCO₂e），覆盖贵州主导产业（煤炭/电力/钢铁/铝/水泥/煤化工/新能源材料）。CBAM 第一阶段覆盖产品（钢铁/铝/水泥/化肥/电力/氢）已标记 `cbam_phase1=1`。后续可无缝替换为生态环境部正式发布的产品基准。

| CN 编码 | 产品 | 行业 | CBAM 阶段 | CEADS 行业均值 |
|---------|------|------|-----------|----------------|
| 2601110000 | 烧结铁矿 | 黑色金属采选 | — | 280 kgCO₂e/t |
| 2605130000 | 锌精矿 | 有色金属采选 | — | 850 kgCO₂e/t |
| 2701110000 | 原煤 | 煤炭采选 | — | 180 kgCO₂e/t |
| 2701120000 | 精煤（洗选） | 煤炭洗选 | — | 210 kgCO₂e/t |
| 2704000000 | 焦炭 | 炼焦 | — | 480 kgCO₂e/t |
| 2803210000 | 盐酸 | 基础化学原料 | — | 320 kgCO₂e/t |
| 2809200000 | 磷酸 | 无机酸制造 | — | 420 kgCO₂e/t |
| 2834210000 | 磷酸二铵（DAP） | 氮肥制造 | — | 560 kgCO₂e/t |
| 2834220000 | 磷酸一铵（MAP） | 氮肥制造 | — | 480 kgCO₂e/t |
| 2836300000 | 碳酸锂 | 电池材料 | — | 480 kgCO₂e/t |
| 2836600000 | 碳酸钴 | 电池材料 | — | 320 kgCO₂e/t |
| 2850120000 | NCM 三元前驱体 | 电池材料 | — | 780 kgCO₂e/t |
| 2850130000 | 磷酸铁锂（LFP） | 电池材料 | — | 620 kgCO₂e/t |
| 2850110000 | 钴酸锂（LCO） | 电池材料 | — | 560 kgCO₂e/t |
| **2871600000** | **原铝锭** | **电解铝** | **✓ 第1阶段** | **16000 kgCO₂e/t** |
| 2871120000 | 氧化铝 | 铝冶炼 | — | 950 kgCO₂e/t |
| **2872000000** | **电解铝** | **电解铝** | **✓ 第1阶段** | **15800 kgCO₂e/t** |
| **7201300000** | **生铁（炼钢用）** | **钢铁** | **✓ 第1阶段** | **2100 kgCO₂e/t** |
| **7206900000** | **钢坯/粗钢** | **钢铁** | **✓ 第1阶段** | **1700 kgCO₂e/t** |
| **7214990000** | **优特钢棒材** | **钢铁** | **✓ 第1阶段** | **1500 kgCO₂e/t** |
| **2523290000** | **水泥熟料** | **水泥** | **✓ 第1阶段** | **900 kgCO₂e/t** |
| **2523210000** | **水泥（P·O）** | **水泥** | **✓ 第1阶段** | **650 kgCO₂e/t** |
| 2710191100 | 柴油 | 燃料 | — | 3160 kgCO₂e/t |
| 2711199000 | 天然气 | 燃料 | — | 2162 kgCO₂e/千m³ |
| **2844500000** | **灰氢（煤制氢）** | **氢能** | **✓ 第1阶段** | **9800 kgCO₂e/tH₂** |
| **2844510000** | **蓝氢（甲烷重整+CCS）** | **氢能** | **✓ 第1阶段** | **1200 kgCO₂e/tH₂** |
| **2844520000** | **绿氢（电解水）** | **氢能** | **✓ 第1阶段** | **10 kgCO₂e/tH₂**（仅电力上游） |

> CBAM 因子按欧盟年度表逐年下降：2026 年 97.5% → 2034 年 0%，EUA 参考价配置在 `NationalTariffController`（默认 87.27 €/tCO₂e，2026-11-19）。

### 五、Scope 3 分摊规则（`sc_scope3_rule` 表，7 条）

> 每条规则指定具体物料/服务类别 + 分摊方法（PHYSICAL 按重量/ECONOMIC 按金额/USER_ACTIVITY 按活动量/AVERAGE 用默认因子）+ **GHG Protocol Scope 3 Standard** 类别编号（1~15，非 ISO 14067 子类别）。贵州省电网默认排放因子 0.4989 kgCO₂e/kWh（EF-ELEC-GZ-2022，生态环境部、国家统计局公告 2024 年第 33 号）已预置。
>
> **说明**：Scope 3 已接入分摊计算（`POST /enterprise/scope3/calculate`），按物料流 + 规则默认因子估算；供应商级实测排放仍为后续深化项。

| 物料/服务类别 | 分摊方法 | GHG Protocol 类别 | 规则公式 |
|---------------|----------|------------------|----------|
| 原煤（RAW_COAL） | 物理分摊 | 类别 1（采购商品和服务）| 上游排放 × （自身用煤量 ÷ 供应链总用煤量）|
| 碳酸锂（LITHIUM_CARBONATE） | 金额分摊 | 类别 1（采购商品和服务）| 上游排放 × （自身采购额 ÷ 供应商总采购额）|
| 前驱体（PRECURSOR） | 金额分摊 | 类别 1（采购商品和服务）| 上游排放 × （前驱体采购额 ÷ 正极总采购额）|
| 运输（TRANSPORT） | 活动量分摊 | 类别 4（上游运输和配送）| 运输排放 × （自身运输 t·km ÷ 全供应链 t·km）|
| 电力（ELECTRICITY） | 平均因子 | 类别 3（燃料和能源相关活动；Scope 2 排放）| 0.4989 kgCO₂e/kWh × 外购电量（贵州电网）|
| 通用供应商（GENERAL_SUPPLIER） | 平均因子 | 类别 1（采购商品和服务）| 供应商整体平均排放强度 × 采购量 |
| 废弃物（WASTE） | 活动量分摊 | 类别 5（运营中产生的废弃物）| 处置排放 × 自身废物量比例 |

### 六、国内政策对齐

| 政策文件 | 发布方 | 本系统落地 |
|----------|--------|------------|
| 《中共中央 国务院关于完整准确全面贯彻新发展理念做好碳达峰碳中和工作的意见》| 中共中央、国务院 | 整体架构以 2030 碳达峰 / 2060 碳中和双碳目标为导向 |
| 《2030 年前碳达峰行动方案》| 国务院 | 10 个重点行业（煤炭/钢铁/化工/建材/有色/交通/建筑/电力/新能源/CCUS）全覆盖 |
| 《碳排放权交易管理办法（试行）》| 生态环境部 | `ent_carbon_account` 表建模配额 / 履约 / 交易，全国碳市场 2.0 接入占位 |
| 《温室气体自愿减排交易管理办法（试行）》| 生态环境部、市场监管总局令第31号（2023-10-19 发布，2024-01-22 市场启动；2026-09-20 修正）| `ent_vam_record` 瓦斯台账 + 甲烷排放/利用表，作为 CCER 申报雏形 |
| 《温室气体排放核算与报告要求》系列 | 国家标准化管理委员会（GB/T 32150/32151）| `emission_factor.CALC_METHOD` 字典覆盖各行业方法学，F1~F5 公式严格按通则 |
| 《交通运输部等四部门贯彻落实〈中共中央 国务院关于完整准确全面贯彻新发展理念做好碳达峰碳中和工作的意见〉的实施意见》| 交通运输部、国家铁路局、中国民航局、国家邮政局（交规划发〔2022〕56号，成文 2022-04-18）| `LogisticsController` 支持公路/铁路/水运三种方式 + 各运输方式 emission_factor |
| 《金融机构环境信息披露指南》（JR/T 0227—2021，推荐性金融行业标准）| 中国人民银行（2021-07-22）| `fin_credit_profile` 信誉分 4 维度聚合，可扩展为 E(环境)/S(社会)/G(治理) 三栏 |
| 《"十四五"节能减排综合工作方案》| 国务院 | 重点排放单位强制披露 / 节能审查纳入因子库 |

### 七、国际化规则参考（CBAM / ISO）

| 规则 | 用途 | 本系统落地 |
|------|------|------------|
| **CBAM**（碳边境调节机制，EU）| 应购证书 + 关税影响测算 | `CbamController` + `NationalTariffController` + `ref_cn_product` 产品基准库 |
| Regulation (EU) 2025/2083 | CBAM 简化修订：50t 豁免仅适用钢铁/铝/化肥/水泥（不含电力、氢）；授权申报人 2026-03-31 前申请；首次年度申报 2027-09-30；自 2027 年季度末持证比例 50% | `CbamController` 豁免判断 + `compliance_calendar` 正式期节点 |
| ISO 14067:2018 | 产品碳足迹核算 | `emission_factor` + `ent_product_footprint` + `sc_scope3_rule` |
| ISO 14064 | 组织温室气体核查 | `gov_verification` / `agency_review` 核查工作台 |
| GHG Protocol | Scope 1/2/3 标准 | F1~F5 核算引擎 + Scope 3 规则库（已接入 `/enterprise/scope3/calculate` 分摊计算） |
| IPCC 2006 / AR5 | 全球变暖潜势（GWP）| `emission_factor.GWP` 字段（CO₂=1、CH₄=28、N₂O=265）|
| CORSIA（ICAO）| 航空碳补偿与减排 | `emission_factor` 航空运输因子 |
