package com.netpulse.nms.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Configuration
public class ExecutorConfig {

    @Bean
    public Executor discoveryJobExecutor(
            @Value("${netpulse.discovery.executors.job.pool-size:4}") int poolSize
    ) {
        return Executors.newFixedThreadPool(poolSize);
    }

    @Bean
    public Executor deviceProbeExecutor(
            @Value("${netpulse.discovery.executors.probe.pool-size:20}") int poolSize
    ) {
        return Executors.newFixedThreadPool(poolSize);
    }
}