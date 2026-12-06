package com.qnct.common;

/**
 * 列表分页参数：page 从 1 开始，size 限制在 1~100，默认 20。
 * 接口在未传 page/size 时保持旧的固定 LIMIT 行为，避免破坏既有客户端。
 */
public record PageQuery(int page, int size) {

    public static PageQuery of(Integer page, Integer size) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null ? 20 : Math.min(100, Math.max(1, size));
        return new PageQuery(p, s);
    }

    public static boolean requested(Integer page, Integer size) {
        return page != null || size != null;
    }

    public int offset() {
        return (page - 1) * size;
    }
}
