package com.nextstop.catalog;

import com.nextstop.ai.MiniMaxWebSearchClient;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PlaceVerificationServiceTest {
    @Test
    void trustedStatusRequiresAnAllowlistedCitation() {
        var result = new MiniMaxWebSearchClient.SearchResult(
                "官方已确认预约要求。",
                List.of(
                        new MiniMaxWebSearchClient.Citation(
                                "景区官网",
                                "https://tickets.scenic.gov.cn/notice",
                                "2026-07-27"
                        ),
                        new MiniMaxWebSearchClient.Citation(
                                "非可信来源",
                                "https://example.com/notice",
                                null
                        )
                ),
                true,
                "PUBLISHED",
                "req-1"
        );

        NormalizedVerification normalized = PlaceVerificationService.normalize(
                result,
                List.of("scenic.gov.cn")
        );

        assertThat(normalized.status()).isEqualTo(ContentStatus.PUBLISHED);
        assertThat(normalized.citations()).extracting(NormalizedCitation::url)
                .containsExactly("https://tickets.scenic.gov.cn/notice");
    }

    @Test
    void noTrustedDomainCannotBePublished() {
        var result = new MiniMaxWebSearchClient.SearchResult(
                "来自普通搜索的摘要。",
                List.of(new MiniMaxWebSearchClient.Citation(
                        "网页",
                        "https://example.com/page",
                        null
                )),
                false,
                "NEEDS_REVIEW",
                "req-2"
        );

        NormalizedVerification normalized =
                PlaceVerificationService.normalize(result, List.of());

        assertThat(normalized.status()).isEqualTo(ContentStatus.NEEDS_REVIEW);
        assertThat(normalized.citations()).hasSize(1);
    }
}
