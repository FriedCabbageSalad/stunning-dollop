package com.example.platform.inventory_service.stock;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.RepeatedTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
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
class ReservationConcurrencyTest {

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

    /** Runs all tasks at the same moment and waits for them to finish. */
    private void runInParallel(List<Callable<Void>> tasks) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch start = new CountDownLatch(1);

        for (Callable<Void> task : tasks) {
            pool.submit(() -> {
                ready.countDown();
                start.await();
                return task.call();
            });
        }

        assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
        start.countDown();
        pool.shutdown();
        assertThat(pool.awaitTermination(60, TimeUnit.SECONDS))
                .as("all reservations finished (no deadlock)").isTrue();
    }

    @RepeatedTest(10)
    void fiftyParallelReservationsAgainstTenUnits() throws Exception {
        stockRepository.save(new StockItem("A", 10));
        AtomicInteger succeeded = new AtomicInteger();
        AtomicInteger insufficient = new AtomicInteger();
        ConcurrentLinkedQueue<Throwable> unexpected = new ConcurrentLinkedQueue<>();

        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            tasks.add(() -> {
                try {
                    service.reserve(UUID.randomUUID(), List.of(new ReservationItem("A", 1)));
                    succeeded.incrementAndGet();
                } catch (InsufficientStockException e) {
                    insufficient.incrementAndGet();
                } catch (Throwable t) {
                    unexpected.add(t);
                }
                return null;
            });
        }

        runInParallel(tasks);

        assertThat(unexpected).isEmpty();
        assertThat(succeeded.get()).isEqualTo(10);
        assertThat(insufficient.get()).isEqualTo(40);
        assertThat(stockRepository.findById("A").orElseThrow().getAvailableQuantity()).isZero();
        assertThat(reservationRepository.findAll()).hasSize(10);
    }

    @Test
    void opposingProductOrdersDoNotDeadlock() throws Exception {
        stockRepository.save(new StockItem("A", 100));
        stockRepository.save(new StockItem("B", 100));
        ConcurrentLinkedQueue<Throwable> unexpected = new ConcurrentLinkedQueue<>();

        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < 20; i++) {
            boolean aFirst = i % 2 == 0;
            List<ReservationItem> items = aFirst
                    ? List.of(new ReservationItem("A", 1), new ReservationItem("B", 1))
                    : List.of(new ReservationItem("B", 1), new ReservationItem("A", 1));
            tasks.add(() -> {
                try {
                    service.reserve(UUID.randomUUID(), items);
                } catch (Throwable t) {
                    unexpected.add(t);
                }
                return null;
            });
        }

        runInParallel(tasks);

        assertThat(unexpected).isEmpty();
        assertThat(stockRepository.findById("A").orElseThrow().getAvailableQuantity()).isEqualTo(80);
        assertThat(stockRepository.findById("B").orElseThrow().getAvailableQuantity()).isEqualTo(80);
    }

    @Test
    void sameOrderReservedTwiceInParallelIsAppliedOnlyOnce() throws Exception {
        stockRepository.save(new StockItem("A", 10));
        UUID orderId = UUID.randomUUID();
        AtomicInteger succeeded = new AtomicInteger();
        ConcurrentLinkedQueue<Throwable> failures = new ConcurrentLinkedQueue<>();

        List<Callable<Void>> tasks = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            tasks.add(() -> {
                try {
                    service.reserve(orderId, List.of(new ReservationItem("A", 3)));
                    succeeded.incrementAndGet();
                } catch (Throwable t) {
                    failures.add(t);
                }
                return null;
            });
        }

        runInParallel(tasks);

        assertThat(succeeded.get()).isEqualTo(1);
        assertThat(failures).hasSize(1);
        assertThat(failures.peek()).isInstanceOf(DataIntegrityViolationException.class);
        assertThat(stockRepository.findById("A").orElseThrow().getAvailableQuantity()).isEqualTo(7);
        assertThat(reservationRepository.findByOrderId(orderId)).hasSize(1);
    }
}