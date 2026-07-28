package com.nextstop.admin;

import com.nextstop.ai.AiPlanner;
import com.nextstop.provider.AmapPlaceClient;
import com.nextstop.provider.QWeatherClient;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ProviderStatusService {
    private final ObjectProvider<AiPlanner> planners;
    private final AmapPlaceClient amap;
    private final QWeatherClient qweather;

    public ProviderStatusService(
            ObjectProvider<AiPlanner> planners,
            AmapPlaceClient amap,
            QWeatherClient qweather
    ) {
        this.planners = planners;
        this.amap = amap;
        this.qweather = qweather;
    }

    public List<ProviderStatusDto> all() {
        boolean aiConfigured = planners.orderedStream().anyMatch(AiPlanner::configured);
        String aiName = planners.orderedStream()
                .filter(AiPlanner::configured)
                .map(AiPlanner::provider)
                .findFirst()
                .orElse("minimax");
        return List.of(
                new ProviderStatusDto("amap", "高德地图", amap.configured(), null),
                new ProviderStatusDto("qweather", "和风天气", qweather.configured(), null),
                new ProviderStatusDto(aiName, "MiniMax AI", aiConfigured, null)
        );
    }

    public record ProviderStatusDto(
            String provider,
            String displayName,
            boolean configured,
            Boolean healthy
    ) {}
}
