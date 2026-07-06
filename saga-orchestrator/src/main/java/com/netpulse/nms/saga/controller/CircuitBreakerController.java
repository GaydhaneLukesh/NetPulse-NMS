package com.netpulse.nms.saga.controller;

import com.netpulse.nms.saga.service.ResilientSouthboundClient;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * UC4 — REST observability endpoint for the Southbound Circuit Breaker.
 *
 * <pre>
 * GET  /api/v1/resilience/circuit-breaker/state    — Returns current CB state
 * GET  /api/v1/resilience/circuit-breaker/metrics  — Returns live CB metrics
 * POST /api/v1/resilience/circuit-breaker/reset    — Force-resets CB to CLOSED (test/ops helper)
 * </pre>
 */
@RestController
@RequestMapping("/api/v1/resilience/circuit-breaker")
@RequiredArgsConstructor
@CrossOrigin(origins = "*")
public class CircuitBreakerController {

    private final ResilientSouthboundClient resilientClient;

    /**
     * Returns the live state of the southboundClient circuit breaker.
     * State is one of: CLOSED, OPEN, HALF_OPEN, DISABLED, FORCED_OPEN.
     *
     * Example response when healthy:
     * {@code { "name": "southboundClient", "state": "CLOSED" }}
     *
     * Example response when tripped:
     * {@code { "name": "southboundClient", "state": "OPEN" }}
     */
    @GetMapping("/state")
    public ResponseEntity<Map<String, Object>> getState() {
        CircuitBreaker.State state = resilientClient.getCircuitBreakerState();
        return ResponseEntity.ok(Map.of(
                "name", "southboundClient",
                "state", state.name()
        ));
    }

    /**
     * Returns live Resilience4j CB metrics for the southboundClient instance.
     *
     * Metrics include:
     * - failureRate: % of failed calls in the current sliding window
     * - slowCallRate: % of slow calls in the current sliding window
     * - numberOfSuccessfulCalls: count of successes in window
     * - numberOfFailedCalls: count of failures in window
     * - numberOfNotPermittedCalls: count of fail-fast calls (CB was OPEN)
     */
    @GetMapping("/metrics")
    public ResponseEntity<Map<String, Object>> getMetrics() {
        CircuitBreaker.Metrics m = resilientClient.getCircuitBreakerMetrics();
        return ResponseEntity.ok(Map.of(
                "name",                     "southboundClient",
                "failureRate",              m.getFailureRate(),
                "slowCallRate",             m.getSlowCallRate(),
                "numberOfSuccessfulCalls",  m.getNumberOfSuccessfulCalls(),
                "numberOfFailedCalls",      m.getNumberOfFailedCalls(),
                "numberOfNotPermittedCalls", m.getNumberOfNotPermittedCalls()
        ));
    }
}
