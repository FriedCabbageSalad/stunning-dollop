package com.example.platform.inventory_service.messaging;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.ByteArraySerializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;

@Configuration
public class KafkaErrorHandlingConfig {

    @Bean
    DefaultErrorHandler kafkaErrorHandler(KafkaTemplate<String, Object> template) {
        // Reuse the connection settings of the auto-configured template (this includes the
        // Testcontainers broker in tests). Malformed messages arrive as raw bytes, which the
        // JSON template cannot re-send, so the dead-letter publisher gets a byte[] template too.
        Map<String, Object> producerProps =
                new HashMap<>(template.getProducerFactory().getConfigurationProperties());
        KafkaTemplate<String, byte[]> bytesTemplate = new KafkaTemplate<>(
                new DefaultKafkaProducerFactory<>(producerProps,
                        new StringSerializer(), new ByteArraySerializer()));

        Map<Class<?>, KafkaOperations<?, ?>> templates = new LinkedHashMap<>();
        templates.put(byte[].class, bytesTemplate);
        templates.put(Object.class, template);

        // Partition -1 lets Kafka pick one; the .DLT topic may have fewer partitions than the source.
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(templates,
                (record, ex) -> new TopicPartition(record.topic() + ".DLT", -1));

        // 2 retries after the first failure = 3 attempts, 1 second apart
        return new DefaultErrorHandler(recoverer, new FixedBackOff(1000L, 2L));
    }
}