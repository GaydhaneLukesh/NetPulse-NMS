package com.netpulse.nms.saga.config;

import org.springframework.boot.web.client.RestTemplateBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.client.RestTemplate;

import java.time.Duration;

@Configuration
public class AppConfig {

    /**
     * Shared RestTemplate with explicit connect/read timeouts.
     * Used by both {@code ResilientSouthboundClient} and {@code KafkaSagaOrchestrator}.
     *
     * Connect timeout: 2 s — fail quickly if the target host is unreachable.
     * Read timeout:    5 s — give the simulator service time to respond, but don't block
     *                        threads indefinitely (which was the original UC4 problem).
     *
     * Resilience4j's @Retry + @CircuitBreaker sit above this client, so the 5 s read
     * timeout acts as a hard backstop for each individual attempt.
     */
    @Bean
    public RestTemplate restTemplate(RestTemplateBuilder builder) {
        return builder
                .connectTimeout(Duration.ofSeconds(2))
                .readTimeout(Duration.ofSeconds(5))
                .build();
    }
}
