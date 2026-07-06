package com.netpulse.nms.saga.service;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.HttpStatus.OK;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/**
 * UC4 integration tests for ResilientSouthboundClient.
 *
 * Uses @TestMethodOrder to guarantee the CB-open test runs LAST — it leaves the
 * circuit in OPEN state which would break earlier tests if ordering were random.
 */
@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ResilientSouthboundClientTest {

    @Autowired
    private ResilientSouthboundClient client;

    @Autowired
    private CircuitBreakerRegistry circuitBreakerRegistry;

    @MockBean
    private RestTemplate restTemplate;

    @BeforeEach
    void resetCircuitBreaker() {
        // Reset CB to CLOSED + clear metrics window before every test
        circuitBreakerRegistry.circuitBreaker("southboundClient").reset();
    }

    // ─────────────────────────────────────────────────────────────────────────
    // UC4 AC1 — Scenario: Connection failures trigger retry and then fallback
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @Order(1)
    void sendCommand_retriesOnNetworkFailure_andInvokesFallbackAfterExhaustion() {
        UUID elementId = UUID.randomUUID();

        // Simulate a network-level IO failure (not an HTTP 4xx) so Resilience4j retries
        when(restTemplate.exchange(any(URI.class), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class)))
                .thenThrow(new ResourceAccessException("Connection Timeout"));

        // Verify CB is CLOSED before starting — a clear guard against state leakage
        assertThat(circuitBreakerRegistry.circuitBreaker("southboundClient").getState())
                .as("CB must be CLOSED before retry test runs")
                .isEqualTo(CircuitBreaker.State.CLOSED);

        boolean result = client.sendCommand(elementId, "192.168.1.5", "APPLY_CONFIG", "ntp server 1.1.1.1");

        // Fallback returns false (DEGRADED_OFFLINE signal to the Saga)
        assertThat(result).isFalse();

        // UC4 AC1: maxAttempts=3, so RestTemplate must have been called exactly 3 times
        verify(restTemplate, times(3))
                .exchange(any(URI.class), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // UC4 AC1 — Scenario: 4xx from simulator is NOT retried (not a transient error)
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @Order(2)
    void sendCommand_returnsFalse_whenSimulatorReturnsFailureBody() {
        UUID elementId = UUID.randomUUID();

        when(restTemplate.exchange(any(URI.class), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class)))
                .thenReturn(ResponseEntity.status(OK).body("FAILURE"));

        boolean result = client.sendCommand(elementId, "192.168.1.5", "APPLY_CONFIG", "ntp server 1.1.1.1");

        assertThat(result).isFalse();
        // No retry needed — simulator responded (just with a FAILURE body)
        verify(restTemplate, times(1))
                .exchange(any(URI.class), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // UC4 AC1 — Scenario: Circuit breaker trips OPEN after sustained failures
    //           and subsequent calls fail-fast without reaching the network
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @Order(99)  // MUST run last — leaves CB in OPEN state
    void circuitBreaker_opensAfterSustainedFailures_andFailsFastSubsequentCalls() {
        UUID elementId = UUID.randomUUID();

        // Every call throws an IO error (maxAttempts=3 retries per call → 3 calls per sendCommand)
        when(restTemplate.exchange(any(URI.class), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class)))
                .thenThrow(new ResourceAccessException("Device unreachable"));

        CircuitBreaker cb = circuitBreakerRegistry.circuitBreaker("southboundClient");

        // minimumNumberOfCalls=5, failureRateThreshold=50%
        // Drive 5 failing calls to hit the minimum window and trigger > 50% failure rate
        // Each sendCommand() = 1 CB-recorded call (CB wraps the entire retry sequence)
        for (int i = 0; i < 5; i++) {
            boolean r = client.sendCommand(elementId, "192.168.1.5", "APPLY_CONFIG", "ntp");
            assertThat(r).isFalse(); // all fail via fallback
        }

        // After 5 failures in a window of 10 with minimum=5, failure rate = 100% > 50% → CB OPENS
        assertThat(cb.getState()).isEqualTo(CircuitBreaker.State.OPEN);

        // UC4 AC1: All subsequent requests must fail-fast instantly
        // Reset the mock counter so we can verify no NEW calls are made
        reset(restTemplate);

        boolean failFastResult = client.sendCommand(elementId, "192.168.1.5", "APPLY_CONFIG", "ntp");
        assertThat(failFastResult).isFalse(); // fallback returns false

        // KEY ASSERTION: RestTemplate must NOT have been called — CB intercepted the call
        verify(restTemplate, never())
                .exchange(any(URI.class), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class));
    }

    // ─────────────────────────────────────────────────────────────────────────
    // UC4 — Verify CB state is observable via getCircuitBreakerState()
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @Order(3)
    void getCircuitBreakerState_returnsClosed_initially() {
        CircuitBreaker.State state = client.getCircuitBreakerState();
        assertThat(state).isEqualTo(CircuitBreaker.State.CLOSED);
    }

    // ─────────────────────────────────────────────────────────────────────────
    // UC4 — Happy path: simulator returns SUCCESS
    // ─────────────────────────────────────────────────────────────────────────

    @Test
    @Order(4)
    void sendCommand_returnsTrue_whenSimulatorRespondsWithSuccess() {
        UUID elementId = UUID.randomUUID();

        when(restTemplate.exchange(any(URI.class), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class)))
                .thenReturn(ResponseEntity.ok("SUCCESS"));

        boolean result = client.sendCommand(elementId, "192.168.1.10", "APPLY_CONFIG", "ntp server 1.1.1.1");

        assertThat(result).isTrue();
        verify(restTemplate, times(1))
                .exchange(any(URI.class), eq(HttpMethod.GET), any(HttpEntity.class), eq(String.class));
    }
}
