package com.nextstop.catalog;

import java.time.Instant;
import java.util.List;

public record LatestVerificationDto(
        String summary,
        ContentStatus status,
        List<CitationDto> citations,
        Instant verifiedAt,
        String requestId
) {
    public record CitationDto(
            String title,
            String url,
            String observedAt
    ) {}
}
