package com.nextstop.catalog;

import com.nextstop.ai.MiniMaxWebSearchClient;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Orchestrates web verification without holding a database transaction while MiniMax is called.
 */
@Service
public class PlaceVerificationService {
    static final String AUTHOR_TYPE = "AI_WEB_VERIFY";
    static final String PROVIDER = "MINIMAX_WEB_SEARCH";

    private final PlaceVerificationStore store;
    private final MiniMaxWebSearchClient webSearch;

    public PlaceVerificationService(
            PlaceVerificationStore store,
            MiniMaxWebSearchClient webSearch
    ) {
        this.store = store;
        this.webSearch = webSearch;
    }

    /**
     * Entry point for the sync-job worker.
     */
    public VerificationOutcome verify(UUID placeId) {
        PlaceVerificationContext context = store.load(placeId);

        // Deliberately outside the short transactions inside PlaceVerificationStore.
        MiniMaxWebSearchClient.SearchResult result = webSearch.search(
                buildQuery(context),
                context.trustedDomains()
        );

        NormalizedVerification normalized = normalize(result, context.trustedDomains());
        UUID revisionId = store.persist(context.placeId(), normalized);
        return new VerificationOutcome(
                revisionId,
                normalized.status(),
                normalized.citations().size(),
                normalized.verifiedAt(),
                normalized.requestId()
        );
    }

    private static String buildQuery(PlaceVerificationContext context) {
        return "请核验中国" + context.cityName() + "的“" + context.placeName()
                + "”当前可公开确认的营业时间、门票或人均消费、预约要求、"
                + "临时关闭风险与官方游玩提示。只总结能被来源支持的事实；"
                + "不确定的字段请明确写“未知”。";
    }

    static NormalizedVerification normalize(
            MiniMaxWebSearchClient.SearchResult result,
            List<String> trustedDomains
    ) {
        Set<String> allowlist = trustedDomains == null
                ? Set.of()
                : trustedDomains.stream()
                        .filter(value -> value != null && !value.isBlank())
                        .map(PlaceVerificationService::normalizeDomain)
                        .filter(value -> value != null && !value.isBlank())
                        .collect(java.util.stream.Collectors.toUnmodifiableSet());

        Map<String, NormalizedCitation> deduplicated = new LinkedHashMap<>();
        if (result.citations() != null) {
            for (MiniMaxWebSearchClient.Citation source : result.citations()) {
                if (source == null || !isHttpUrl(source.url())) continue;
                if (!allowlist.isEmpty() && !isAllowed(source.url(), allowlist)) continue;
                String url = truncate(source.url().trim(), 1000);
                deduplicated.putIfAbsent(url, new NormalizedCitation(
                        truncate(clean(source.title(), "来源"), 200),
                        url,
                        truncate(clean(source.observedAt(), null), 120)
                ));
                if (deduplicated.size() >= 12) break;
            }
        }

        String summary = truncate(clean(result.answer(), null), 4000);
        if (summary == null) {
            summary = "本次联网核验未提取到可确认的事实摘要。";
        }
        List<NormalizedCitation> citations = List.copyOf(deduplicated.values());
        boolean trusted = !allowlist.isEmpty()
                && !citations.isEmpty()
                && result.answer() != null
                && !result.answer().isBlank();
        ContentStatus status = trusted
                ? ContentStatus.PUBLISHED
                : ContentStatus.NEEDS_REVIEW;
        return new NormalizedVerification(
                summary,
                status,
                citations,
                Instant.now(),
                truncate(clean(result.requestId(), null), 200),
                trusted
        );
    }

    private static String clean(String value, String fallback) {
        if (value == null) return fallback;
        String cleaned = value
                .replaceAll("[\\p{Cntrl}&&[^\\r\\n\\t]]", " ")
                .trim();
        return cleaned.isBlank() ? fallback : cleaned;
    }

    private static String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) return value;
        return value.substring(0, maxLength);
    }

    private static String normalizeDomain(String raw) {
        try {
            String value = raw.trim().toLowerCase(Locale.ROOT);
            if (value.contains("://")) value = URI.create(value).getHost();
            if (value == null) return null;
            return value.replaceFirst("^www\\.", "").replaceAll("\\.$", "");
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }

    private static boolean isHttpUrl(String rawUrl) {
        try {
            URI uri = URI.create(rawUrl);
            String scheme = uri.getScheme();
            return uri.getHost() != null
                    && scheme != null
                    && ("http".equalsIgnoreCase(scheme) || "https".equalsIgnoreCase(scheme));
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    private static boolean isAllowed(String rawUrl, Set<String> allowlist) {
        try {
            String host = URI.create(rawUrl).getHost();
            if (host == null) return false;
            String normalized = host.toLowerCase(Locale.ROOT).replaceFirst("^www\\.", "");
            return allowlist.stream().anyMatch(
                    domain -> normalized.equals(domain) || normalized.endsWith("." + domain));
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }

    public record VerificationOutcome(
            UUID revisionId,
            ContentStatus status,
            int citationCount,
            Instant verifiedAt,
            String requestId
    ) {}
}

record PlaceVerificationContext(
        UUID placeId,
        String placeName,
        UUID cityId,
        String cityName,
        List<String> trustedDomains
) {}

record NormalizedCitation(
        String title,
        String url,
        String observedAt
) {}

record NormalizedVerification(
        String summary,
        ContentStatus status,
        List<NormalizedCitation> citations,
        Instant verifiedAt,
        String requestId,
        boolean trusted
) {}
