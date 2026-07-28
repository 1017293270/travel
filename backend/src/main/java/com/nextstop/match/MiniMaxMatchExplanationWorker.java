package com.nextstop.match;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nextstop.ai.MiniMaxResponsesClient;
import com.nextstop.common.Hashing;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Adds optional MiniMax prose after deterministic matching has committed.
 * Ranking, scores and evidence remain exclusively controlled by Java.
 */
@Component
public class MiniMaxMatchExplanationWorker {
    private static final Logger log =
            LoggerFactory.getLogger(MiniMaxMatchExplanationWorker.class);
    private static final TypeReference<List<MatchScorer.Score>> SCORE_TYPE =
            new TypeReference<>() {};
    private static final String INSTRUCTIONS = """
            你只负责把双人旅行匹配证据写成自然、克制的中文解释。
            绝不能改变城市 ID、名次、分数或证据，也不能添加输入中没有的事实。
            只输出合法 JSON：
            {"explanations":[{"cityId":"uuid","explanation":"不超过80字"}]}
            """;

    private final MatchResultRepository matches;
    private final MiniMaxResponsesClient client;
    private final ObjectMapper mapper;
    private final TransactionTemplate transactions;

    public MiniMaxMatchExplanationWorker(
            MatchResultRepository matches,
            MiniMaxResponsesClient client,
            ObjectMapper mapper,
            TransactionTemplate transactions
    ) {
        this.matches = matches;
        this.client = client;
        this.mapper = mapper;
        this.transactions = transactions;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void explain(MatchCreatedEvent event) {
        if (!client.configured()) return;
        try {
            String originalJson = transactions.execute(status ->
                    matches.findById(event.matchId())
                            .map(MatchResult::getRankedJson)
                            .orElse(null));
            if (originalJson == null) return;
            List<MatchScorer.Score> original = mapper.readValue(originalJson, SCORE_TYPE);
            if (original.isEmpty()) return;

            MiniMaxResponsesClient.Completion completion = client.generate(
                    INSTRUCTIONS,
                    mapper.writeValueAsString(Map.of("rankedResults", original)),
                    Map.of(
                            "task", "match_explanation",
                            "match_hash",
                            Hashing.sha256(event.matchId().toString()).substring(0, 16))
            );
            ExplanationPayload payload = mapper.readValue(
                    extractJson(completion.text()),
                    ExplanationPayload.class);
            List<MatchScorer.Score> enriched = enrich(original, payload);
            String enrichedJson = mapper.writeValueAsString(enriched);
            transactions.executeWithoutResult(status ->
                    matches.findById(event.matchId())
                            .ifPresent(result -> result.updateRankedJson(enrichedJson)));
        } catch (RuntimeException | JsonProcessingException exception) {
            // Matching is already complete. AI explanation failure must never
            // delay reveal or replace deterministic evidence.
            log.warn("Optional MiniMax match explanation failed for match {}",
                    event.matchId());
        }
    }

    static List<MatchScorer.Score> enrich(
            List<MatchScorer.Score> original,
            ExplanationPayload payload
    ) {
        Map<UUID, String> explanations = new HashMap<>();
        if (payload != null && payload.explanations() != null) {
            for (ExplanationItem item : payload.explanations()) {
                if (item == null
                        || item.cityId() == null
                        || item.explanation() == null
                        || item.explanation().isBlank()) {
                    continue;
                }
                String explanation = item.explanation().trim();
                explanations.putIfAbsent(
                        item.cityId(),
                        explanation.substring(0, Math.min(explanation.length(), 160)));
            }
        }
        List<MatchScorer.Score> result = new ArrayList<>();
        for (MatchScorer.Score score : original) {
            String explanation = explanations.get(score.cityId());
            if (explanation == null) {
                result.add(score);
                continue;
            }
            List<String> evidence = new ArrayList<>(score.evidence());
            evidence.add("MiniMax 仅解释上述证据，未参与名次计算");
            result.add(new MatchScorer.Score(
                    score.cityId(),
                    score.cityName(),
                    score.score(),
                    score.sharedChoice(),
                    explanation,
                    List.copyOf(evidence)));
        }
        return List.copyOf(result);
    }

    private static String extractJson(String raw) {
        if (raw == null) throw new IllegalArgumentException("Empty MiniMax response");
        int first = raw.indexOf('{');
        int last = raw.lastIndexOf('}');
        if (first < 0 || last <= first) {
            throw new IllegalArgumentException("MiniMax explanation is not JSON");
        }
        return raw.substring(first, last + 1);
    }

    record ExplanationPayload(List<ExplanationItem> explanations) {}

    record ExplanationItem(UUID cityId, String explanation) {}
}
