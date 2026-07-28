package com.nextstop.provider;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nextstop.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.allOf;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.queryParam;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class AmapRouteMatrixClientTest {
    @Test
    void parsesBatchedDrivingDistancesAndRoundsSecondsUpToMinutes() {
        ProviderRestClientFactory factory =
                new ProviderRestClientFactory(new ObjectMapper().findAndRegisterModules());
        RestClient.Builder builder = factory.builder()
                .baseUrl(AmapRouteMatrixClient.DEFAULT_BASE_URL);
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        AmapRouteMatrixClient client =
                new AmapRouteMatrixClient("test-key", builder.build());

        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        UUID destinationId = UUID.randomUUID();
        List<AmapRouteMatrixClient.RoutePoint> origins = List.of(
                point(firstId, "116.100000", "39.900000"),
                point(secondId, "116.200000", "39.800000"));
        AmapRouteMatrixClient.RoutePoint destination =
                point(destinationId, "116.300000", "39.700000");

        server.expect(requestTo(allOf(
                        containsString("/v3/distance?"),
                        containsString(
                                "origins=116.100000%2C39.900000%7C"
                                        + "116.200000%2C39.800000"),
                        containsString("destination=116.300000%2C39.700000"))))
                .andExpect(queryParam("key", "test-key"))
                .andExpect(queryParam("type", "1"))
                .andRespond(withSuccess("""
                        {
                          "status": "1",
                          "info": "OK",
                          "infocode": "10000",
                          "results": [
                            {"origin_id":"1","dest_id":"1","distance":"1200","duration":"61"},
                            {"origin_id":"2","dest_id":"1","distance":"3500","duration":"780"}
                          ]
                        }
                        """, MediaType.APPLICATION_JSON));

        List<AmapRouteMatrixClient.RouteLeg> result =
                client.drivingDistances(origins, destination);

        assertThat(result).hasSize(2);
        assertThat(result.get(0).originPlaceId()).isEqualTo(firstId);
        assertThat(result.get(0).destinationPlaceId()).isEqualTo(destinationId);
        assertThat(result.get(0).distanceMeters()).isEqualTo(1200);
        assertThat(result.get(0).durationMinutes()).isEqualTo(2);
        assertThat(result.get(1).durationMinutes()).isEqualTo(13);
        server.verify();
    }

    @Test
    void rejectsCallsWhenAmapKeyIsNotConfigured() {
        AmapRouteMatrixClient client =
                new AmapRouteMatrixClient("", RestClient.create());

        assertThat(client.configured()).isFalse();
        assertThatThrownBy(() -> client.drivingDistances(
                List.of(point(UUID.randomUUID(), "116.1", "39.9")),
                point(UUID.randomUUID(), "116.2", "39.8")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("AMAP_API_KEY");
    }

    private static AmapRouteMatrixClient.RoutePoint point(
            UUID id,
            String longitude,
            String latitude
    ) {
        return new AmapRouteMatrixClient.RoutePoint(
                id,
                new BigDecimal(longitude),
                new BigDecimal(latitude));
    }
}
