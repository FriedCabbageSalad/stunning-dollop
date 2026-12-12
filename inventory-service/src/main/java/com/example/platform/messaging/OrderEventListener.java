package com.example.platform.inventory_service.messaging;

import com.example.platform.events.OrderCancelled;
import com.example.platform.events.OrderCreated;
import com.example.platform.events.StockRejected;
import com.example.platform.events.StockReserved;
import com.example.platform.events.Topics;
import com.example.platform.inventory_service.stock.InsufficientStockException;
import com.example.platform.inventory_service.stock.ReservationItem;
import com.example.platform.inventory_service.stock.ReservationService;
import com.example.platform.inventory_service.stock.StockNotFoundException;
import java.util.UUID;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

@Component
public class OrderEventListener {

    private final ReservationService reservations;
    private final KafkaTemplate<String, Object> kafka;

    public OrderEventListener(ReservationService reservations, KafkaTemplate<String, Object> kafka) {
        this.reservations = reservations;
        this.kafka = kafka;
    }

    @KafkaListener(topics = Topics.ORDERS_CREATED)
    void onOrderCreated(OrderCreated event) {
        String key = event.orderId().toString();
        try {
            reservations.reserve(event.orderId(), event.items().stream()
                    .map(i -> new ReservationItem(i.productId(), i.quantity()))
                    .toList());
            kafka.send(Topics.INVENTORY_RESERVED, key,
                    new StockReserved(UUID.randomUUID(), event.orderId()));
        } catch (InsufficientStockException | StockNotFoundException e) {
            kafka.send(Topics.INVENTORY_REJECTED, key,
                    new StockRejected(UUID.randomUUID(), event.orderId(), e.getMessage()));
        }
    }

    @KafkaListener(topics = Topics.ORDERS_CANCELLED)
    void onOrderCancelled(OrderCancelled event) {
        reservations.release(event.orderId());
    }
}