package com.netpulse.nms.saga.controller;

import com.netpulse.nms.saga.entity.SagaLog;
import com.netpulse.nms.saga.repository.SagaLogRepository;
import com.netpulse.nms.saga.service.KafkaSagaOrchestrator;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/config")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class SagaController {

    private final KafkaSagaOrchestrator sagaOrchestrator;
    private final SagaLogRepository sagaRepository;

    @PostMapping("/push")
    public ResponseEntity<Map<String, Object>> pushBulkConfig(@RequestBody Map<String, Object> request) {
        @SuppressWarnings("unchecked")
        List<String> rawIds = (List<String>) request.get("elementIds");
        String newConfig = (String) request.get("newConfig");
        String rollbackConfig = (String) request.get("rollbackConfig");

        List<UUID> elementIds = rawIds.stream()
                .map(UUID::fromString)
                .toList();

        UUID sagaId = sagaOrchestrator.startSaga(elementIds, newConfig, rollbackConfig);

        return ResponseEntity.ok(Map.of(
                "sagaId", sagaId,
                "status", "APPLYING",
                "message", "Config Saga initialized. Dispatching actions to Kafka topics."
        ));
    }

    @GetMapping("/sagas")
    public ResponseEntity<List<SagaLog>> fetchAllSagas() {
        return ResponseEntity.ok(sagaRepository.findAll());
    }
}
