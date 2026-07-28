package com.nextstop.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("app")
public record AppProperties(Security security) {
    public AppProperties {
        security = security == null ? new Security(false) : security;
    }

    public record Security(boolean secureCookie) {}
}
