package com.example.platform.inventory_service.messaging;

import com.example.platform.events.Topics;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;

@Configuration
public class InventoryTopicConfig {

    @Bean
    KafkaAdmin.NewTopics inventoryTopics() {
        return new KafkaAdmin.NewTopics(
                TopicBuilder.name(Topics.INVENTORY_RESERVED).partitions(3).replicas(1).build(),
                TopicBuilder.name(Topics.INVENTORY_REJECTED).partitions(3).replicas(1).build());
    }
}