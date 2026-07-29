package com.nextstop.readiness;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nextstop.ai.MiniMaxResponsesClient;
import com.nextstop.common.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class OrderPrefillServiceTest {
    @Test
    void parserAcceptsJsonFenceButDropsSensitiveDetails() {
        OrderPrefillService service =
                new OrderPrefillService(null, new ObjectMapper());

        OrderPrefillService.Preview preview = service.parse("""
                ```json
                {
                  "kind":"TRANSPORT",
                  "title":"上海虹桥到杭州东",
                  "startsAt":"2026-08-01T08:30:00+08:00",
                  "endsAt":"2026-08-01T09:20:00+08:00",
                  "location":"上海虹桥站",
                  "reference":"ABC123",
                  "details":{"车次":"G7311","身份证":"310000000000000000"},
                  "confidence":0.92,
                  "warnings":[]
                }
                ```
                """);

        assertThat(preview.input().kind())
                .isEqualTo(TripReadiness.AnchorKind.TRANSPORT);
        assertThat(preview.input().details())
                .containsEntry("车次", "G7311")
                .doesNotContainKey("身份证");
        assertThat(preview.confidence()).isEqualTo(0.92);
    }

    @Test
    void issuedTicketIsScopedAndConsumedWithoutRetainingRawOrderText() {
        MiniMaxResponsesClient client = mock(MiniMaxResponsesClient.class);
        when(client.generate(anyString(), anyString(), anyMap(), anyInt()))
                .thenReturn(new MiniMaxResponsesClient.Completion(
                        "request-1",
                        "MiniMax-M3",
                        """
                        {
                          "kind":"LODGING",
                          "title":"Lake hotel",
                          "startsAt":"2026-08-01T15:00:00+08:00",
                          "endsAt":"2026-08-03T11:00:00+08:00",
                          "location":"Hangzhou",
                          "confidence":0.9,
                          "warnings":[]
                        }
                        """,
                        100,
                        80,
                        180,
                        Duration.ofMillis(20),
                        Instant.now()));
        OrderPrefillService service =
                new OrderPrefillService(client, new ObjectMapper());

        OrderPrefillService.Preview preview =
                service.prefill("ROOM:MEMBER", "private raw order");

        service.verifyTicket("ROOM:MEMBER", preview.id(), preview.proof());
        assertThatThrownBy(() -> service.verifyTicket(
                "ANOTHER:MEMBER", preview.id(), preview.proof()))
                .isInstanceOfSatisfying(ApiException.class, exception ->
                        assertThat(exception.status()).isEqualTo(HttpStatus.GONE));
        service.consumeTicket(preview.id());
        assertThatThrownBy(() -> service.verifyTicket(
                "ROOM:MEMBER", preview.id(), preview.proof()))
                .isInstanceOf(ApiException.class);
    }
}
