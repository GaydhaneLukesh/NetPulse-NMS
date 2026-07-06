package com.netpulse.nms.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

/**
 * Bridges all four Kafka topics to the SSE event stream.
 *
 * All @KafkaListener methods accept {@code String} — the consumer is configured
 * with StringDeserializer.  JSON fields are extracted lazily via Jackson JsonNode
 * so this service has zero compile-time dependency on saga-orchestrator DTOs.
 *
 * Topics consumed:
 *   - config-commands        → saga-orchestrator publishes ConfigEvent JSON
 *   - config-acknowledgements → saga-orchestrator publishes ConfigEventAck JSON
 *   - config-rollbacks        → saga-orchestrator publishes ConfigEvent JSON
 *   - ne-status-events        → discovery-service publishes NetworkElement JSON
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class KafkaSseBridgeListener {

    private final SseEmittersService sseEmittersService;
    private final ObjectMapper objectMapper;

    // -------------------------------------------------------------------------
    // config-commands
    // -------------------------------------------------------------------------

    @KafkaListener(topics = "config-commands", groupId = "nms-sse-group")
    public void consumeConfigCommands(String rawMessage) {
        log.info("SSE Bridge consumed config-command: {}", rawMessage);
        try {
            JsonNode node = objectMapper.readTree(rawMessage);
            String sagaId    = textOrUnknown(node, "sagaId");
            String elementId = textOrUnknown(node, "elementId");
            String command   = textOrUnknown(node, "commandType");
            sseEmittersService.broadcast(
                    "saga",
                    "Dispatching " + command + " command for element " + elementId
                            + " (saga " + sagaId + ")"
            );
        } catch (Exception e) {
            log.warn("Could not parse config-command JSON, forwarding raw: {}", rawMessage, e);
            sseEmittersService.broadcast("saga", rawMessage);
        }
    }

    // -------------------------------------------------------------------------
    // config-acknowledgements
    // -------------------------------------------------------------------------

    @KafkaListener(topics = "config-acknowledgements", groupId = "nms-sse-group")
    public void consumeConfigAcks(String rawMessage) {
        log.info("SSE Bridge consumed config-acknowledgement: {}", rawMessage);
        try {
            JsonNode node    = objectMapper.readTree(rawMessage);
            boolean success  = node.path("success").asBoolean(false);
            String sagaId    = textOrUnknown(node, "sagaId");
            String elementId = textOrUnknown(node, "elementId");
            String errMsg    = node.path("errorMessage").asText("");

            String detail  = success ? "Configuration applied" : "Configuration rejected";
            String suffix  = (errMsg == null || errMsg.isBlank()) ? "" : " - " + errMsg;
            String category = success ? "saga-success" : "saga-failure";

            sseEmittersService.broadcast(
                    category,
                    (success ? "SUCCESS" : "FAILURE") + ": " + detail
                            + " for saga " + sagaId
                            + ", element " + elementId
                            + suffix
            );
        } catch (Exception e) {
            log.warn("Could not parse config-acknowledgement JSON, forwarding raw: {}", rawMessage, e);
            sseEmittersService.broadcast("saga-failure", rawMessage);
        }
    }

    // -------------------------------------------------------------------------
    // config-rollbacks
    // -------------------------------------------------------------------------

    @KafkaListener(topics = "config-rollbacks", groupId = "nms-sse-group")
    public void consumeConfigRollbacks(String rawMessage) {
        log.info("SSE Bridge consumed config-rollback: {}", rawMessage);
        try {
            JsonNode node    = objectMapper.readTree(rawMessage);
            String sagaId    = textOrUnknown(node, "sagaId");
            String elementId = textOrUnknown(node, "elementId");
            String command   = textOrUnknown(node, "commandType");
            sseEmittersService.broadcast(
                    "saga",
                    "Rollback event: saga=" + sagaId
                            + ", element=" + elementId
                            + ", command=" + command
            );
        } catch (Exception e) {
            log.warn("Could not parse config-rollback JSON, forwarding raw: {}", rawMessage, e);
            sseEmittersService.broadcast("saga", rawMessage);
        }
    }

    // -------------------------------------------------------------------------
    // ne-status-events
    // -------------------------------------------------------------------------

    @KafkaListener(topics = "ne-status-events", groupId = "nms-sse-group")
    public void consumeNeStatus(String rawMessage) {
        log.info("SSE Bridge consumed ne-status-event: {}", rawMessage);
        // Forward the full JSON payload — App.jsx parses it to update the
        // inventory grid row in-place without a REST poll.
        sseEmittersService.broadcast("ne-status", "Status change: " + rawMessage);
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private String textOrUnknown(JsonNode node, String field) {
        JsonNode child = node.path(field);
        return child.isMissingNode() || child.isNull() ? "unknown" : child.asText();
    }
}
