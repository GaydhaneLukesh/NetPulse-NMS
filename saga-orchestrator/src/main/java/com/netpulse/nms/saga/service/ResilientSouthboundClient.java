package com.netpulse.nms.saga.service;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResilientSouthboundClient {

    private final RestTemplate restTemplate;

    @CircuitBreaker(name = "southboundClient")
    @Retry(name = "southboundClient", fallbackMethod = "handleFallback")
    public boolean sendCommand(UUID elementId, String ipAddress, String command, String payload) {
        URI uri = UriComponentsBuilder
                .fromHttpUrl("http://localhost:8083/api/v1/simulator/apply")
                .queryParam("elementId", elementId)
                .queryParam("command", command)
                .queryParam("payload", payload)
                .build()
                .encode()
                .toUri();

        log.info("Pushing outbound payload to mock switch [{}]: URL: {}", ipAddress, uri);

        ResponseEntity<String> response = restTemplate.exchange(
                uri,
                HttpMethod.GET,
                HttpEntity.EMPTY,
                String.class
        );

        return response.getStatusCode().is2xxSuccessful()
                && "SUCCESS".equalsIgnoreCase(response.getBody());
    }

    public boolean handleFallback(UUID elementId, String ipAddress, String command, String payload, Throwable ex) {
        log.warn("Circuit OPEN / Call Failed to target [{}]. Executing recovery fallback. Reason: {}", ipAddress, ex.getMessage());
        return false; // Returns failure immediately to allow Saga to coordinate compensating rollback
    }
}
