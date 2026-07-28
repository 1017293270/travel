package com.nextstop.provider;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ProviderRestClientFactoryTest {
    @Test
    void readsProviderPayloadIntoJackson2JsonNode() {
        ProviderRestClientFactory factory =
                new ProviderRestClientFactory(new ObjectMapper().findAndRegisterModules());
        RestClient.Builder builder = factory.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        RestClient client = builder.build();
        server.expect(requestTo("https://provider.example/facts"))
                .andRespond(withSuccess(
                        "{\"status\":\"ok\",\"items\":[{\"id\":\"p1\"}]}",
                        MediaType.APPLICATION_JSON));

        JsonNode payload = client.get()
                .uri("https://provider.example/facts")
                .retrieve()
                .body(JsonNode.class);

        assertThat(payload).isNotNull();
        assertThat(payload.path("status").asText()).isEqualTo("ok");
        assertThat(payload.path("items").get(0).path("id").asText()).isEqualTo("p1");
        server.verify();
    }
}
