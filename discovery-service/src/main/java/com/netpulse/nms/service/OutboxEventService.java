package com.netpulse.nms.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.netpulse.nms.entity.NetworkElement;
import com.netpulse.nms.entity.OutboxEvent;
import com.netpulse.nms.repository.OutboxEventRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Service
@RequiredArgsConstructor
public class OutboxEventService {

    private static final String PENDING = "PENDING";
    private static final String PROCESSED = "PROCESSED";
    private static final String FAILED = "FAILED";

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final SseEmittersService sseEmittersService;
    private final KafkaTemplate<String, String> kafkaTemplate;

    public void recordNetworkElementEvent(
            NetworkElement element,
            String eventType
    ) {
        try {
            OutboxEvent event =
                    OutboxEvent.builder()
                            .aggregateType("NetworkElement")
                            .aggregateId(element.getId() == null ? element.getIpAddress() : element.getId().toString())
                            .eventType(eventType)
                            .payload(objectMapper.writeValueAsString(element))
                            .status(PENDING)
                            .createdAt(LocalDateTime.now())
                            .build();

            outboxEventRepository.save(event);

        } catch (Exception ex) {
            log.error("Failed to record outbox event for network element {}", element.getIpAddress(), ex);
            throw new RuntimeException("Failed to record outbox event, rolling back transaction", ex);
        }
    }

    @Scheduled(fixedDelay = 1000)
    @Transactional
    public void publishPendingEvents() {

        List<OutboxEvent> events =
                outboxEventRepository.findByStatusOrderByCreatedAtAsc(PENDING);

        for (OutboxEvent event : events) {
            try {
                kafkaTemplate.send("ne-status-events", event.getAggregateId(), event.getPayload())
                        .get(2, TimeUnit.SECONDS);

                log.info(
                        "Outbox event {} successfully published to Kafka for {} {}",
                        event.getId(),
                        event.getAggregateType(),
                        event.getAggregateId()
                );

                sseEmittersService.broadcast(
                        "outbox",
                        "Published " + event.getEventType() + " for " + event.getAggregateType() + " " + event.getAggregateId()
                );

                event.setStatus(PROCESSED);
                event.setProcessedAt(LocalDateTime.now());

            } catch (Exception ex) {
                log.error("Failed to publish outbox event {} to Kafka: {}", event.getId(), ex.getMessage());
                event.setStatus(FAILED);
            }
            outboxEventRepository.save(event);
        }
    }
}

