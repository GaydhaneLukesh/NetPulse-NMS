package com.netpulse.nms.saga.service;

import io.github.resilience4j.circuitbreaker.annotation.CircuitBreaker;
import io.github.resilience4j.retry.annotation.Retry;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ResilientSouthboundClient {

    private final RestTemplate restTemplate;

    @CircuitBreaker(name = "southboundClient")
    @Retry(name = "southboundClient", fallbackMethod = "handleFallback")
    public boolean sendCommand(UUID elementId, String ipAddress, String command, String payload) {
        String url = "http://localhost:8083/api/v1/simulator/apply?elementId=" + elementId 
                + "&command=" + command 
                + "&payload=" + payload;
        
        log.info("Pushing outbound payload to mock switch [{}]: URL: {}", ipAddress, url);
        String response = restTemplate.getForObject(url, String.class);
        return "SUCCESS".equalsIgnoreCase(response);
    }

    public boolean handleFallback(UUID elementId, String ipAddress, String command, String payload, Throwable ex) {
        log.warn("Circuit OPEN / Call Failed to target [{}]. Executing recovery fallback. Reason: {}", ipAddress, ex.getMessage());
        return false; // Returns failure immediately to allow Saga to coordinate compensating rollback
    }
}
