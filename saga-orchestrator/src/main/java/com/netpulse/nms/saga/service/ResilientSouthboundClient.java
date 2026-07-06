package com.netpulse.nms.saga.service;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResilientSouthboundClient {

    private final RestTemplate restTemplate;
    private final CircuitBreakerRegistry circuitBreakerRegistry;

    /**
     * Simulator service base URL — externalised so the service works identically
     * in local-dev (localhost:8083) and in Docker/k8s (service-name:8083).
     */
    @Value("${simulator.service.url:http://localhost:8083}")
    private String simulatorServiceUrl;

    /**
     * UC4 AC1 — Retry (inner) wraps the HTTP call with exponential backoff (maxAttempts=3,
     * waitDuration=200ms, multiplier=2).
     * CircuitBreaker (outer) guards the entire call including retries:
     *   - Slides over a window of 10 calls.
     *   - Opens when failure rate >= 50 % (>= 5 failures in 10 calls).
     *   - Stays OPEN for 10 s, then moves to HALF_OPEN (3 probe calls).
     *   - Falls back to handleFallback() whenever the CB is OPEN or all retries are exhausted.
     *
     * NOTE: Using fully-qualified annotation to avoid name clash with the CircuitBreaker class import.
     */
    @io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker(name = "southboundClient", fallbackMethod = "handleFallback")
    @Retry(name = "southboundClient")
    public boolean sendCommand(UUID elementId, String ipAddress, String command, String payload) {
        URI uri = UriComponentsBuilder
                .fromHttpUrl(simulatorServiceUrl + "/api/v1/simulator/apply")
                .queryParam("elementId", elementId)
                .queryParam("command", command)
                .queryParam("payload", payload)
                .build()
                .encode()
                .toUri();

        log.info("Pushing outbound payload to element [{}] at [{}]: URL: {}", elementId, ipAddress, uri);

        try {
            ResponseEntity<String> response = restTemplate.exchange(
                    uri,
                    HttpMethod.GET,
                    HttpEntity.EMPTY,
                    String.class
            );
            return response.getStatusCode().is2xxSuccessful()
                    && "SUCCESS".equalsIgnoreCase(response.getBody());
        } catch (HttpStatusCodeException ex) {
            // 4xx/5xx from simulator — log and rethrow so Resilience4j can count this as a failure
            log.warn("Simulator rejected command for element [{}]: HTTP {} body={}",
                    elementId, ex.getStatusCode().value(), ex.getResponseBodyAsString());
            throw ex;  // must rethrow so CB records the failure and retry can re-attempt
        }
    }

    /**
     * UC4 AC1 fallback — invoked when the CB is OPEN or all retries are exhausted.
     * Returns false so the Saga orchestrator treats this device as failed and
     * triggers compensating rollback (UC3 integration).
     */
    @SuppressWarnings("unused") // called reflectively by Resilience4j
    public boolean handleFallback(UUID elementId, String ipAddress, String command,
                                  String payload, Throwable ex) {
        log.warn("[CIRCUIT-BREAKER] Fail-fast for element [{}] at [{}]. Reason: {}. "
                + "Returning DEGRADED_OFFLINE signal.", elementId, ipAddress, ex.getMessage());
        return false;
    }

    /**
     * Exposes the live CB state (CLOSED / OPEN / HALF_OPEN) for the REST health endpoint.
     */
    public CircuitBreaker.State getCircuitBreakerState() {
        return circuitBreakerRegistry
                .circuitBreaker("southboundClient")
                .getState();
    }

    /**
     * Exposes live CB metrics for the REST health endpoint.
     */
    public CircuitBreaker.Metrics getCircuitBreakerMetrics() {
        return circuitBreakerRegistry
                .circuitBreaker("southboundClient")
                .getMetrics();
    }
}
