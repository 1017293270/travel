package com.nextstop.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("ai.minimax")
public record AiProperties(String baseUrl, String model, String apiKey) {
    public AiProperties {
        baseUrl = baseUrl == null || baseUrl.isBlank()
                ? "https://api.minimaxi.com/v1/responses" : baseUrl;
        model = model == null || model.isBlank() ? "MiniMax-M3" : model;
    }

    public boolean configured() {
        return apiKey != null && !apiKey.isBlank();
    }
}
