package com.example.platform.inventory_service.stock;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReservationService {

    private final StockItemRepository stockRepository;
    private final ReservationRepository reservationRepository;

    public ReservationService(StockItemRepository stockRepository,
                              ReservationRepository reservationRepository) {
        this.stockRepository = stockRepository;
        this.reservationRepository = reservationRepository;
    }

    @Transactional
    public void reserve(UUID orderId, List<ReservationItem> items) {
        if (items == null || items.isEmpty()) {
            throw new IllegalArgumentException("A reservation needs at least one item");
        }

        // Merge duplicates; TreeMap gives a stable, sorted lock order.
        Map<String, Integer> wanted = new TreeMap<>();
        for (ReservationItem item : items) {
            if (item.quantity() <= 0) {
                throw new IllegalArgumentException("Quantity must be positive");
            }
            wanted.merge(item.productId(), item.quantity(), Integer::sum);
        }

        for (Map.Entry<String, Integer> entry : wanted.entrySet()) {
            String productId = entry.getKey();
            StockItem stock = stockRepository.findByIdForUpdate(productId)
                    .orElseThrow(() -> new StockNotFoundException(productId));
            stock.reserve(entry.getValue());
            reservationRepository.saveAndFlush(
                    Reservation.create(orderId, productId, entry.getValue()));
        }
    }

    @Transactional
    public void release(UUID orderId) {
        List<Reservation> active = reservationRepository
                .findByOrderIdAndStatusOrderByProductId(orderId, ReservationStatus.RESERVED);

        for (Reservation reservation : active) {
            StockItem stock = stockRepository.findByIdForUpdate(reservation.getProductId())
                    .orElseThrow(() -> new StockNotFoundException(reservation.getProductId()));
            stock.release(reservation.getQuantity());
            reservation.markReleased();
        }
    }
}