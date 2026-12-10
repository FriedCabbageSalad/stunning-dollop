package com.example.platform.inventory_service.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@Import(ReservationService.class)
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ReservationServiceTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16");

    @Autowired
    ReservationService service;

    @Autowired
    StockItemRepository stockRepository;

    @Autowired
    ReservationRepository reservationRepository;

    @AfterEach
    void cleanUp() {
        reservationRepository.deleteAll();
        stockRepository.deleteAll();
    }

    private int stockOf(String productId) {
        return stockRepository.findById(productId).orElseThrow().getAvailableQuantity();
    }

    @Test
    void reserveReducesStockAndStoresReservations() {
        stockRepository.save(new StockItem("A", 5));
        stockRepository.save(new StockItem("B", 3));
        UUID orderId = UUID.randomUUID();

        service.reserve(orderId, List.of(new ReservationItem("A", 2), new ReservationItem("B", 3)));

        assertThat(stockOf("A")).isEqualTo(3);
        assertThat(stockOf("B")).isZero();
        assertThat(reservationRepository.findByOrderId(orderId))
                .hasSize(2)
                .allSatisfy(r -> assertThat(r.getStatus()).isEqualTo(ReservationStatus.RESERVED));
    }

    @Test
    void reserveIsAllOrNothing() {
        stockRepository.save(new StockItem("A", 5));
        stockRepository.save(new StockItem("B", 1));
        UUID orderId = UUID.randomUUID();

        assertThatThrownBy(() -> service.reserve(orderId,
                List.of(new ReservationItem("A", 2), new ReservationItem("B", 2))))
                .isInstanceOf(InsufficientStockException.class);

        assertThat(stockOf("A")).isEqualTo(5);
        assertThat(stockOf("B")).isEqualTo(1);
        assertThat(reservationRepository.findByOrderId(orderId)).isEmpty();
    }

    @Test
    void unknownProductIsRejectedAndNothingIsReserved() {
        stockRepository.save(new StockItem("A", 5));
        UUID orderId = UUID.randomUUID();

        assertThatThrownBy(() -> service.reserve(orderId,
                List.of(new ReservationItem("A", 1), new ReservationItem("MISSING", 1))))
                .isInstanceOf(StockNotFoundException.class);

        assertThat(stockOf("A")).isEqualTo(5);
        assertThat(reservationRepository.findByOrderId(orderId)).isEmpty();
    }

    @Test
    void sameProductTwiceInOneRequestIsMerged() {
        stockRepository.save(new StockItem("A", 5));
        UUID orderId = UUID.randomUUID();

        service.reserve(orderId, List.of(new ReservationItem("A", 1), new ReservationItem("A", 2)));

        assertThat(stockOf("A")).isEqualTo(2);
        assertThat(reservationRepository.findByOrderId(orderId))
                .hasSize(1)
                .first().extracting(Reservation::getQuantity).isEqualTo(3);
    }

    @Test
    void releaseRestoresStockAndMarksReservationsReleased() {
        stockRepository.save(new StockItem("A", 5));
        UUID orderId = UUID.randomUUID();
        service.reserve(orderId, List.of(new ReservationItem("A", 2)));

        service.release(orderId);

        assertThat(stockOf("A")).isEqualTo(5);
        assertThat(reservationRepository.findByOrderId(orderId))
                .allSatisfy(r -> assertThat(r.getStatus()).isEqualTo(ReservationStatus.RELEASED));
    }

    @Test
    void releasingTwiceIsHarmless() {
        stockRepository.save(new StockItem("A", 5));
        UUID orderId = UUID.randomUUID();
        service.reserve(orderId, List.of(new ReservationItem("A", 2)));

        service.release(orderId);
        service.release(orderId);

        assertThat(stockOf("A")).isEqualTo(5);
    }

    @Test
    void releasingAnUnknownOrderDoesNothing() {
        service.release(UUID.randomUUID());
    }
}