package com.qnct.security;

/**
 * 当前请求的数据范围上下文（ThreadLocal）。
 * 拦截器在每次请求时从 SecurityContext 提取 LoginUser 并填充；
 * Controller / Service 层通过本类获取当前登录人的数据权限范围，
 * 用于在查询条件中强制追加 org_id / city 过滤。
 *
 * scope 语义：
 *   ALL    — 超级管理员，无数据范围限制
 *   REGION — 省级监管，限本市/州及下级（按 org.parent_id 或 city 字段过滤）
 *   ORG    — 企业账号，仅本机构数据
 *   SELF   — 个人账号，仅本人记录（如核查员的打卡记录）
 */
public final class DataScopeContext {

    public enum Scope { ALL, REGION, ORG, SELF }

    private static final ThreadLocal<Holder> TL = new ThreadLocal<>();

    private DataScopeContext() {}

    public static void set(Scope scope, Long orgId, Long userId, String roleKey) {
        set(scope, orgId, userId, roleKey, null);
    }

    public static void set(Scope scope, Long orgId, Long userId, String roleKey, String city) {
        TL.set(new Holder(scope, orgId, userId, roleKey, city));
    }

    public static Holder get() {
        Holder h = TL.get();
        if (h == null) {
            // 未登录或公开接口 → 默认最严格 SELF，业务层按需处理
            return new Holder(Scope.SELF, null, null, null, null);
        }
        return h;
    }

    public static void clear() {
        TL.remove();
    }

    /** 快捷：当前是否为超级管理员（scope=ALL 或 roleKey=admin） */
    public static boolean isAdmin() {
        Holder h = TL.get();
        return h != null && (h.scope == Scope.ALL || "admin".equals(h.roleKey));
    }

    /** 快捷：当前是否仅本机构可见 */
    public static boolean isOrgScope() {
        Holder h = TL.get();
        return h != null && h.scope == Scope.ORG;
    }

    /** REGION 账号按其机构所在城市过滤；其他范围返回 null（不过滤或由调用方另行处理）。 */
    public static String regionCity() {
        Holder h = TL.get();
        if (h == null || h.scope != Scope.REGION || h.city == null || h.city.isBlank()) {
            return null;
        }
        return h.city;
    }

    /** SELF 账号应只看到本人记录 */
    public static boolean isSelfScope() {
        Holder h = TL.get();
        return h != null && h.scope == Scope.SELF;
    }

    public record Holder(Scope scope, Long orgId, Long userId, String roleKey, String city) {
        public boolean hasOrg() { return orgId != null; }
        public boolean hasUser() { return userId != null; }
        public boolean hasCity() { return city != null && !city.isBlank(); }
    }
}
