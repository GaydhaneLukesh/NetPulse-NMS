package com.netpulse.nms.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

@Slf4j
@Service
public class SseEmittersService {

    private final List<SseEmitter> emitters = new CopyOnWriteArrayList<>();

    public SseEmitter subscribe() {

        SseEmitter emitter = new SseEmitter(24 * 60 * 60 * 1000L);

        emitters.add(emitter);
        emitter.onCompletion(() -> emitters.remove(emitter));
        emitter.onTimeout(() -> emitters.remove(emitter));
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

    public void broadcast(
            String category,
            String message
    ) {

        String payload = "[" + category.toUpperCase() + "] " + message;

        for (SseEmitter emitter : emitters) {
            try {
                emitter.send(
                        SseEmitter.event()
                                .name("log")
                                .data(payload)
                );
            } catch (Exception ex) {
                emitters.remove(emitter);
                log.debug("Removed inactive SSE emitter", ex);
            }
        }
    }
}
