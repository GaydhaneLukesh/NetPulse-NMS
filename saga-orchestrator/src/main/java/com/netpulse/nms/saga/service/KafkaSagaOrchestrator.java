package com.netpulse.nms.saga.service;

import com.netpulse.nms.dto.ConfigEvent;
import com.netpulse.nms.dto.ConfigEventAck;
import com.netpulse.nms.saga.entity.SagaLog;
import com.netpulse.nms.saga.entity.SagaStep;
import com.netpulse.nms.saga.enums.SagaStatus;
import com.netpulse.nms.saga.repository.SagaLogRepository;
import com.netpulse.nms.saga.repository.SagaStepRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class KafkaSagaOrchestrator {

    private final KafkaTemplate<String, Object> kafkaTemplate;
    private final SagaLogRepository sagaRepository;
    private final SagaStepRepository stepRepository;
    private final ResilientSouthboundClient resilientClient;
    private final RestTemplate restTemplate;

    /** Discovery-service base URL — externalised for container environments. */
    @Value("${discovery.service.url:http://localhost:8081}")
    private String discoveryServiceUrl;

    @Transactional
    public UUID startSaga(List<UUID> elementIds, String newConfig, String rollbackConfig) {
        UUID sagaId = UUID.randomUUID();
        log.info("Starting new Configuration Saga [{}], targeting {} nodes.", sagaId, elementIds.size());

        SagaLog saga = SagaLog.builder()
                .id(sagaId)
                .status(SagaStatus.APPLYING)
                .newConfig(newConfig)
                .rollbackConfig(rollbackConfig)
                .createdAt(LocalDateTime.now())
                .build();
        sagaRepository.save(saga);

        // Pre-create pending step logs for tracking
        elementIds.forEach(id -> {
            SagaStep step = SagaStep.builder()
                    .sagaId(sagaId)
                    .elementId(id)
                    .status("PENDING")
                    .build();
            stepRepository.save(step);

            // Shuts off the synchronous scope by posting directly to Kafka config-commands topic
            ConfigEvent event = ConfigEvent.builder()
                    .sagaId(sagaId)
                    .elementId(id)
                    .commandType("APPLY_CONFIG")
                    .payload(newConfig)
                    .build();
            
            kafkaTemplate.send("config-commands", id.toString(), event);
        });

        return sagaId;
    }

    // Listens asynchronously for acknowledgment signals sent from devices/simulator
    @KafkaListener(topics = "config-acknowledgements", groupId = "nms-saga-group")
    @Transactional
    public void consumeAcknowledgement(ConfigEventAck ack) {
        log.info("Consumed Saga ACK event: Saga [{}], Element [{}], Success: {}", 
                ack.getSagaId(), ack.getElementId(), ack.isSuccess());
        
        SagaLog saga = sagaRepository.findById(ack.getSagaId()).orElse(null);
        if (saga == null) {
            return;
        }

        List<SagaStep> steps = stepRepository.findAllBySagaId(ack.getSagaId());
        SagaStep targetStep = steps.stream()
                .filter(s -> s.getElementId().equals(ack.getElementId()))
                .findFirst()
                .orElse(null);

        if (targetStep != null) {
            if (saga.getStatus() == SagaStatus.ROLLBACK_INITIATED) {
                targetStep.setStatus(ack.isSuccess() ? "ROLLED_BACK" : "ROLLED_BACK_FAILED");
            } else {
                targetStep.setStatus(ack.isSuccess() ? "APPLIED" : "FAILED");
            }
            targetStep.setErrorMessage(ack.getErrorMessage());
            stepRepository.save(targetStep);
        }

        // Checks logic rules to proceed or trigger a compensating sequence
        if (!ack.isSuccess() && saga.getStatus() == SagaStatus.APPLYING) {
            log.warn("Saga step rejected on element [{}]. Rolling back entire transaction sequence.", ack.getElementId());
            triggerRollbackSequence(saga, steps);
        } else {
            checkAndCompleteSaga(saga, steps);
        }
    }

    private void triggerRollbackSequence(SagaLog saga, List<SagaStep> steps) {
        saga.setStatus(SagaStatus.ROLLBACK_INITIATED);
        sagaRepository.save(saga);

        // Find elements that have already been modified and need their settings reverted
        List<SagaStep> succeededSteps = steps.stream()
                .filter(step -> "APPLIED".equals(step.getStatus()))
                .collect(Collectors.toList());

        if (succeededSteps.isEmpty()) {
            log.info("No nodes had applied configuration prior to failure. Transitioning saga straight to ROLLED_BACK.");
            saga.setStatus(SagaStatus.ROLLED_BACK);
            sagaRepository.save(saga);
            return;
        }

        succeededSteps.forEach(step -> {
            ConfigEvent rollbackEvent = ConfigEvent.builder()
                    .sagaId(saga.getId())
                    .elementId(step.getElementId())
                    .commandType("ROLLBACK")
                    .payload(saga.getRollbackConfig())
                    .build();
            
            kafkaTemplate.send("config-rollbacks", step.getElementId().toString(), rollbackEvent);
            log.info("Dispatching rollback event to node: {}", step.getElementId());
        });
    }

    private void checkAndCompleteSaga(SagaLog saga, List<SagaStep> steps) {
        boolean allFinished = steps.stream().allMatch(s -> 
                "APPLIED".equals(s.getStatus()) || 
                "FAILED".equals(s.getStatus()) || 
                "ROLLED_BACK".equals(s.getStatus()) ||
                "ROLLED_BACK_FAILED".equals(s.getStatus())
        );
        if (!allFinished) {
            return;
        }

        if (saga.getStatus() == SagaStatus.APPLYING) {
            boolean allSucceeded = steps.stream().allMatch(s -> "APPLIED".equals(s.getStatus()));
            if (allSucceeded) {
                saga.setStatus(SagaStatus.APPLIED);
                log.info("All targeted network elements responded. Bulk configuration completed successfully.");
            }
        } else if (saga.getStatus() == SagaStatus.ROLLBACK_INITIATED) {
            boolean anyRollbackFailed = steps.stream().anyMatch(s -> "ROLLED_BACK_FAILED".equals(s.getStatus()));
            if (anyRollbackFailed) {
                saga.setStatus(SagaStatus.ROLLED_BACK_FAILED);
                log.error("Saga compensating rollback failed for one or more elements.");
            } else {
                // All steps previously-APPLIED must now be ROLLED_BACK (not still APPLIED)
                boolean allReverted = steps.stream()
                        .noneMatch(s -> "APPLIED".equals(s.getStatus()));
                if (allReverted) {
                    saga.setStatus(SagaStatus.ROLLED_BACK);
                    log.warn("Saga Compensating action complete. Status set to ROLLED_BACK.");
                }
            }
        }
        sagaRepository.save(saga);
    }

    // Handles simulation of config-commands topic consumption to mock southbound responses
    @KafkaListener(topics = "config-commands", groupId = "nms-saga-group")
    public void processConfigCommand(ConfigEvent command) {
        log.info("Received config-command event for element: {}", command.getElementId());
        String ip = getIpAddressForElement(command.getElementId());

        // Employs our Resilient Client (UC4 Circuit Breaker & Retry config) to trigger simulator
        boolean success = resilientClient.sendCommand(command.getElementId(), ip, command.getCommandType(), command.getPayload());
        
        ConfigEventAck ack = ConfigEventAck.builder()
                .sagaId(command.getSagaId())
                .elementId(command.getElementId())
                .success(success)
                .errorMessage(success ? null : "SIMULATED_TIMEOUT_OR_REJECTION")
                .build();
        
        kafkaTemplate.send("config-acknowledgements", command.getElementId().toString(), ack);
    }

    // Handles simulation of config-rollbacks topic consumption
    @KafkaListener(topics = "config-rollbacks", groupId = "nms-saga-group")
    @Transactional
    public void processConfigRollback(ConfigEvent rollback) {
        log.info("Received config-rollback event for element: {}", rollback.getElementId());
        String ip = getIpAddressForElement(rollback.getElementId());

        // Compensates by executing reverse configuration commands
        boolean success = resilientClient.sendCommand(rollback.getElementId(), ip, "ROLLBACK", rollback.getPayload());

        SagaStep step = stepRepository.findAllBySagaId(rollback.getSagaId()).stream()
                .filter(s -> s.getElementId().equals(rollback.getElementId()))
                .findFirst()
                .orElse(null);
        if (step != null) {
            step.setStatus(success ? "ROLLED_BACK" : "ROLLED_BACK_FAILED");
            stepRepository.save(step);
        }

        ConfigEventAck ack = ConfigEventAck.builder()
                .sagaId(rollback.getSagaId())
                .elementId(rollback.getElementId())
                .success(success)
                .errorMessage(success ? null : "ROLLBACK_COMMAND_REJECTED")
                .build();
        
        kafkaTemplate.send("config-acknowledgements", rollback.getElementId().toString(), ack);
    }

    private String getIpAddressForElement(UUID elementId) {
        try {
            // Uses the shared injected RestTemplate (pooled, timeout-configured);
            // URL is environment-configurable via ${discovery.service.url}
            @SuppressWarnings("unchecked")
            List<Map<String, Object>> elements = restTemplate.getForObject(
                    discoveryServiceUrl + "/api/v1/discovery/elements",
                    List.class
            );
            if (elements != null) {
                for (Map<String, Object> ne : elements) {
                    String idStr = (String) ne.get("id");
                    if (idStr != null && UUID.fromString(idStr).equals(elementId)) {
                        return (String) ne.get("ipAddress");
                    }
                }
            }
        } catch (Exception ex) {
            log.error("Failed to query discovery-service for element IP: {}", ex.getMessage());
        }
        return "0.0.0.0";
    }
}
