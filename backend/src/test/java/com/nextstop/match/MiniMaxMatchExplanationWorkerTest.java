package com.nextstop.match;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MiniMaxMatchExplanationWorkerTest {
    @Test
    void enrichmentCannotChangeRankingScoresOrUnknownCities() {
        UUID first = UUID.randomUUID();
        UUID second = UUID.randomUUID();
        MatchScorer.Score firstScore =
                new MatchScorer.Score(first, "杭州", 46, true, "原解释", List.of("证据一"));
        MatchScorer.Score secondScore =
                new MatchScorer.Score(second, "成都", 15, false, "原解释二", List.of("证据二"));

        List<MatchScorer.Score> result = MiniMaxMatchExplanationWorker.enrich(
                List.of(firstScore, secondScore),
                new MiniMaxMatchExplanationWorker.ExplanationPayload(List.of(
                        new MiniMaxMatchExplanationWorker.ExplanationItem(first, "新的自然语言解释"),
                        new MiniMaxMatchExplanationWorker.ExplanationItem(
                                UUID.randomUUID(), "未知城市不能插入")
                )));

        assertThat(result).extracting(MatchScorer.Score::cityId)
                .containsExactly(first, second);
        assertThat(result).extracting(MatchScorer.Score::score)
                .containsExactly(46, 15);
        assertThat(result.get(0).explanation()).isEqualTo("新的自然语言解释");
        assertThat(result.get(1).explanation()).isEqualTo("原解释二");
    }
}
