package com.netpulse.nms.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.netpulse.nms.entity.NetworkElement;
import com.netpulse.nms.entity.OutboxEvent;
import com.netpulse.nms.enums.DeviceStatus;
import com.netpulse.nms.repository.OutboxEventRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class OutboxEventServiceTest {

    @Mock
    private OutboxEventRepository outboxEventRepository;

    @Mock
    private ObjectMapper objectMapper;

    @Mock
    private SseEmittersService sseEmittersService;

    @Mock
    private KafkaTemplate<String, String> kafkaTemplate;

    @InjectMocks
    private OutboxEventService outboxEventService;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
    }

    @Test
    void recordNetworkElementEvent_SavesPendingEvent() throws Exception {
        // Given
        UUID elementId = UUID.randomUUID();
        NetworkElement element = NetworkElement.builder()
                .id(elementId)
                .ipAddress("192.168.1.1")
                .status(DeviceStatus.ACTIVE)
                .build();
        String jsonPayload = "{\"id\":\"" + elementId + "\"}";

        when(objectMapper.writeValueAsString(element)).thenReturn(jsonPayload);
        when(outboxEventRepository.save(any(OutboxEvent.class))).thenAnswer(invocation -> invocation.getArgument(0));

        // When
        outboxEventService.recordNetworkElementEvent(element, "NE_STATUS_CHANGED");

        // Then
        ArgumentCaptor<OutboxEvent> eventCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(eventCaptor.capture());
        OutboxEvent captured = eventCaptor.getValue();

        assertThat(captured.getAggregateType()).isEqualTo("NetworkElement");
        assertThat(captured.getAggregateId()).isEqualTo(elementId.toString());
        assertThat(captured.getEventType()).isEqualTo("NE_STATUS_CHANGED");
        assertThat(captured.getPayload()).isEqualTo(jsonPayload);
        assertThat(captured.getStatus()).isEqualTo("PENDING");
        assertThat(captured.getCreatedAt()).isNotNull();
    }

    @Test
    void recordNetworkElementEvent_PropagatesExceptionOnFailure() throws Exception {
        // Given
        NetworkElement element = NetworkElement.builder()
                .ipAddress("192.168.1.1")
                .status(DeviceStatus.ACTIVE)
                .build();

        when(objectMapper.writeValueAsString(any())).thenThrow(new RuntimeException("Serialization failed"));

        // When / Then
        assertThatThrownBy(() -> outboxEventService.recordNetworkElementEvent(element, "NE_STATUS_CHANGED"))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Failed to record outbox event");
    }

    @Test
    void publishPendingEvents_PublishesToKafkaAndUpdatesStatusToProcessed() throws Exception {
        // Given
        UUID eventId = UUID.randomUUID();
        OutboxEvent pendingEvent = OutboxEvent.builder()
                .id(eventId)
                .aggregateType("NetworkElement")
                .aggregateId("11111111-1111-1111-1111-111111111111")
                .eventType("NE_DISCOVERED")
                .payload("payload")
                .status("PENDING")
                .createdAt(LocalDateTime.now())
                .build();

        when(outboxEventRepository.findByStatusOrderByCreatedAtAsc("PENDING"))
                .thenReturn(List.of(pendingEvent));

        CompletableFuture future = mock(CompletableFuture.class);
        when(future.get(2, TimeUnit.SECONDS)).thenReturn(null);
        when(kafkaTemplate.send("ne-status-events", "11111111-1111-1111-1111-111111111111", "payload"))
                .thenReturn(future);

        // When
        outboxEventService.publishPendingEvents();

        // Then
        verify(kafkaTemplate).send("ne-status-events", "11111111-1111-1111-1111-111111111111", "payload");
        verify(sseEmittersService).broadcast("outbox", "Published NE_DISCOVERED for NetworkElement 11111111-1111-1111-1111-111111111111");

        ArgumentCaptor<OutboxEvent> saveCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(saveCaptor.capture());
        OutboxEvent saved = saveCaptor.getValue();

        assertThat(saved.getStatus()).isEqualTo("PROCESSED");
        assertThat(saved.getProcessedAt()).isNotNull();
    }

    @Test
    void publishPendingEvents_HandlesKafkaTimeoutAndSetsStatusToFailed() throws Exception {
        // Given
        UUID eventId = UUID.randomUUID();
        OutboxEvent pendingEvent = OutboxEvent.builder()
                .id(eventId)
                .aggregateType("NetworkElement")
                .aggregateId("11111111-1111-1111-1111-111111111111")
                .eventType("NE_DISCOVERED")
                .payload("payload")
                .status("PENDING")
                .createdAt(LocalDateTime.now())
                .build();

        when(outboxEventRepository.findByStatusOrderByCreatedAtAsc("PENDING"))
                .thenReturn(List.of(pendingEvent));

        CompletableFuture future = mock(CompletableFuture.class);
        when(future.get(2, TimeUnit.SECONDS)).thenThrow(new RuntimeException("Kafka Timeout"));
        when(kafkaTemplate.send("ne-status-events", "11111111-1111-1111-1111-111111111111", "payload"))
                .thenReturn(future);

        // When
        outboxEventService.publishPendingEvents();

        // Then
        verify(kafkaTemplate).send("ne-status-events", "11111111-1111-1111-1111-111111111111", "payload");
        verifyNoInteractions(sseEmittersService);

        ArgumentCaptor<OutboxEvent> saveCaptor = ArgumentCaptor.forClass(OutboxEvent.class);
        verify(outboxEventRepository).save(saveCaptor.capture());
        OutboxEvent saved = saveCaptor.getValue();

        assertThat(saved.getStatus()).isEqualTo("FAILED");
        assertThat(saved.getProcessedAt()).isNull();
    }
}
