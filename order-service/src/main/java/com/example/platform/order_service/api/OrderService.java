package com.example.platform.order_service.api;

import com.example.platform.events.OrderCancelled;
import com.example.platform.events.OrderCreated;
import com.example.platform.events.Topics;
import com.example.platform.order_service.messaging.OrderEventPublisher;
import com.example.platform.order_service.messaging.ProcessedEventRepository;
import com.example.platform.order_service.order.Order;
import com.example.platform.order_service.order.OrderItem;
import com.example.platform.order_service.order.OrderRepository;
import com.example.platform.order_service.order.OrderStatus;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private static final Logger log = LoggerFactory.getLogger(OrderService.class);

    private final OrderRepository repository;
    private final OrderEventPublisher events;
    private final ProcessedEventRepository processedEvents;

    public OrderService(OrderRepository repository,
                        OrderEventPublisher events,
                        ProcessedEventRepository processedEvents) {
        this.repository = repository;
        this.events = events;
        this.processedEvents = processedEvents;
    }

    @Transactional
    public Order create(CreateOrderRequest request) {
        var items = request.items().stream()
                .map(i -> new OrderItem(i.productId(), i.quantity(), i.unitPrice()))
                .toList();
        Order order = repository.save(Order.create(request.customerId(), items));

        events.publishAfterCommit(Topics.ORDERS_CREATED, order.getId(),
                new OrderCreated(UUID.randomUUID(), order.getId(),
                        order.getItems().stream()
                                .map(i -> new OrderCreated.Item(i.productId(), i.quantity()))
                                .toList()));
        return order;
    }

    @Transactional(readOnly = true)
    public Order get(UUID id) {
        return repository.findById(id).orElseThrow(() -> new OrderNotFoundException(id));
    }

    @Transactional
    public Order cancel(UUID id) {
        Order order = get(id);
        order.cancel();
        events.publishAfterCommit(Topics.ORDERS_CANCELLED, id,
                new OrderCancelled(UUID.randomUUID(), id));
        return order;
    }

    @Transactional
    public void confirm(UUID eventId, UUID orderId) {
        if (processedEvents.insertIfAbsent(eventId) == 0) {
            log.info("Event {} already processed, skipping", eventId);
            return;
        }
        Order order = get(orderId);
        if (order.getStatus() != OrderStatus.PENDING) {
            log.info("Ignoring confirmation for order {} in status {}", orderId, order.getStatus());
            return;
        }
        order.confirm();
    }

    @Transactional
    public void reject(UUID eventId, UUID orderId) {
        if (processedEvents.insertIfAbsent(eventId) == 0) {
            log.info("Event {} already processed, skipping", eventId);
            return;
        }
        Order order = get(orderId);
        if (order.getStatus() != OrderStatus.PENDING) {
            log.info("Ignoring rejection for order {} in status {}", orderId, order.getStatus());
            return;
        }
        order.cancel();
    }
}