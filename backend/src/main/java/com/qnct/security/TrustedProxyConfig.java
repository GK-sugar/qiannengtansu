package com.qnct.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/** 把 app.security.trusted-proxies 配置注入 {@link ClientIpUtils}（启动时一次）。 */
@Component
public class TrustedProxyConfig {

    public TrustedProxyConfig(@Value("${app.security.trusted-proxies:}") String trustedProxies) {
        ClientIpUtils.setTrustedProxies(trustedProxies);
    }
}
