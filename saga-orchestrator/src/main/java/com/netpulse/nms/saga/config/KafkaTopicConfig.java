package com.netpulse.nms.saga.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopicConfig {

    @Bean
    public NewTopic configCommandsTopic() {
        return TopicBuilder.name("config-commands")
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic configAcknowledgementsTopic() {
        return TopicBuilder.name("config-acknowledgements")
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic configRollbacksTopic() {
        return TopicBuilder.name("config-rollbacks")
                .partitions(3)
                .replicas(1)
                .build();
    }

    @Bean
    public NewTopic neStatusEventsTopic() {
        return TopicBuilder.name("ne-status-events")
                .partitions(3)
                .replicas(1)
                .build();
    }
}
