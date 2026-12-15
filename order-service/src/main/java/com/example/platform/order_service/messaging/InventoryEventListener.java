package com.example.platform.order_service.messaging;

import com.example.platform.events.StockRejected;
import com.example.platform.events.StockReserved;
import com.example.platform.events.Topics;
import com.example.platform.order_service.api.OrderService;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Component
public class InventoryEventListener {

    private final OrderService orders;

    public InventoryEventListener(OrderService orders) {
        this.orders = orders;
    }

    @KafkaListener(topics = Topics.INVENTORY_RESERVED)
    void onReserved(StockReserved event) {
        orders.confirm(event.eventId(), event.orderId());
    }

    @KafkaListener(topics = Topics.INVENTORY_REJECTED)
    void onRejected(StockRejected event) {
        orders.reject(event.eventId(), event.orderId());
    }
}