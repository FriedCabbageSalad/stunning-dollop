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
import com.example.platform.inventory_service.messaging.OrderEventProcessor;
import com.example.platform.inventory_service.messaging.ProcessingResult;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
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
    OrderEventProcessor processor;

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
    
    @Test
    void duplicateOrderCreatedIsAppliedOnce() {
        stockRepository.save(new StockItem("A", 5));
        UUID orderId = UUID.randomUUID();
        OrderCreated event = new OrderCreated(UUID.randomUUID(), orderId,
                List.of(new OrderCreated.Item("A", 2)));

        assertThat(processor.onOrderCreated(event).status())
                .isEqualTo(ProcessingResult.Status.RESERVED);
        assertThat(processor.onOrderCreated(event).status())
                .isEqualTo(ProcessingResult.Status.DUPLICATE);

        assertThat(stockRepository.findById("A").orElseThrow().getAvailableQuantity()).isEqualTo(3);
        assertThat(reservationRepository.findByOrderId(orderId)).hasSize(1);
    }

    @Test
    void redeliveredRejectionIsNotReevaluatedAgainstNewStock() {
        stockRepository.save(new StockItem("A", 1));
        UUID orderId = UUID.randomUUID();
        OrderCreated event = new OrderCreated(UUID.randomUUID(), orderId,
                List.of(new OrderCreated.Item("A", 5)));

        assertThat(processor.onOrderCreated(event).status())
                .isEqualTo(ProcessingResult.Status.REJECTED);

        StockItem restocked = stockRepository.findById("A").orElseThrow();
        restocked.setAvailableQuantity(100);
        stockRepository.save(restocked);

        assertThat(processor.onOrderCreated(event).status())
                .isEqualTo(ProcessingResult.Status.DUPLICATE);
        assertThat(reservationRepository.findByOrderId(orderId)).isEmpty();
        assertThat(stockRepository.findById("A").orElseThrow().getAvailableQuantity()).isEqualTo(100);
    }

    @Test
    void orderCancelledBeforeItsReservationIsNeverReserved() {
        stockRepository.save(new StockItem("A", 5));
        UUID orderId = UUID.randomUUID();

        processor.onOrderCancelled(new OrderCancelled(UUID.randomUUID(), orderId));
        ProcessingResult result = processor.onOrderCreated(new OrderCreated(UUID.randomUUID(), orderId,
                List.of(new OrderCreated.Item("A", 2))));

        assertThat(result.status()).isEqualTo(ProcessingResult.Status.IGNORED);
        assertThat(reservationRepository.findByOrderId(orderId)).isEmpty();
        assertThat(stockRepository.findById("A").orElseThrow().getAvailableQuantity()).isEqualTo(5);
    }

    @Test
    void malformedMessageGoesToDeadLetterTopicAndLaterMessagesStillProcess() throws Exception {
        stockRepository.save(new StockItem("A", 5));

        Map<String, Object> producerProps =
                new HashMap<>(kafka.getProducerFactory().getConfigurationProperties());
        Object bootstrapServers = producerProps.get(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG);

        KafkaTemplate<String, String> rawTemplate = new KafkaTemplate<>(
                new DefaultKafkaProducerFactory<>(producerProps,
                        new StringSerializer(), new StringSerializer()));
        rawTemplate.send(Topics.ORDERS_CREATED, "poison", "{this is not json").get();

        UUID orderId = UUID.randomUUID();
        publishOrderCreated(orderId, "A", 1);
        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(collector.valuesFor(orderId, StockReserved.class)).hasSize(1));

        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapServers);
        props.put(ConsumerConfig.GROUP_ID_CONFIG, "dlt-reader-" + UUID.randomUUID());
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);

        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(props)) {
            consumer.subscribe(List.of(Topics.ORDERS_CREATED + ".DLT"));
            List<String> values = new ArrayList<>();
            await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
                consumer.poll(Duration.ofMillis(500)).forEach(r -> values.add(r.value()));
                assertThat(values).anyMatch(v -> v.contains("this is not json"));
            });
        }
    }
}