package com.example.platform.order_service.order;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.test.autoconfigure.orm.jpa.TestEntityManager;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class OrderRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    OrderRepository repository;

    @Autowired
    TestEntityManager em;

    @Test
    void savesAndLoadsOrderWithItems() {
        Order order = Order.create("customer-1", List.of(
                new OrderItem("sku-1", 2, new BigDecimal("10.00")),
                new OrderItem("sku-2", 1, new BigDecimal("5.50"))));

        repository.saveAndFlush(order);
        em.clear();

        Order loaded = repository.findById(order.getId()).orElseThrow();

        assertThat(loaded.getStatus()).isEqualTo(OrderStatus.PENDING);
        assertThat(loaded.getTotalAmount()).isEqualByComparingTo("25.50");
        assertThat(loaded.getItems()).hasSize(2);
        assertThat(loaded.getVersion()).isNotNull();
    }

    @Test
    void persistsStatusChange() {
        Order order = Order.create("customer-1",
                List.of(new OrderItem("sku-1", 1, new BigDecimal("1.00"))));
        repository.saveAndFlush(order);

        order.confirm();
        repository.saveAndFlush(order);
        em.clear();

        assertThat(repository.findById(order.getId()).orElseThrow().getStatus())
                .isEqualTo(OrderStatus.CONFIRMED);
    }
}