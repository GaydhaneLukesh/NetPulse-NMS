package com.netpulse.nms.config;

import org.redisson.Redisson;
import org.redisson.api.RedissonClient;
import org.redisson.config.Config;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RedissonConfig {

    @Value("${redisson.address:redis://127.0.0.1:6379}")
    private String redisAddress;

    @Value("${redisson.pool.min-idle:5}")
    private int connectionMinimumIdleSize;

    @Value("${redisson.pool.size:20}")
    private int connectionPoolSize;

    @Value("${redisson.timeout.connect-ms:10000}")
    private int connectTimeout;

    @Value("${redisson.timeout.response-ms:3000}")
    private int responseTimeout;

    @Value("${redisson.retry.attempts:3}")
    private int retryAttempts;

    @Bean(destroyMethod = "shutdown")
    public RedissonClient redissonClient() {
        Config config = new Config();

        config.useSingleServer()
                .setAddress(redisAddress)
                .setConnectionMinimumIdleSize(connectionMinimumIdleSize)
                .setConnectionPoolSize(connectionPoolSize)
                .setConnectTimeout(connectTimeout)
                .setTimeout(responseTimeout)
                .setRetryAttempts(retryAttempts);

        return Redisson.create(config);
    }
}