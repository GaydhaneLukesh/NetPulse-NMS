package com.netpulse.nms.saga.service;

import com.netpulse.nms.dto.ConfigEvent;
import com.netpulse.nms.dto.ConfigEventAck;
import com.netpulse.nms.saga.entity.SagaLog;
import com.netpulse.nms.saga.entity.SagaStep;
import com.netpulse.nms.saga.enums.SagaStatus;
import com.netpulse.nms.saga.repository.SagaLogRepository;
import com.netpulse.nms.saga.repository.SagaStepRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class KafkaSagaOrchestratorTest {

    @Mock
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Mock
    private SagaLogRepository sagaRepository;

    @Mock
    private SagaStepRepository stepRepository;

    @Mock
    private ResilientSouthboundClient resilientClient;

    @InjectMocks
    private KafkaSagaOrchestrator orchestrator;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    void startSagaPersistsLogAndStepsAndSendsCommand() {
        UUID elementId = UUID.randomUUID();
        List<UUID> elementIds = List.of(elementId);
        String newConfig = "ntp server 1.1.1.1";
        String rollbackConfig = "no ntp server 1.1.1.1";

        when(sagaRepository.save(any(SagaLog.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(stepRepository.save(any(SagaStep.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(kafkaTemplate.send(anyString(), anyString(), any())).thenReturn(null);

        UUID sagaId = orchestrator.startSaga(elementIds, newConfig, rollbackConfig);

        assertThat(sagaId).isNotNull();
        verify(sagaRepository).save(any(SagaLog.class));
        verify(stepRepository).save(any(SagaStep.class));
        verify(kafkaTemplate).send(eq("config-commands"), eq(elementId.toString()), any(ConfigEvent.class));
    }

    @Test
    void consumeAcknowledgementSucceedsSagaWhenAllStepsApplied() {
        UUID sagaId = UUID.randomUUID();
        UUID elementId = UUID.randomUUID();
        ConfigEventAck ack = new ConfigEventAck(sagaId, elementId, true, null);

        SagaLog saga = SagaLog.builder()
                .id(sagaId)
                .status(SagaStatus.APPLYING)
                .newConfig("new")
                .rollbackConfig("rollback")
                .build();

        SagaStep step = SagaStep.builder()
                .sagaId(sagaId)
                .elementId(elementId)
                .status("PENDING")
                .build();

        when(sagaRepository.findById(sagaId)).thenReturn(Optional.of(saga));
        when(stepRepository.findAllBySagaId(sagaId)).thenReturn(List.of(step));

        orchestrator.consumeAcknowledgement(ack);

        assertThat(step.getStatus()).isEqualTo("APPLIED");
        assertThat(saga.getStatus()).isEqualTo(SagaStatus.APPLIED);
        verify(sagaRepository).save(saga);
    }

    @Test
    void consumeAcknowledgementTriggersRollbackOnFailure() {
        UUID sagaId = UUID.randomUUID();
        UUID failedElementId = UUID.randomUUID();
        UUID successfulElementId = UUID.randomUUID();
        ConfigEventAck ack = new ConfigEventAck(sagaId, failedElementId, false, "SIMULATED_REJECTION");

        SagaLog saga = SagaLog.builder()
                .id(sagaId)
                .status(SagaStatus.APPLYING)
                .newConfig("new")
                .rollbackConfig("rollback")
                .build();

        SagaStep failedStep = SagaStep.builder()
                .sagaId(sagaId)
                .elementId(failedElementId)
                .status("PENDING")
                .build();

        SagaStep successfulStep = SagaStep.builder()
                .sagaId(sagaId)
                .elementId(successfulElementId)
                .status("APPLIED")
                .build();

        when(sagaRepository.findById(sagaId)).thenReturn(Optional.of(saga));
        when(stepRepository.findAllBySagaId(sagaId)).thenReturn(List.of(failedStep, successfulStep));
        when(kafkaTemplate.send(anyString(), anyString(), any())).thenReturn(null);

        orchestrator.consumeAcknowledgement(ack);

        assertThat(failedStep.getStatus()).isEqualTo("FAILED");
        assertThat(saga.getStatus()).isEqualTo(SagaStatus.ROLLBACK_INITIATED);
        verify(kafkaTemplate).send(eq("config-rollbacks"), eq(successfulElementId.toString()), any(ConfigEvent.class));
    }

    @Test
    void consumeAcknowledgementCompletesRollbackWhenAllStepsRolledBack() {
        // Given: Saga is already in ROLLBACK_INITIATED state (failure already detected, rollback commands sent)
        UUID sagaId = UUID.randomUUID();
        UUID elementId = UUID.randomUUID();

        // The rollback ACK from the device confirming it reverted successfully
        ConfigEventAck rollbackAck = new ConfigEventAck(sagaId, elementId, true, null);

        SagaLog saga = SagaLog.builder()
                .id(sagaId)
                .status(SagaStatus.ROLLBACK_INITIATED)   // <-- already in rollback
                .newConfig("ntp server 1.1.1.1")
                .rollbackConfig("no ntp server 1.1.1.1")
                .build();

        // The step was previously APPLIED; after rollback command, we expect it to become ROLLED_BACK
        SagaStep step = SagaStep.builder()
                .sagaId(sagaId)
                .elementId(elementId)
                .status("APPLIED")
                .build();

        when(sagaRepository.findById(sagaId)).thenReturn(Optional.of(saga));
        when(stepRepository.findAllBySagaId(sagaId)).thenReturn(List.of(step));

        // When: rollback ACK arrives
        orchestrator.consumeAcknowledgement(rollbackAck);

        // Then: step is marked ROLLED_BACK and saga completes with ROLLED_BACK status
        assertThat(step.getStatus()).isEqualTo("ROLLED_BACK");
        assertThat(saga.getStatus()).isEqualTo(SagaStatus.ROLLED_BACK);
        verify(sagaRepository).save(saga);
    }
}
