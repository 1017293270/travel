package com.nextstop.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Creates provider clients that consistently use the application's Jackson 2
 * compatibility mapper. Spring Boot 4 uses Jackson 3 for MVC, while these
 * provider adapters deliberately use Jackson 2 {@code JsonNode}.
 */
@Component
public class ProviderRestClientFactory {
    private final ObjectMapper mapper;

    public ProviderRestClientFactory(ObjectMapper mapper) {
        this.mapper = mapper;
    }

    public RestClient.Builder builder() {
        return RestClient.builder()
                .messageConverters(converters ->
                        converters.add(0, new MappingJackson2HttpMessageConverter(mapper)));
    }

    public RestClient create(ClientHttpRequestFactory requestFactory) {
        return builder().requestFactory(requestFactory).build();
    }
}
