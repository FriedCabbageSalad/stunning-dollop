package com.example.platform.inventory_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import com.example.platform.events.OrderCancelled;
import com.example.platform.events.OrderCreated;
import com.example.platform.events.StockRejected;
import com.example.platform.events.StockReserved;
import com.example.platform.events.Topics;
import com.example.platform.inventory_service.stock.ReservationRepository;
import com.example.platform.inventory_service.stock.ReservationStatus;
import com.example.platform.inventory_service.stock.StockItem;
import com.example.platform.inventory_service.stock.StockItemRepository;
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
@Import({TestcontainersConfiguration.class, InventoryEventsIntegrationTest.TestSupport.class})
class InventoryEventsIntegrationTest {

    static class Collector {

        final List<ConsumerRecord<String, Object>> records = new CopyOnWriteArrayList<>();

        @KafkaListener(
                topics = {Topics.INVENTORY_RESERVED, Topics.INVENTORY_REJECTED},
                groupId = "inventory-it-collector")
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
                    TopicBuilder.name(Topics.ORDERS_CREATED).partitions(3).replicas(1).build(),
                    TopicBuilder.name(Topics.ORDERS_CANCELLED).partitions(3).replicas(1).build());
        }

        @Bean
        Collector collector() {
            return new Collector();
        }
    }

    @Autowired
    KafkaTemplate<String, Object> kafka;

    @Autowired
    StockItemRepository stockRepository;

    @Autowired
    ReservationRepository reservationRepository;

    @Autowired
    Collector collector;

    @AfterEach
    void cleanUp() {
        reservationRepository.deleteAll();
        stockRepository.deleteAll();
    }

    private void publishOrderCreated(UUID orderId, String productId, int quantity) throws Exception {
        kafka.send(Topics.ORDERS_CREATED, orderId.toString(),
                new OrderCreated(UUID.randomUUID(), orderId,
                        List.of(new OrderCreated.Item(productId, quantity)))).get();
    }

    private void awaitStock(String productId, int expected) {
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(stockRepository.findById(productId).orElseThrow().getAvailableQuantity())
                        .isEqualTo(expected));
    }

    @Test
    void orderCreatedReservesStockAndPublishesStockReserved() throws Exception {
        stockRepository.save(new StockItem("A", 5));
        UUID orderId = UUID.randomUUID();

        publishOrderCreated(orderId, "A", 2);

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(collector.valuesFor(orderId, StockReserved.class)).hasSize(1));
        awaitStock("A", 3);
        assertThat(reservationRepository.findByOrderId(orderId))
                .hasSize(1)
                .allSatisfy(r -> assertThat(r.getStatus()).isEqualTo(ReservationStatus.RESERVED));
    }

    @Test
    void lowStockPublishesStockRejectedAndChangesNothing() throws Exception {
        stockRepository.save(new StockItem("A", 1));
        UUID orderId = UUID.randomUUID();

        publishOrderCreated(orderId, "A", 5);

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(collector.valuesFor(orderId, StockRejected.class)).hasSize(1));
        assertThat(collector.valuesFor(orderId, StockRejected.class).get(0).reason())
                .contains("Insufficient stock");
        assertThat(collector.valuesFor(orderId, StockReserved.class)).isEmpty();
        assertThat(stockRepository.findById("A").orElseThrow().getAvailableQuantity()).isEqualTo(1);
        assertThat(reservationRepository.findByOrderId(orderId)).isEmpty();
    }

    @Test
    void unknownProductPublishesStockRejected() throws Exception {
        UUID orderId = UUID.randomUUID();

        publishOrderCreated(orderId, "NO-SUCH-PRODUCT", 1);

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(collector.valuesFor(orderId, StockRejected.class)).hasSize(1));
    }

    @Test
    void orderCancelledReleasesReservedStock() throws Exception {
        stockRepository.save(new StockItem("A", 5));
        UUID orderId = UUID.randomUUID();
        publishOrderCreated(orderId, "A", 2);
        awaitStock("A", 3);

        kafka.send(Topics.ORDERS_CANCELLED, orderId.toString(),
                new OrderCancelled(UUID.randomUUID(), orderId)).get();

        awaitStock("A", 5);
        assertThat(reservationRepository.findByOrderId(orderId))
                .allSatisfy(r -> assertThat(r.getStatus()).isEqualTo(ReservationStatus.RELEASED));
    }
}