package com.netpulse.nms.saga.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.web.client.RestTemplate;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@SpringBootTest
class ResilientSouthboundClientTest {

    @Autowired
    private ResilientSouthboundClient client;

    @MockBean
    private RestTemplate restTemplate;

    @Test
    void sendCommandRetriesOnFailureAndCallsFallback() {
        UUID elementId = UUID.randomUUID();
        String ip = "192.168.1.5";
        String command = "APPLY_CONFIG";
        String payload = "ntp server 1.1.1.1";

        // Mock restTemplate to throw exception on call
        when(restTemplate.getForObject(anyString(), eq(String.class)))
                .thenThrow(new RuntimeException("Connection Timeout"));

        boolean result = client.sendCommand(elementId, ip, command, payload);

        // Verify that result is false (returned by fallback)
        assertThat(result).isFalse();

        // Verify that restTemplate was called 3 times due to retry maxAttempts=3
        verify(restTemplate, times(3)).getForObject(anyString(), eq(String.class));
    }
}
