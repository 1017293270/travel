package com.nextstop.catalog;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class PlaceVerificationReadService {
    private final PlaceContentRevisionRepository revisions;
    private final ObjectMapper mapper;

    public PlaceVerificationReadService(
            PlaceContentRevisionRepository revisions,
            ObjectMapper mapper
    ) {
        this.revisions = revisions;
        this.mapper = mapper;
    }

    public Map<UUID, LatestVerificationDto> latestFor(List<UUID> placeIds) {
        if (placeIds == null || placeIds.isEmpty()) return Map.of();
        Map<UUID, LatestVerificationDto> result = new LinkedHashMap<>();
        for (PlaceContentRevision revision :
                revisions.findLatestForPlaces(
                        placeIds,
                        PlaceVerificationService.AUTHOR_TYPE
                )) {
            result.putIfAbsent(revision.getPlaceId(), toDto(revision));
        }
        return Map.copyOf(result);
    }

    public Optional<LatestVerificationDto> latestFor(UUID placeId) {
        return revisions
                .findFirstByPlaceIdAndAuthorTypeOrderByCreatedAtDesc(
                        placeId,
                        PlaceVerificationService.AUTHOR_TYPE
                )
                .map(this::toDto);
    }

    LatestVerificationDto toDto(PlaceContentRevision revision) {
        String summary = null;
        String requestId = null;
        try {
            JsonNode content = mapper.readTree(revision.getContentJson());
            summary = optionalText(content.path("summary"));
            requestId = optionalText(content.path("requestId"));
        } catch (Exception ignored) {
            // A malformed historical revision must not break the catalog hot path.
        }

        List<LatestVerificationDto.CitationDto> citations;
        try {
            JsonNode refs = mapper.readTree(revision.getSourceRefsJson());
            if (!refs.isArray()) {
                citations = List.of();
            } else {
                java.util.ArrayList<LatestVerificationDto.CitationDto> safe =
                        new java.util.ArrayList<>();
                for (JsonNode ref : refs) {
                    String url = optionalText(ref.path("url"));
                    if (!isHttpUrl(url)) continue;
                    safe.add(new LatestVerificationDto.CitationDto(
                            defaultText(optionalText(ref.path("title")), "来源"),
                            url,
                            optionalText(ref.path("observedAt"))
                    ));
                    if (safe.size() >= 12) break;
                }
                citations = List.copyOf(safe);
            }
        } catch (Exception ignored) {
            citations = List.of();
        }

        return new LatestVerificationDto(
                summary,
                revision.getStatus(),
                citations,
                revision.getCreatedAt(),
                requestId
        );
    }

    private static String optionalText(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) return null;
        String value = node.asText(null);
        return value == null || value.isBlank() ? null : value;
    }

    private static String defaultText(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static boolean isHttpUrl(String rawUrl) {
        if (rawUrl == null) return false;
        try {
            URI uri = URI.create(rawUrl);
            return uri.getHost() != null
                    && uri.getScheme() != null
                    && ("http".equalsIgnoreCase(uri.getScheme())
                        || "https".equalsIgnoreCase(uri.getScheme()));
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
