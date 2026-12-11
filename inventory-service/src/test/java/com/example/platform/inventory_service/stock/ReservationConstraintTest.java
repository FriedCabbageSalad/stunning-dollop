package com.example.platform.inventory_service.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataIntegrityViolationException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ReservationConstraintTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    StockItemRepository stockRepository;

    @Autowired
    ReservationRepository reservationRepository;

    @Test
    void secondReservationForSameOrderAndProductIsRejected() {
        stockRepository.saveAndFlush(new StockItem("A", 5));
        UUID orderId = UUID.randomUUID();
        reservationRepository.saveAndFlush(Reservation.create(orderId, "A", 1));

        assertThatThrownBy(() ->
                reservationRepository.saveAndFlush(Reservation.create(orderId, "A", 1)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void sameOrderCanReserveDifferentProducts() {
        stockRepository.saveAndFlush(new StockItem("A", 5));
        stockRepository.saveAndFlush(new StockItem("B", 5));
        UUID orderId = UUID.randomUUID();

        reservationRepository.saveAndFlush(Reservation.create(orderId, "A", 1));
        reservationRepository.saveAndFlush(Reservation.create(orderId, "B", 1));

        assertThat(reservationRepository.findByOrderId(orderId)).hasSize(2);
    }

    @Test
    void differentOrdersCanReserveTheSameProduct() {
        stockRepository.saveAndFlush(new StockItem("A", 5));

        reservationRepository.saveAndFlush(Reservation.create(UUID.randomUUID(), "A", 1));
        reservationRepository.saveAndFlush(Reservation.create(UUID.randomUUID(), "A", 1));

        assertThat(reservationRepository.findAll()).hasSize(2);
    }
}