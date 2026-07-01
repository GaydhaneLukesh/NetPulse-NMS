package com.netpulse.nms.service;

import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Slf4j
@Service
public class SseEmittersService {

    private static final long EMITTER_TIMEOUT_MS = 30 * 60 * 1000L;

    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();
    private final ExecutorService broadcastExecutor = Executors.newSingleThreadExecutor(r -> {
        Thread thread = new Thread(r, "sse-broadcast");
        thread.setDaemon(true);
        return thread;
    });

    public SseEmitter subscribe() {
        SseEmitter emitter = new SseEmitter(EMITTER_TIMEOUT_MS);

        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> {
            emitters.remove(emitter);
            emitter.complete();
        });
        emitter.onError(error -> emitters.remove(emitter));

        try {
            emitter.send(
                    SseEmitter.event()
                            .name("connected")
                            .data("Connected to NetPulse event stream")
            );
        } catch (IOException ex) {
            emitters.remove(emitter);
            log.warn("Failed to send SSE connection event", ex);
        }

        return emitter;
    }

    public void broadcast(String category, String message) {
        if (emitters.isEmpty()) {
            return;
        }

        String payload = "[" + category.toUpperCase() + "] " + message;

        broadcastExecutor.execute(() -> {
            for (SseEmitter emitter : emitters) {
                try {
                    emitter.send(
                            SseEmitter.event()
                                    .name("log")
                                    .data(payload)
                    );
                } catch (Exception ex) {
                    emitters.remove(emitter);
                    try {
                        emitter.completeWithError(ex);
                    } catch (Exception ignored) {
                        // emitter already closed
                    }
                    log.debug("Removed inactive SSE emitter", ex);
                }
            }
        });
    }

    @PreDestroy
    void shutdown() {
        broadcastExecutor.shutdownNow();
        emitters.forEach(emitter -> {
            try {
                emitter.complete();
            } catch (Exception ignored) {
                // emitter already closed
            }
        });
        emitters.clear();
    }
}
