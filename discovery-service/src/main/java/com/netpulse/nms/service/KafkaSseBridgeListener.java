package com.netpulse.nms.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class KafkaSseBridgeListener {

    private final SseEmittersService sseEmittersService;

    @KafkaListener(topics = "config-commands", groupId = "nms-sse-group")
    public void consumeConfigCommands(String message) {
        log.info("SSE Bridge consumed config-command: {}", message);
        sseEmittersService.broadcast("saga", "Command event: " + message);
    }

    @KafkaListener(topics = "config-acknowledgements", groupId = "nms-sse-group")
    public void consumeConfigAcks(String message) {
        log.info("SSE Bridge consumed config-acknowledgement: {}", message);
        sseEmittersService.broadcast("saga", "Acknowledgment event: " + message);
    }

    @KafkaListener(topics = "config-rollbacks", groupId = "nms-sse-group")
    public void consumeConfigRollbacks(String message) {
        log.info("SSE Bridge consumed config-rollback: {}", message);
        sseEmittersService.broadcast("saga", "Rollback event: " + message);
    }

    @KafkaListener(topics = "ne-status-events", groupId = "nms-sse-group")
    public void consumeNeStatus(String message) {
        log.info("SSE Bridge consumed ne-status-event: {}", message);
        sseEmittersService.broadcast("ne-status", "Status change: " + message);
    }
}
