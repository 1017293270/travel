package com.nextstop.ai;

import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

@Component
public class AiJobEventHub {
    private final ConcurrentHashMap<UUID, CopyOnWriteArrayList<SseEmitter>> emitters =
            new ConcurrentHashMap<>();

    public SseEmitter subscribe(UUID jobId, Object initial, boolean terminal) {
        SseEmitter emitter = new SseEmitter(100_000L);
        if (!terminal) {
            emitters.computeIfAbsent(jobId, ignored -> new CopyOnWriteArrayList<>()).add(emitter);
            emitter.onCompletion(() -> remove(jobId, emitter));
            emitter.onTimeout(() -> remove(jobId, emitter));
            emitter.onError(ignored -> remove(jobId, emitter));
        }
        send(emitter, initial);
        if (terminal) emitter.complete();
        return emitter;
    }

    public void publish(UUID jobId, Object payload, boolean terminal) {
        List<SseEmitter> subscribers = emitters.getOrDefault(jobId, new CopyOnWriteArrayList<>());
        for (SseEmitter emitter : subscribers) {
            send(emitter, payload);
            if (terminal) emitter.complete();
        }
        if (terminal) emitters.remove(jobId);
    }

    private static void send(SseEmitter emitter, Object payload) {
        try {
            emitter.send(SseEmitter.event().name("progress").data(payload));
        } catch (IOException exception) {
            emitter.completeWithError(exception);
        }
    }

    private void remove(UUID jobId, SseEmitter emitter) {
        List<SseEmitter> subscribers = emitters.get(jobId);
        if (subscribers != null) {
            subscribers.remove(emitter);
            if (subscribers.isEmpty()) emitters.remove(jobId);
        }
    }
}
