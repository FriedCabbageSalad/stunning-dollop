package com.example.platform.inventory_service.messaging;

import com.example.platform.events.OrderCancelled;
import com.example.platform.events.OrderCreated;
import com.example.platform.events.StockRejected;
import com.example.platform.events.StockReserved;
import com.example.platform.events.Topics;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class OrderEventListener {

    private static final Logger log = LoggerFactory.getLogger(OrderEventListener.class);

    private final OrderEventProcessor processor;
    private final KafkaTemplate<String, Object> kafka;

    public OrderEventListener(OrderEventProcessor processor, KafkaTemplate<String, Object> kafka) {
        this.processor = processor;
        this.kafka = kafka;
    }

    @KafkaListener(topics = Topics.ORDERS_CREATED)
    void onOrderCreated(OrderCreated event) {
        ProcessingResult result = processor.onOrderCreated(event);
        String key = event.orderId().toString();
        switch (result.status()) {
            case RESERVED -> kafka.send(Topics.INVENTORY_RESERVED, key,
                    new StockReserved(UUID.randomUUID(), event.orderId()));
            case REJECTED -> kafka.send(Topics.INVENTORY_REJECTED, key,
                    new StockRejected(UUID.randomUUID(), event.orderId(), result.reason()));
            case DUPLICATE, IGNORED -> log.info("OrderCreated {} not processed: {} {}",
                    event.eventId(), result.status(), result.reason());
        }
    }

    @KafkaListener(topics = Topics.ORDERS_CANCELLED)
    void onOrderCancelled(OrderCancelled event) {
        processor.onOrderCancelled(event);
    }
}