package com.example.platform.order_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.example.platform.events.OrderCancelled;
import com.example.platform.events.OrderCreated;
import com.example.platform.events.StockRejected;
import com.example.platform.events.StockReserved;
import com.example.platform.events.Topics;
import com.example.platform.order_service.api.CreateOrderRequest;
import com.example.platform.order_service.api.OrderItemRequest;
import com.example.platform.order_service.api.OrderService;
import com.example.platform.order_service.messaging.ProcessedEventRepository;
import com.example.platform.order_service.order.Order;
import com.example.platform.order_service.order.OrderRepository;
import com.example.platform.order_service.order.OrderStatus;
import java.math.BigDecimal;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.config.TopicBuilder;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.kafka.core.KafkaTemplate;

@SpringBootTest
@Import({TestcontainersConfiguration.class, OrderEventsIntegrationTest.TestSupport.class})
class OrderEventsIntegrationTest {

    static class Collector {

        final List<ConsumerRecord<String, Object>> records = new CopyOnWriteArrayList<>();

        @KafkaListener(
                topics = {Topics.ORDERS_CREATED, Topics.ORDERS_CANCELLED},
                groupId = "order-it-collector")
        void on(ConsumerRecord<String, Object> record) {
            records.add(record);
        }

        <T> List<T> valuesFor(UUID orderId, Class<T> type) {
            return records.stream()
                    .filter(r -> orderId.toString().equals(r.key()))
                    .map(ConsumerRecord::value)
                    .filter(type::isInstance)
                    .map(type::cast)
                    .toList();
        }
    }

    @TestConfiguration
    static class TestSupport {

        @Bean
        KafkaAdmin.NewTopics inboundTopics() {
            return new KafkaAdmin.NewTopics(
                    TopicBuilder.name(Topics.INVENTORY_RESERVED).partitions(3).replicas(1).build(),
                    TopicBuilder.name(Topics.INVENTORY_REJECTED).partitions(3).replicas(1).build());
        }

        @Bean
        Collector collector() {
            return new Collector();
        }
    }

    @Autowired
    KafkaTemplate<String, Object> kafka;

    @Autowired
    ProcessedEventRepository processedEvents;

    @Autowired
    OrderService orders;

    @Autowired
    OrderRepository repository;

    @Autowired
    Collector collector;

    @AfterEach
    void cleanUp() {
        repository.deleteAll();
    }

    private Order newOrder() {
        return orders.create(new CreateOrderRequest("c1",
                List.of(new OrderItemRequest("sku-1", 2, new BigDecimal("5.00")))));
    }

    private void awaitStatus(UUID id, OrderStatus expected) {
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(repository.findById(id).orElseThrow().getStatus()).isEqualTo(expected));
    }

    @Test
    void creatingAnOrderPublishesOrderCreatedKeyedByOrderId() {
        Order order = newOrder();

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            List<OrderCreated> events = collector.valuesFor(order.getId(), OrderCreated.class);
            assertThat(events).hasSize(1);
            assertThat(events.get(0).items()).containsExactly(new OrderCreated.Item("sku-1", 2));
        });
    }

    @Test
    void cancellingAnOrderPublishesOrderCancelled() {
        Order order = newOrder();

        orders.cancel(order.getId());

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(collector.valuesFor(order.getId(), OrderCancelled.class)).hasSize(1));
    }

    @Test
    void stockReservedConfirmsThePendingOrder() throws Exception {
        Order order = newOrder();

        kafka.send(Topics.INVENTORY_RESERVED, order.getId().toString(),
                new StockReserved(UUID.randomUUID(), order.getId())).get();

        awaitStatus(order.getId(), OrderStatus.CONFIRMED);
    }

    @Test
    void stockRejectedCancelsThePendingOrder() throws Exception {
        Order order = newOrder();

        kafka.send(Topics.INVENTORY_REJECTED, order.getId().toString(),
                new StockRejected(UUID.randomUUID(), order.getId(), "no stock")).get();

        awaitStatus(order.getId(), OrderStatus.CANCELLED);
    }

    @Test
    void lateStockReservedForACancelledOrderIsIgnored() throws Exception {
        Order cancelled = newOrder();
        orders.cancel(cancelled.getId());
        kafka.send(Topics.INVENTORY_RESERVED, cancelled.getId().toString(),
                new StockReserved(UUID.randomUUID(), cancelled.getId())).get();

        Order other = newOrder();
        kafka.send(Topics.INVENTORY_RESERVED, other.getId().toString(),
                new StockReserved(UUID.randomUUID(), other.getId())).get();
        awaitStatus(other.getId(), OrderStatus.CONFIRMED);

        assertThat(repository.findById(cancelled.getId()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    void handlingAnEventRecordsItAsProcessed() {
        Order order = newOrder();
        UUID eventId = UUID.randomUUID();

        orders.confirm(eventId, order.getId());

        assertThat(processedEvents.existsById(eventId)).isTrue();
        assertThat(repository.findById(order.getId()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.CONFIRMED);
    }
}