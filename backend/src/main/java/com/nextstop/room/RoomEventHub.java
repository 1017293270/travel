package com.nextstop.room;

import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;

@Component
public class RoomEventHub {
    private static final long CONNECTION_TIMEOUT_MILLIS = 30 * 60 * 1_000L;

    private final Map<String, CopyOnWriteArrayList<SseEmitter>> listeners =
            new ConcurrentHashMap<>();
    private final Map<String, AtomicLong> revisions = new ConcurrentHashMap<>();

    public SseEmitter connect(String roomCode) {
        String code = normalize(roomCode);
        SseEmitter emitter = new SseEmitter(CONNECTION_TIMEOUT_MILLIS);
        listeners.computeIfAbsent(code, ignored -> new CopyOnWriteArrayList<>())
                .add(emitter);
        Runnable remove = () -> remove(code, emitter);
        emitter.onCompletion(remove);
        emitter.onTimeout(remove);
        emitter.onError(ignored -> remove.run());
        try {
            emitter.send(SseEmitter.event()
                    .name("connected")
                    .data(new RoomInvalidation(
                            revisions.computeIfAbsent(
                                    code, ignored -> new AtomicLong()).get(),
                            List.of(),
                            Instant.now())));
        } catch (IOException exception) {
            remove.run();
        }
        return emitter;
    }

    public void publishAfterCommit(String roomCode, String... resources) {
        Set<String> distinct = Arrays.stream(resources)
                .filter(resource -> resource != null && !resource.isBlank())
                .collect(Collectors.toUnmodifiableSet());
        Runnable publish = () -> publish(roomCode, distinct);
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(
                    new TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            publish.run();
                        }
                    });
        } else {
            publish.run();
        }
    }

    void publish(String roomCode, Set<String> resources) {
        if (resources.isEmpty()) return;
        String code = normalize(roomCode);
        RoomInvalidation payload = new RoomInvalidation(
                revisions.computeIfAbsent(code, ignored -> new AtomicLong())
                        .incrementAndGet(),
                resources.stream().sorted().toList(),
                Instant.now());
        for (SseEmitter emitter :
                listeners.getOrDefault(code, new CopyOnWriteArrayList<>())) {
            try {
                emitter.send(SseEmitter.event().name("invalidate").data(payload));
            } catch (IOException | IllegalStateException exception) {
                remove(code, emitter);
            }
        }
    }

    private void remove(String code, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> roomListeners = listeners.get(code);
        if (roomListeners == null) return;
        roomListeners.remove(emitter);
        if (roomListeners.isEmpty()) listeners.remove(code, roomListeners);
    }

    private static String normalize(String roomCode) {
        return roomCode == null
                ? ""
                : roomCode.trim().toUpperCase(Locale.ROOT);
    }

    public record RoomInvalidation(
            long revision,
            List<String> resources,
            Instant occurredAt
    ) {}
}
