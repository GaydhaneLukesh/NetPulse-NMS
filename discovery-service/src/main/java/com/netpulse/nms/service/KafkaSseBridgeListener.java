package com.netpulse.nms.service;

import com.netpulse.nms.dto.ConfigEvent;
import com.netpulse.nms.dto.ConfigEventAck;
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
    public void consumeConfigCommands(ConfigEvent message) {
        log.info("SSE Bridge consumed config-command: {}", message);
        sseEmittersService.broadcast(
                "saga",
                "Command event: saga=" + message.getSagaId()
                        + ", element=" + message.getElementId()
                        + ", command=" + message.getCommandType()
        );
    }

    @KafkaListener(topics = "config-acknowledgements", groupId = "nms-sse-group")
    public void consumeConfigAcks(ConfigEventAck message) {
        log.info("SSE Bridge consumed config-acknowledgement: {}", message);
        String status = message.isSuccess() ? "SUCCESS" : "FAILURE";
        String detail = message.isSuccess() ? "Configuration applied" : "Configuration rejected";
        String suffix = message.getErrorMessage() == null || message.getErrorMessage().isBlank()
                ? ""
                : " - " + message.getErrorMessage();
        sseEmittersService.broadcast(
                message.isSuccess() ? "saga-success" : "saga-failure",
                status + ": " + detail
                        + " for saga " + message.getSagaId()
                        + ", element " + message.getElementId()
                        + suffix
        );
    }

    @KafkaListener(topics = "config-rollbacks", groupId = "nms-sse-group")
    public void consumeConfigRollbacks(ConfigEvent message) {
        log.info("SSE Bridge consumed config-rollback: {}", message);
        sseEmittersService.broadcast(
                "saga",
                "Rollback event: saga=" + message.getSagaId()
                        + ", element=" + message.getElementId()
                        + ", command=" + message.getCommandType()
        );
    }

    @KafkaListener(topics = "ne-status-events", groupId = "nms-sse-group")
    public void consumeNeStatus(String message) {
        log.info("SSE Bridge consumed ne-status-event: {}", message);
        sseEmittersService.broadcast("ne-status", "Status change: " + message);
    }
}
