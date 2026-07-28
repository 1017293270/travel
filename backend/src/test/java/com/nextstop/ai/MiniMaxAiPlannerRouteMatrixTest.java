package com.nextstop.ai;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nextstop.config.AiProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MiniMaxAiPlannerRouteMatrixTest {
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Test
    void sendsStructuredMatrixAndOverridesModelTravelMinutesWithProviderEvidence()
            throws Exception {
        MiniMaxResponsesClient client = mock(MiniMaxResponsesClient.class);
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        when(client.generate(anyString(), anyString(), anyMap()))
                .thenReturn(completion(planJson(firstId, secondId, 999)));
        MiniMaxAiPlanner planner = new MiniMaxAiPlanner(
                client,
                new AiProperties("https://api.minimaxi.com/v1/responses", "MiniMax-M3", "key"),
                mapper);

        AiPlanner.PlanDraft draft = planner.generate(
                context(firstId, secondId, List.of(
                        new AiPlanner.RouteLegContext(firstId, secondId, 4_200, 17))));

        AiPlanner.ItemDraft first = draft.days().get(0).items().get(0);
        AiPlanner.ItemDraft second = draft.days().get(0).items().get(1);
        assertThat(first.travelMinutes()).isNull();
        assertThat(second.travelMinutes()).isEqualTo(17);
        assertThat(second.transportMode()).isEqualTo("自驾");
        assertThat(second.risks())
                .doesNotContain("该段缺少路线矩阵证据，交通时间已留空");

        ArgumentCaptor<String> input = ArgumentCaptor.forClass(String.class);
        verify(client).generate(anyString(), input.capture(), anyMap());
        JsonNode sent = mapper.readTree(input.getValue());
        assertThat(sent.path("routeMatrix").path("legs").get(0)
                .path("durationMinutes").asInt()).isEqualTo(17);
        assertThat(sent.path("explicitConstraint").asText())
                .contains("后端会覆盖模型返回值");
    }

    @Test
    void clearsInventedTravelMinutesWhenDirectionalLegIsMissing() {
        MiniMaxResponsesClient client = mock(MiniMaxResponsesClient.class);
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        when(client.generate(anyString(), anyString(), anyMap()))
                .thenReturn(completion(planJson(firstId, secondId, 45)));
        MiniMaxAiPlanner planner = new MiniMaxAiPlanner(
                client,
                new AiProperties("https://api.minimaxi.com/v1/responses", "MiniMax-M3", "key"),
                mapper);

        AiPlanner.PlanDraft draft =
                planner.generate(context(firstId, secondId, List.of()));

        AiPlanner.ItemDraft second = draft.days().get(0).items().get(1);
        assertThat(second.travelMinutes()).isNull();
        assertThat(second.transportMode()).isEqualTo("待规划");
        assertThat(second.risks())
                .contains("该段缺少路线矩阵证据，交通时间已留空");
    }

    private static AiPlanner.PlanContext context(
            UUID firstId,
            UUID secondId,
            List<AiPlanner.RouteLegContext> legs
    ) {
        LocalDate date = LocalDate.of(2026, 8, 1);
        return new AiPlanner.PlanContext(
                "ROOM01",
                UUID.randomUUID(),
                "杭州",
                date,
                date,
                1_000,
                List.of(new AiPlanner.MemberContext("上海", "BALANCED", List.of("人文"))),
                List.of(
                        place(firstId, "西湖", "120.151", "30.251"),
                        place(secondId, "灵隐寺", "120.102", "30.240")),
                null,
                new AiPlanner.RouteMatrixContext(
                        true,
                        legs.isEmpty() ? "部分地点缺少可用路线" : "已获取高德自驾路线矩阵",
                        "自驾",
                        legs,
                        OffsetDateTime.parse("2026-07-28T08:00:00Z"),
                        "https://restapi.amap.com/v3/distance"),
                null,
                null);
    }

    private static AiPlanner.PlaceFact place(
            UUID id,
            String name,
            String longitude,
            String latitude
    ) {
        return new AiPlanner.PlaceFact(
                id,
                name,
                "ATTRACTION",
                "杭州市",
                "08:00-18:00",
                BigDecimal.ZERO,
                "高德地图",
                "https://www.amap.com/place/" + id,
                new BigDecimal(longitude),
                new BigDecimal(latitude));
    }

    private static MiniMaxResponsesClient.Completion completion(String text) {
        return new MiniMaxResponsesClient.Completion(
                "request-1",
                "MiniMax-M3",
                text,
                100,
                200,
                300,
                Duration.ofSeconds(1),
                Instant.parse("2026-07-28T08:00:00Z"));
    }

    private static String planJson(
            UUID firstId,
            UUID secondId,
            int inventedMinutes
    ) {
        return """
                {
                  "summary": "杭州一日行程",
                  "assumptions": [],
                  "risks": [],
                  "days": [{
                    "dayNumber": 1,
                    "date": "2026-08-01",
                    "theme": "湖寺之间",
                    "estimatedCost": 20,
                    "rainyDayAlternative": null,
                    "items": [
                      {
                        "placeId": "%s",
                        "startTime": "09:00",
                        "endTime": "10:00",
                        "suggestedDurationMinutes": 60,
                        "transportMode": "公共交通",
                        "travelMinutes": 888,
                        "estimatedCost": 0,
                        "reason": "先游西湖",
                        "citations": [],
                        "risks": []
                      },
                      {
                        "placeId": "%s",
                        "startTime": "10:30",
                        "endTime": "11:30",
                        "suggestedDurationMinutes": 60,
                        "transportMode": "公共交通",
                        "travelMinutes": %d,
                        "estimatedCost": 20,
                        "reason": "参观寺院",
                        "citations": [],
                        "risks": []
                      }
                    ]
                  }]
                }
                """.formatted(firstId, secondId, inventedMinutes);
    }
}
