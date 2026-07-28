package com.nextstop.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.nextstop.common.ApiException;
import com.nextstop.config.AiProperties;
import com.nextstop.provider.ProviderRestClientFactory;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.ratelimiter.annotation.RateLimiter;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Small provider adapter for MiniMax's OpenAI-compatible Responses API.
 *
 * <p>The adapter deliberately accepts text context only. Domain services decide what facts may be
 * exposed, and validate the returned JSON before it is persisted.</p>
 */
@Component
public class MiniMaxResponsesClient {
    private static final int DEFAULT_MAX_OUTPUT_TOKENS = 8_192;

    private final AiProperties properties;
    private final RestClient client;

    public MiniMaxResponsesClient(
            AiProperties properties,
            ProviderRestClientFactory clients
    ) {
        this.properties = properties;
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(Duration.ofSeconds(5));
        requestFactory.setReadTimeout(Duration.ofSeconds(90));
        this.client = clients.create(requestFactory);
    }

    public boolean configured() {
        return properties.configured();
    }

    @CircuitBreaker(name = "minimax")
    @RateLimiter(name = "minimax")
    @Bulkhead(name = "minimax")
    public Completion generate(String instructions, String input, Map<String, String> metadata) {
        return generate(instructions, input, metadata, DEFAULT_MAX_OUTPUT_TOKENS);
    }

    public Completion generate(
            String instructions,
            String input,
            Map<String, String> metadata,
            int maxOutputTokens
    ) {
        requireConfigured();
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("MiniMax input must not be blank");
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", properties.model());
        body.put("input", input);
        if (instructions != null && !instructions.isBlank()) {
            body.put("instructions", instructions);
        }
        body.put("max_output_tokens", Math.max(256, Math.min(maxOutputTokens, 32_768)));
        body.put("temperature", 1.0);
        body.put("reasoning", Map.of("effort", "medium"));
        if (metadata != null && !metadata.isEmpty()) {
            body.put("metadata", metadata);
        }

        long started = System.nanoTime();
        try {
            ResponseEntity<JsonNode> response = client.post()
                    .uri(responsesEndpoint(properties.baseUrl()))
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                    .header(HttpHeaders.CONTENT_TYPE, "application/json")
                    .body(body)
                    .retrieve()
                    .toEntity(JsonNode.class);
            JsonNode payload = response.getBody();
            if (payload == null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 返回了空响应");
            }

            String status = payload.path("status").asText("completed");
            if (!"completed".equals(status)) {
                String reason = payload.path("error").path("message").asText();
                if (reason.isBlank()) {
                    reason = payload.path("incomplete_details").path("reason").asText("unknown");
                }
                throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 未完成生成：" + reason);
            }

            String outputText = payload.path("output_text").asText();
            if (outputText.isBlank()) {
                outputText = extractOutputText(payload.path("output"));
            }
            if (outputText.isBlank()) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 响应中没有可用文本");
            }

            JsonNode usage = payload.path("usage");
            String requestId = firstNonBlank(
                    payload.path("id").asText(),
                    response.getHeaders().getFirst("trace_id"),
                    response.getHeaders().getFirst("x-request-id")
            );
            return new Completion(
                    requestId,
                    payload.path("model").asText(properties.model()),
                    outputText,
                    usage.path("input_tokens").asInt(0),
                    usage.path("output_tokens").asInt(0),
                    usage.path("total_tokens").asInt(0),
                    Duration.ofNanos(System.nanoTime() - started),
                    Instant.now()
            );
        } catch (RestClientResponseException exception) {
            throw providerFailure(exception);
        } catch (ResourceAccessException exception) {
            throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "MiniMax 连接超时，请稍后重试");
        }
    }

    private void requireConfigured() {
        if (!configured()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "MiniMax 未配置，请在服务端设置 MINIMAX_API_KEY"
            );
        }
    }

    private static String responsesEndpoint(String configuredBaseUrl) {
        String base = configuredBaseUrl == null ? "" : configuredBaseUrl.trim();
        if (base.isBlank()) {
            return "https://api.minimaxi.com/v1/responses";
        }
        base = base.replaceAll("/+$", "");
        if (base.endsWith("/responses")) {
            return base;
        }
        return base + "/responses";
    }

    private static String extractOutputText(JsonNode output) {
        StringBuilder result = new StringBuilder();
        if (!output.isArray()) {
            return "";
        }
        for (JsonNode item : output) {
            if (!"message".equals(item.path("type").asText())) {
                continue;
            }
            for (JsonNode content : item.path("content")) {
                if ("output_text".equals(content.path("type").asText())) {
                    if (!result.isEmpty()) {
                        result.append('\n');
                    }
                    result.append(content.path("text").asText());
                }
            }
        }
        return result.toString().trim();
    }

    private static ApiException providerFailure(RestClientResponseException exception) {
        int status = exception.getStatusCode().value();
        if (status == 429) {
            return new ApiException(HttpStatus.TOO_MANY_REQUESTS, "MiniMax 请求过于频繁，请稍后再试");
        }
        if (status == 401 || status == 403) {
            return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "MiniMax 凭据无效或没有访问权限");
        }
        if (status >= 500) {
            return new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 服务暂时不可用");
        }
        return new ApiException(HttpStatus.BAD_GATEWAY, "MiniMax 拒绝了本次生成请求");
    }

    private static String firstNonBlank(String... values) {
        for (String value : values) {
            if (value != null && !value.isBlank()) {
                return value;
            }
        }
        return null;
    }

    public record Completion(
            String requestId,
            String model,
            String text,
            int inputTokens,
            int outputTokens,
            int totalTokens,
            Duration duration,
            Instant completedAt
    ) {}
}
