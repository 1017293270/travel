package com.nextstop.config;

import com.fasterxml.jackson.databind.MapperFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class JacksonCompatibilityConfig {
    /**
     * Spring Boot 4 uses Jackson 3 for HTTP serialization. A few provider
     * adapters intentionally use Jackson 2-compatible nodes, so expose a
     * dedicated mapper for those boundaries and persisted JSON payloads.
     */
    @Bean
    ObjectMapper jackson2ObjectMapper() {
        return new ObjectMapper()
                .findAndRegisterModules()
                .enable(MapperFeature.ACCEPT_CASE_INSENSITIVE_ENUMS);
    }
}
