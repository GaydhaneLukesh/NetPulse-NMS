package com.netpulse.nms.simulator.controller;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@RestController
@RequestMapping("/api/v1/simulator")
@CrossOrigin(origins = "*")
public class SimulatorController {

    private static final Map<UUID, Boolean> failureInjectors = new ConcurrentHashMap<>();

    @GetMapping("/apply")
    public ResponseEntity<String> applyConfig(
            @RequestParam UUID elementId,
            @RequestParam String command,
            @RequestParam String payload
    ) throws InterruptedException {
        log.info("Simulator received request on element [{}]. Command: {}, Payload: {}", elementId, command, payload);
        
        // Simulate physical connection latency
        Thread.sleep(150);

        // Check if user has explicitly injected failure for testing rollback
        boolean failureInjected = Boolean.TRUE.equals(failureInjectors.get(elementId));
        log.info("Simulator failure-injection lookup for element [{}]: {}", elementId, failureInjected);
        if (failureInjected) {
            log.warn("Simulator applying configuration on element [{}] failed (INJECTED_FAILURE).", elementId);
            return ResponseEntity.internalServerError().body("FAILURE");
        }

        log.info("Simulator successfully updated configuration parameters on target [{}].", elementId);
        return ResponseEntity.ok("SUCCESS");
    }

    @PostMapping("/inject-failure")
    public ResponseEntity<Void> injectFailure(
            @RequestParam UUID elementId,
            @RequestParam boolean inject
    ) {
        log.info("Failure injection override configured for element [{}]: {}", elementId, inject);
        failureInjectors.put(elementId, inject);
        return ResponseEntity.ok().build();
    }
}
