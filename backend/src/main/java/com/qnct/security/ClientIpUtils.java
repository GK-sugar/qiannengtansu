package com.qnct.security;

import jakarta.servlet.http.HttpServletRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * 客户端 IP 解析：只有直连对端是受控代理（本机 / 内网 / 配置前缀）时才采用转发头，
 * 否则一律使用 TCP 层的 getRemoteAddr，避免伪造 X-Forwarded-For 绕过限流与污染审计。
 *
 * 部署侧要求：Nginx 必须用 $remote_addr 覆盖 X-Forwarded-For（不能 $proxy_add_x_forwarded_for）。
 */
public final class ClientIpUtils {

    private static final Pattern IP_LIKE = Pattern.compile("^[0-9a-fA-F:.]{7,45}$");
    private static volatile List<String> extraTrustedPrefixes = List.of();

    private ClientIpUtils() {}

    /** 额外受控代理地址前缀，逗号分隔，如 "203.0.113." */
    public static void setTrustedProxies(String csv) {
        List<String> list = new ArrayList<>();
        if (csv != null) {
            for (String part : csv.split(",")) {
                String p = part.trim();
                if (!p.isEmpty()) {
                    list.add(p);
                }
            }
        }
        extraTrustedPrefixes = List.copyOf(list);
    }

    public static String resolve(HttpServletRequest request) {
        String remote = request.getRemoteAddr();
        if (remote == null || remote.isBlank()) {
            return "unknown";
        }
        if (!isTrustedProxy(remote)) {
            return remote;
        }
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            String first = forwarded.split(",")[0].trim();
            if (IP_LIKE.matcher(first).matches()) {
                return first;
            }
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && IP_LIKE.matcher(realIp.trim()).matches()) {
            return realIp.trim();
        }
        return remote;
    }

    private static boolean isTrustedProxy(String remote) {
        // 默认只信任容器网络（Docker bridge 172.16/12）；同机反代等其他受控代理通过
        // app.security.trusted-proxies 显式声明，避免本机/内网直连时仍可伪造 XFF
        if (remote.startsWith("172.")) {
            try {
                int second = Integer.parseInt(remote.split("\\.")[1]);
                if (second >= 16 && second <= 31) {
                    return true;
                }
            } catch (Exception ignored) {
                return false;
            }
        }
        for (String prefix : extraTrustedPrefixes) {
            if (remote.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }
}
