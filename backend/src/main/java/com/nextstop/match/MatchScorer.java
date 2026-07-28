package com.nextstop.match;

import com.nextstop.vote.VotePreference;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Component
public class MatchScorer {
    public List<Score> rank(List<Candidate> candidates) {
        List<Score> scores = new ArrayList<>();
        for (Candidate candidate : candidates) {
            if (candidate.first() == VotePreference.NO
                    || candidate.second() == VotePreference.NO) {
                continue;
            }
            int first = weight(candidate.first());
            int second = weight(candidate.second());
            if (first == 0 && second == 0) continue;

            boolean shared = first > 0 && second > 0;
            int seasonScore = seasonScore(candidate.seasonAffinity());
            int score = first + second
                    + (shared ? 25 : 0)
                    + seasonScore;
            String reason = shared
                    ? "双方都愿意前往，优先保留共同选择"
                    : "来自双方候选并集，另一方没有明确否决";
            if (candidate.seasonAffinity() == SeasonAffinity.MATCH) {
                reason += "；出发季节也适合这座城市";
            }

            List<String> evidence = new ArrayList<>();
            evidence.add("意愿分 " + (first + second));
            evidence.add("共同候选奖励 " + (shared ? 25 : 0));
            evidence.add(seasonEvidence(candidate, seasonScore));
            if (candidate.sharedInterestCount() > 0) {
                evidence.add("双方共有 " + candidate.sharedInterestCount() + " 项旅行兴趣（共同背景，不重复加分）");
            }
            if (candidate.samePace()) {
                evidence.add("双方旅行节奏一致（共同背景，不重复加分）");
            }
            scores.add(new Score(
                    candidate.cityId(),
                    candidate.cityName(),
                    score,
                    shared,
                    reason,
                    List.copyOf(evidence)
            ));
        }
        return scores.stream()
                .sorted(Comparator.comparingInt(Score::score).reversed()
                        .thenComparing(Score::cityName))
                .toList();
    }

    private static int weight(VotePreference preference) {
        if (preference == null) return 0;
        return switch (preference) {
            case WANT -> 10;
            case MAYBE -> 5;
            case NO -> -100;
        };
    }

    private static int seasonScore(SeasonAffinity affinity) {
        if (affinity == null) return 0;
        return switch (affinity) {
            case MATCH -> 6;
            case UNKNOWN -> 0;
            case MISMATCH -> -2;
        };
    }

    private static String seasonEvidence(Candidate candidate, int seasonScore) {
        String season = candidate.travelSeason() == null ? "出发季节" : candidate.travelSeason();
        return switch (candidate.seasonAffinity() == null
                ? SeasonAffinity.UNKNOWN
                : candidate.seasonAffinity()) {
            case MATCH -> season + "与城市推荐季节匹配 +" + seasonScore;
            case MISMATCH -> season + "未命中城市推荐季节 " + seasonScore;
            case UNKNOWN -> "城市季节资料不足，未计分";
        };
    }

    public enum SeasonAffinity {
        MATCH,
        MISMATCH,
        UNKNOWN
    }

    public record Candidate(
            UUID cityId,
            String cityName,
            VotePreference first,
            VotePreference second,
            int sharedInterestCount,
            boolean samePace,
            SeasonAffinity seasonAffinity,
            String travelSeason
    ) {}

    public record Score(
            UUID cityId,
            String cityName,
            int score,
            boolean sharedChoice,
            String explanation,
            List<String> evidence
    ) {}
}
