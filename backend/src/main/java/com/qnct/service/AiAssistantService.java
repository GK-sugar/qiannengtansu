package com.qnct.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.qnct.security.DataScopeContext;
import com.qnct.security.LoginUser;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.InputStream;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 全站 AI 助手「小碳」：项目知识 + 角色页面目录 + 数据库实况 + 知识库检索。
 * 支持用 [[NAV:/path|标题]] 指令返回可点击的站内跳转；无大模型 Key 时走规则降级。
 */
@Slf4j
@Service
public class AiAssistantService {

    public record PageInfo(String role, String path, String title, String titleEn, String desc,
                           List<String> keywords, Boolean fullscreen) {}
    private record PageFile(List<PageInfo> pages) {}
    public record Nav(String path, String title, String titleEn) {}
    public record Reply(String text, List<Nav> nav, boolean live) {}

    private static final Pattern NAV_MARK = Pattern.compile("\\[\\[NAV:([^|\\]]+)(?:\\|([^\\]]+))?\\]\\]");
    private static final Pattern FORMULA_CODE = Pattern.compile(
            "(?<![A-Za-z0-9])F(1[0-3]|[1-9])(?![0-9])", Pattern.CASE_INSENSITIVE);
    private static final Map<String, String> ROLE_LABEL = Map.of(
            "enterprise", "企业端（重点排放企业）",
            "gov", "省厅监管端",
            "agency", "第三方核查机构端",
            "national", "国家级审批端",
            "admin", "超级管理员端");

    private static final Map<String, String> FORMULA = new LinkedHashMap<>();
    static {
        FORMULA.put("F1", "F1 碳排放基本公式：E = AD × EF × GWP，即活动数据 × 排放因子 × 全球变暖潜势。");
        FORMULA.put("F2", "F2 化石燃料燃烧（IPCC 完全氧化法）：E = FC × NCV × CC × OF × 44/12；NCV 优先采用化验单实测低位发热量。");
        FORMULA.put("F3", "F3 外购电力隐含排放：E = 用电量 × 电网因子 ÷ 1000，按省级电网因子版本核算（Scope 2）。");
        FORMULA.put("F4", "F4 运输环节排放：E = Σ(载重 × 里程) × 运输因子；公路约 0.078、铁路约 0.036、水运约 0.012 kgCO2e/t·km（Scope 3）。");
        FORMULA.put("F5", "F5 总量与碳强度：E总 = Σ范围1+2+3；I = E总 ÷ 产品产量。");
        FORMULA.put("F6", "F6 智能初审异常波动：r = |X本期 − X基准| ÷ max(X基准, ε)，默认 ±20% 判异常。");
        FORMULA.put("F7", "F7 绿色金融信誉分：S = 40×完整度 + 25×及时性 + 20×稳定性 + 15×历史合规。");
        FORMULA.put("F8", "F8 预授信额度：Q = Q基准 × k；S≥90 取 1.0、80~89 取 0.85、70~79 取 0.7、<70 取 0.5。");
        FORMULA.put("F9", "F9 打卡离场判定：Haversine 球面距离 d ≤ radius_m 判有效打卡，否则标记离场。");
        FORMULA.put("F10", "F10 哈希链防篡改：h(i) = SHA-256(salt ‖ h(i−1) ‖ SHA-256(data_i ‖ salt))，任一区块被篡改则后续校验全部失败。");
        FORMULA.put("F11", "F11 护照验真签名：token = SHA-256(passport_no + \":\" + site_salt) 取前 16 位，二维码公开验真。");
        FORMULA.put("F12", "F12 大屏热力分级：市州排放 ÷ 全省总量映射五级分色（ECharts GeoJSON + visualMap）。");
        FORMULA.put("F13", "F13 CBAM 关税影响：影响额 ≈ Q出口 × I产品 × (1 − 免费配额比例) × EUA 参考价（约 87.27 €/tCO2e）。");
    }

    private final LlmGateway llm;
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final AiContextService context;
    private volatile String knowledge;
    private volatile List<PageInfo> pages;

    public AiAssistantService(LlmGateway llm, JdbcTemplate jdbc, ObjectMapper objectMapper,
                              AiContextService context) {
        this.llm = llm;
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.context = context;
    }

    public Reply answer(LoginUser user, String message, List<Map<String, String>> history,
                        String pagePath, String locale) {
        List<PageInfo> allowed = pagesFor(user.getRoleKey());
        String db = context.snapshot(user, locale);
        String rag = rag(message);
        PageInfo current = allowed.stream().filter(p -> p.path().equals(pagePath)).findFirst().orElse(null);
        String system = systemPrompt(user, allowed, db, rag, current, pagePath, locale);
        String raw = llm.chatWithSystem(system, message, history);
        List<Nav> nav = new ArrayList<>();
        String text;
        boolean live = false;
        if (raw != null && !raw.isBlank()) {
            text = extractNav(raw, allowed, nav);
            if (nav.isEmpty() && wantsNavigate(message)) {
                Nav hit = matchNav(message, allowed);
                if (hit != null) nav.add(hit);
            }
            live = true;
        } else {
            text = fallback(message, allowed, db, current, nav, locale);
        }
        return new Reply(text, nav, live);
    }

    /* ---------------- 页面目录 ---------------- */
    private List<PageInfo> pagesFor(String roleKey) {
        List<PageInfo> all = catalog();
        List<PageInfo> list = new ArrayList<>();
        for (PageInfo p : all) {
            if ("all".equals(p.role()) || p.role().equals(roleKey)) list.add(p);
        }
        return list;
    }

    private List<PageInfo> catalog() {
        List<PageInfo> cached = pages;
        if (cached != null) return cached;
        synchronized (this) {
            if (pages == null) {
                try (InputStream in = new ClassPathResource("ai/pages.json").getInputStream()) {
                    pages = objectMapper.readValue(in, PageFile.class).pages();
                } catch (Exception e) {
                    log.warn("页面目录加载失败：{}", e.getMessage());
                    pages = List.of();
                }
            }
            return pages;
        }
    }

    private String extractNav(String raw, List<PageInfo> allowed, List<Nav> nav) {
        Matcher m = NAV_MARK.matcher(raw);
        StringBuilder text = new StringBuilder();
        while (m.find()) {
            String path = m.group(1).trim();
            PageInfo page = allowed.stream().filter(p -> p.path().equals(path)).findFirst().orElse(null);
            if (page != null && nav.stream().noneMatch(n -> n.path().equals(path))) {
                String label = m.group(2) == null || m.group(2).isBlank() ? page.title() : m.group(2).trim();
                nav.add(new Nav(path, label, page.titleEn()));
            }
            m.appendReplacement(text, "");
        }
        m.appendTail(text);
        return text.toString().replaceAll("\\n{3,}", "\n\n").trim();
    }

    private boolean wantsNavigate(String q) {
        if (q == null) return false;
        String s = q.toLowerCase(Locale.ROOT);
        String[] intents = {"打开", "进入", "跳转", "带我去", "带我到", "切换到", "去一下", "看看", "查看",
                "open ", "go to", "take me", "navigate", "show me"};
        for (String k : intents) if (s.contains(k)) return true;
        return false;
    }

    private Nav matchNav(String q, List<PageInfo> allowed) {
        if (q == null || q.isBlank()) return null;
        String s = q.toLowerCase(Locale.ROOT);
        PageInfo best = null;
        int bestScore = 0;
        for (PageInfo p : allowed) {
            int score = 0;
            String title = p.title().toLowerCase(Locale.ROOT);
            if (!title.isEmpty() && s.contains(title)) score += 20;
            for (String k : p.keywords() == null ? List.<String>of() : p.keywords()) {
                String kk = k.toLowerCase(Locale.ROOT);
                if (kk.length() >= 2 && s.contains(kk)) score += 6;
            }
            for (int i = 0; i + 2 <= title.length(); i++) {
                if (s.contains(title.substring(i, i + 2))) score += 1;
            }
            if (score > bestScore) {
                bestScore = score;
                best = p;
            }
        }
        return bestScore >= 6 && best != null ? new Nav(best.path(), best.title(), best.titleEn()) : null;
    }

    /* ---------------- 系统提示词 ---------------- */
    private String systemPrompt(LoginUser user, List<PageInfo> allowed, String db, String rag,
                                PageInfo current, String pagePath, String locale) {
        String lang = "en".equalsIgnoreCase(locale) ? "English（若用户使用英文提问，用英文回答）" : "简体中文";
        StringBuilder sb = new StringBuilder();
        sb.append("你是「黔能碳溯」平台的 AI 碳管家「小碳」，形象是绿色叶芽萌灵。你熟悉平台的全部业务与数据，帮助用户理解平台、查询数据、解释方法学并导航页面。\n");
        sb.append("当前用户：").append(user.getRealName()).append("（").append(
                ROLE_LABEL.getOrDefault(user.getRoleKey(), user.getRoleKey())).append("，机构：")
                .append(user.getOrgName() == null ? "-" : user.getOrgName()).append("）。\n");
        sb.append("当前页面：").append(current == null ? pagePath : current.title() + "（" + current.path() + "）").append("。\n");
        sb.append("回答语言：").append(lang).append("。\n");
        sb.append("回答规则：\n");
        sb.append("1. 只依据下方【项目知识】【可导航页面】【数据库实况】【知识库检索】回答；没有依据时明确说明，绝不编造数据或页面。\n");
        sb.append("2. 用户要求打开/跳转页面时，在回答末尾追加导航指令：[[NAV:/path|页面标题]]，最多 2 个，且只能从【可导航页面】选。\n");
        sb.append("3. 回答简洁分点，控制在 220 字内；引用数据时注明「来自数据库」；不输出密码、密钥或他人企业数据，不执行写操作。\n");
        sb.append("4. 用户问“你能做什么”时，直接从下方能力清单概括。\n");
        sb.append("\n【能力清单】\n");
        sb.append("- 介绍平台五端功能、业务流程、核算口径（F1~F13）与演示路线。\n");
        sb.append("- 结合数据库回答排放、预警、护照、注册审批、核查任务等实况问题。\n");
        sb.append("- 通过导航指令带用户跳转到本角色可访问的页面。\n");
        sb.append("- 基于方法学库与政策库解释核算方法与合规要求。\n");
        sb.append("\n【可导航页面】\n");
        for (PageInfo p : allowed) {
            sb.append(p.path()).append('｜').append(p.title()).append('｜').append(p.desc()).append('\n');
        }
        if (db != null && !db.isBlank()) {
            sb.append("\n【数据库实况】\n").append(db).append('\n');
        }
        if (rag != null && !rag.isBlank()) {
            sb.append("\n【知识库检索】\n").append(rag).append('\n');
        }
        String k = knowledge();
        if (!k.isBlank()) {
            sb.append("\n【项目知识】\n").append(k).append('\n');
        }
        return sb.toString();
    }

    private String knowledge() {
        String cached = knowledge;
        if (cached != null) return cached;
        synchronized (this) {
            if (knowledge == null) {
                try (InputStream in = new ClassPathResource("ai/project-knowledge.md").getInputStream()) {
                    knowledge = new String(in.readAllBytes(), StandardCharsets.UTF_8);
                } catch (Exception e) {
                    log.warn("项目知识文件加载失败：{}", e.getMessage());
                    knowledge = "";
                }
            }
            return knowledge;
        }
    }

    /* ---------------- 轻量知识库检索 ---------------- */
    private String rag(String question) {
        if (question == null || question.isBlank()) return "";
        try {
            record Scored(String line, int score) {}
            List<Scored> scored = new ArrayList<>();
            List<Map<String, Object>> methods = jdbc.queryForList(
                    "SELECT code, title, industry, summary FROM methodology_library LIMIT 200");
            for (Map<String, Object> r : methods) {
                int s = score(question, r.get("title"), r.get("industry"));
                if (s > 0) {
                    scored.add(new Scored("【" + r.get("code") + "】" + r.get("title")
                            + (r.get("industry") == null ? "" : "（适用：" + r.get("industry") + "）")
                            + "：" + brief(r.get("summary")), s));
                }
            }
            List<Map<String, Object>> policies = jdbc.queryForList(
                    "SELECT doc_no, title, category, summary FROM policy_document LIMIT 200");
            for (Map<String, Object> r : policies) {
                int s = score(question, r.get("title"), r.get("category"));
                if (s > 0) {
                    scored.add(new Scored("【政策 " + r.get("doc_no") + "】" + r.get("title")
                            + "：" + brief(r.get("summary")), s));
                }
            }
            if (scored.isEmpty()) return "";
            scored.sort(java.util.Comparator.comparingInt(Scored::score).reversed());
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < Math.min(4, scored.size()); i++) {
                sb.append(scored.get(i).line()).append('；');
            }
            return sb.toString();
        } catch (Exception e) {
            return "";
        }
    }

    private static int score(String question, Object title, Object tag) {
        if (title == null) return 0;
        String t = String.valueOf(title);
        int hit = 0;
        for (int i = 0; i + 2 <= t.length(); i++) {
            String bigram = t.substring(i, i + 2);
            if (bigram.chars().anyMatch(c -> c < 128)) continue;
            if (question.contains(bigram)) hit++;
        }
        if (tag != null && question.contains(String.valueOf(tag))) hit += 3;
        return hit;
    }

    private static String brief(Object summary) {
        if (summary == null) return "";
        String s = String.valueOf(summary);
        return s.length() > 80 ? s.substring(0, 80) + "…" : s;
    }

    /* ---------------- 无 Key / 模型失败时的规则降级 ---------------- */
    private String fallback(String message, List<PageInfo> allowed, String db,
                            PageInfo current, List<Nav> nav, String locale) {
        String q = message == null ? "" : message;
        boolean en = "en".equalsIgnoreCase(locale);
        if (containsAny(q, "你能做什么", "能干什么", "会什么", "有哪些功能", "帮助", "help", "what can you do", "capabilit")) {
            return capabilities(allowed, db, en);
        }
        if (wantsNavigate(q)) {
            Nav hit = matchNav(q, allowed);
            if (hit != null) {
                nav.add(hit);
                return (en
                        ? "Okay, I found \u201c" + pickTitle(hit, true) + "\u201d. Tap the button below to open it."
                        : "好的，已为您定位到「" + hit.title() + "」。点击下方按钮即可打开。") + dataTail(db, en);
            }
        }
        String f = formulaOf(q);
        if (f != null && !en) {
            return f + dataTail(db, false);
        }
        if (containsAny(q, "项目", "平台", "介绍", "是什么", "做什么", "about", "project", "platform")) {
            return en
                    ? "Qian-Neng Carbon Trace is Guizhou's energy carbon-footprint traceability and trusted-evidence platform. It covers enterprise data entry → lab OCR → accounting & reports → provincial review → on-site inspection → international verification → national final approval & passport issuance → public verification, plus CBAM, Scope 3, green finance, ESG and macro supervision. Five portals serve enterprises, the provincial regulator, verifiers, national approvers and super admins. Ask \u201cWhat can you do?\u201d or ask me to open a page." + dataTail(db, true)
                    : "黔能碳溯是贵州省能源碳足迹溯源与全流程可信存证平台，覆盖企业填报 → 化验识别 → 核算报告 → 省厅初审 → 现场核查 → 国际复核 → 国家终审发证 → 公开验真的闭环，并支持 CBAM、Scope 3、绿色金融、ESG 与宏观监管。"
                    + "五端分别服务企业、省厅、核查机构、国家级审批与超级管理员。您可以问我“你能做什么”，或让我打开某个页面。" + dataTail(db, false);
        }
        if (current != null && containsAny(q, "这个页面", "本页", "当前页面", "这页", "this page")) {
            return en
                    ? "You are on \u201c" + pickTitle(current, true) + "\u201d. Ask me what it does, or tell me where to go next."
                    : "当前页面是「" + current.title() + "」：" + current.desc() + "。需要我介绍相关功能或带您去其他页面吗？";
        }
        if (!db.isBlank() && containsAny(q, "排放", "数据", "预警", "护照", "注册", "任务", "统计", "多少",
                "几条", "几张", "待处理", "pending", "emission", "passport", "alert", "data")) {
            return (en ? "From the live database (within your permissions):" : "根据数据库实况（当前账号权限范围内）：")
                    + dataTail(db, en)
                    + (en ? "\nAsk me for a specific period or scope if you need more detail."
                          : "\n如需更细的明细或趋势，请告诉我具体范围或时间。");
        }
        Nav hit = matchNav(q, allowed);
        if (hit != null) {
            return en
                    ? "\u201c" + pickTitle(hit, true) + "\u201d is available for your role. Say \u201cOpen " + pickTitle(hit, true) + "\u201d and I'll take you there."
                    : "「" + hit.title() + "」：" + descOf(hit.path(), allowed) + "。如需打开，请说“打开" + hit.title() + "”。";
        }
        return capabilities(allowed, db, en);
    }

    private String capabilities(List<PageInfo> allowed, String db, boolean en) {
        StringBuilder titles = new StringBuilder();
        int n = 0;
        for (PageInfo p : allowed) {
            if (n++ >= 12) { titles.append(en ? ", ..." : "等"); break; }
            if (titles.length() > 0) titles.append(en ? ", " : "、");
            titles.append(pickTitle(p, en));
        }
        String first = allowed.isEmpty() ? (en ? "Dashboard" : "数据看板") : pickTitle(allowed.get(0), en);
        if (en) {
            return "I'm Xiaotan, the AI assistant of Qian-Neng Carbon Trace. I can:\n"
                    + "1. Introduce the platform's five portals, workflows, F1-F13 accounting methods and demo routes.\n"
                    + "2. Answer live data questions from the database (emissions, alerts, passports, registrations, inspection tasks) within your permissions.\n"
                    + "3. Navigate: say \u201cOpen Calculation & Report\u201d and I'll take you there.\n"
                    + "4. Explain methodologies and compliance requirements from the methodology & policy library.\n"
                    + "Pages available to your role: " + titles + ".\n"
                    + "Try: \u201cWhat is the latest emission?\u201d or \u201cOpen " + first + "\u201d."
                    + dataTail(db, true);
        }
        return "我是小碳，黔能碳溯的 AI 碳管家。我能做这些事：\n"
                + "1. 介绍平台五端功能、业务流程、核算口径（F1~F13）与演示路线。\n"
                + "2. 结合数据库回答排放、预警、护照、注册审批、核查任务等实况问题（随账号权限）。\n"
                + "3. 页面导航：说“打开碳排核算与报告”“去物流追踪”，我会直接带您跳转。\n"
                + "4. 基于方法学库与政策库解释核算方法与合规要求。\n"
                + "当前角色可访问：" + titles + "。\n"
                + "试试问我：“本期排放情况如何？”或“打开" + first + "”。"
                + dataTail(db, false);
    }

    private String dataTail(String db, boolean en) {
        if (db == null || db.isBlank()) {
            return "";
        }
        return en ? "\n\n[Live data] " + db : "\n\n【数据库实况】" + db;
    }

    private String pickTitle(PageInfo page, boolean en) {
        return en && page.titleEn() != null && !page.titleEn().isBlank() ? page.titleEn() : page.title();
    }

    private String pickTitle(Nav nav, boolean en) {
        return en && nav.titleEn() != null && !nav.titleEn().isBlank() ? nav.titleEn() : nav.title();
    }

    private String descOf(String path, List<PageInfo> allowed) {
        return allowed.stream().filter(p -> p.path().equals(path)).map(PageInfo::desc).findFirst().orElse("");
    }

    private String formulaOf(String q) {
        Matcher code = FORMULA_CODE.matcher(q);
        if (code.find()) {
            String hit = FORMULA.get("F" + code.group(1));
            if (hit != null) return hit;
        }
        if (containsAny(q, "范围一", "直接排放", "化石燃料")) return FORMULA.get("F2") + " " + FORMULA.get("F1");
        if (containsAny(q, "范围二", "购电", "电力排放", "电网因子")) return FORMULA.get("F3");
        if (containsAny(q, "范围三", "运输排放", "物流排放")) return FORMULA.get("F4");
        if (containsAny(q, "碳强度", "总量")) return FORMULA.get("F5");
        if (containsAny(q, "哈希", "存证", "篡改", "验链")) return FORMULA.get("F10");
        if (containsAny(q, "验真", "防伪")) return FORMULA.get("F11");
        if (containsAny(q, "cbam 关税", "碳关税", "关税影响")) return FORMULA.get("F13");
        return null;
    }

    private boolean containsAny(String src, String... keys) {
        if (src == null) return false;
        String s = src.toLowerCase(Locale.ROOT);
        for (String k : keys) {
            if (s.contains(k.toLowerCase(Locale.ROOT))) return true;
        }
        return false;
    }
}
