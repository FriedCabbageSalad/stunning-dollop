package com.example.platform.order_service.messaging;

import com.example.platform.events.Topics;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

@Configuration
public class OrderTopicConfig {

    @Bean
    KafkaAdmin.NewTopics orderTopics() {
        return new KafkaAdmin.NewTopics(
                TopicBuilder.name(Topics.ORDERS_CREATED).partitions(3).replicas(1).build(),
                TopicBuilder.name(Topics.ORDERS_CANCELLED).partitions(3).replicas(1).build());
    }
}