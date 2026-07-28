package com.nextstop.ai;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class MiniMaxWebSearchClientTest {
    private final ObjectMapper mapper = new ObjectMapper();

    @Test
    void keepsOnlyHttpCitationsFromTheAllowlist() throws Exception {
        var payload = mapper.readTree("""
                {
                  "id": "req_verify_1",
                  "content": [
                    {
                      "type": "web_search_tool_result",
                      "content": [
                        {"type":"web_search_result","title":"文旅局","url":"https://travel.example.gov.cn/place","page_age":"2026-07-27"},
                        {"type":"web_search_result","title":"广告","url":"https://evil.example/place"},
                        {"type":"web_search_result","title":"文件","url":"file:///tmp/page"}
                      ]
                    },
                    {"type":"text","text":"核验后的简短摘要"}
                  ]
                }
                """);

        var result = MiniMaxWebSearchClient.parsePayload(
                payload,
                Set.of("example.gov.cn")
        );

        assertThat(result.answer()).isEqualTo("核验后的简短摘要");
        assertThat(result.trusted()).isTrue();
        assertThat(result.contentStatus()).isEqualTo("PUBLISHED");
        assertThat(result.citations()).extracting(MiniMaxWebSearchClient.Citation::url)
                .containsExactly("https://travel.example.gov.cn/place");
    }

    @Test
    void expandedSearchAlwaysNeedsReviewAndRejectsNonHttpLinks() throws Exception {
        var payload = mapper.readTree("""
                {
                  "id": "req_verify_2",
                  "content": [{
                    "type":"text",
                    "text":"待核验摘要",
                    "citations":[
                      {"title":"普通网页","url":"https://example.com/page"},
                      {"title":"脚本","url":"javascript:alert(1)"}
                    ]
                  }]
                }
                """);

        var result = MiniMaxWebSearchClient.parsePayload(payload, Set.of());

        assertThat(result.trusted()).isFalse();
        assertThat(result.contentStatus()).isEqualTo("NEEDS_REVIEW");
        assertThat(result.citations()).hasSize(1);
    }
}
