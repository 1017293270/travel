package com.nextstop.match;

import com.nextstop.vote.VotePreference;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MatchScorerTest {
    private final MatchScorer scorer = new MatchScorer();

    @Test
    void sharedWantRanksAboveOneSidedCandidateAndRejectedCityIsRemoved() {
        UUID shared = UUID.randomUUID();
        UUID oneSided = UUID.randomUUID();
        UUID rejected = UUID.randomUUID();

        List<MatchScorer.Score> result = scorer.rank(List.of(
                new MatchScorer.Candidate(
                        oneSided, "成都", VotePreference.WANT, null, 1, true,
                        MatchScorer.SeasonAffinity.MATCH, "秋季"),
                new MatchScorer.Candidate(
                        rejected, "厦门", VotePreference.WANT, VotePreference.NO, 4, true,
                        MatchScorer.SeasonAffinity.MATCH, "秋季"),
                new MatchScorer.Candidate(
                        shared, "杭州", VotePreference.WANT, VotePreference.MAYBE, 1, true,
                        MatchScorer.SeasonAffinity.UNKNOWN, "秋季")
        ));

        assertThat(result).extracting(MatchScorer.Score::cityId)
                .containsExactly(shared, oneSided)
                .doesNotContain(rejected);
        assertThat(result.get(0).sharedChoice()).isTrue();
    }

    @Test
    void citySpecificSeasonEvidenceBreaksAnOtherwiseEqualTie() {
        UUID seasonal = UUID.randomUUID();
        UUID offSeason = UUID.randomUUID();

        List<MatchScorer.Score> result = scorer.rank(List.of(
                new MatchScorer.Candidate(
                        offSeason, "甲城", VotePreference.WANT, VotePreference.MAYBE, 2, true,
                        MatchScorer.SeasonAffinity.MISMATCH, "冬季"),
                new MatchScorer.Candidate(
                        seasonal, "乙城", VotePreference.WANT, VotePreference.MAYBE, 2, true,
                        MatchScorer.SeasonAffinity.MATCH, "冬季")
        ));

        assertThat(result).extracting(MatchScorer.Score::cityId)
                .containsExactly(seasonal, offSeason);
        assertThat(result.get(0).score() - result.get(1).score()).isEqualTo(8);
        assertThat(result.get(0).evidence()).anyMatch(item -> item.contains("推荐季节匹配"));
    }
}
