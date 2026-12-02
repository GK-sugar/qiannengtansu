package com.qnct.audit;

/**
 * 审计快照规则：声明一个写接口对应的资源表、主键来源和对比字段。
 * 表名/字段名全部来自代码常量，不接受用户输入，避免 SQL 注入。
 */
public record AuditSnapshotRule(
        String method,
        String pathPattern,
        String module,
        String action,
        String resourceType,
        String table,
        String selectColumns,
        IdSource idSource,
        String idName,
        String idColumn,
        String extraWhere,
        SnapshotMode mode,
        String aggregateSql
) {

    public enum IdSource {
        /** 路径变量，例如 /users/{id}/status */
        PATH,
        /** JSON 请求体字段，例如 {id: 1} */
        BODY,
        /** 查询参数 */
        QUERY
    }

    public enum SnapshotMode {
        /** 业务执行前查 before，执行后查 after */
        UPDATE,
        /** 新建类操作，before 为空，after 取请求体 */
        CREATE
    }

    public static AuditSnapshotRule update(String method, String pathPattern, String module, String action,
                                           String resourceType, String table, String columns,
                                           IdSource source, String idName, String idColumn) {
        return new AuditSnapshotRule(method, pathPattern, module, action, resourceType, table, columns,
                source, idName, idColumn, null, SnapshotMode.UPDATE, null);
    }

    public static AuditSnapshotRule aggregate(String method, String pathPattern, String module, String action,
                                              String resourceType, String sql, IdSource source, String idName) {
        return new AuditSnapshotRule(method, pathPattern, module, action, resourceType, null, null,
                source, idName, null, null, SnapshotMode.UPDATE, sql);
    }

    public static AuditSnapshotRule create(String method, String pathPattern, String module, String action,
                                           String resourceType) {
        return new AuditSnapshotRule(method, pathPattern, module, action, resourceType, null, null,
                IdSource.BODY, null, null, null, SnapshotMode.CREATE, null);
    }
}
