package com.qnct.common;

import lombok.Data;

/**
 * 统一响应体：code=0 成功；code!=0 失败（含业务异常码）
 */
@Data
public class Result<T> {

    private int code;
    private String msg;
    private T data;
    /** 分页接口的总条数；非分页接口为 null，不参与序列化 */
    private Long total;

    public static <T> Result<T> ok(T data) {
        Result<T> r = new Result<>();
        r.code = 0;
        r.msg = "ok";
        r.data = data;
        return r;
    }

    /** 分页返回：data 为当前页记录，total 为满足条件的总条数 */
    public static <T> Result<T> okPage(T data, long total) {
        Result<T> r = ok(data);
        r.total = total;
        return r;
    }

    public static <T> Result<T> ok() {
        return ok(null);
    }

    public static <T> Result<T> fail(int code, String msg) {
        Result<T> r = new Result<>();
        r.code = code;
        r.msg = msg;
        return r;
    }

    public static <T> Result<T> fail(String msg) {
        return fail(500, msg);
    }
}