package com.example.platform.inventory_service.messaging;

import com.example.platform.events.OrderCancelled;
import com.example.platform.events.OrderCreated;
import com.example.platform.inventory_service.stock.InsufficientStockException;
import com.example.platform.inventory_service.stock.ReservationItem;
import com.example.platform.inventory_service.stock.ReservationService;
import com.example.platform.inventory_service.stock.StockNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@Service
public class OrderEventProcessor {

    private final TransactionTemplate tx;
    private final ProcessedEventRepository processed;
    private final CancelledOrderRepository cancelled;
    private final ReservationService reservations;

    public OrderEventProcessor(PlatformTransactionManager transactionManager,
                               ProcessedEventRepository processed,
                               CancelledOrderRepository cancelled,
                               ReservationService reservations) {
        this.tx = new TransactionTemplate(transactionManager);
        this.processed = processed;
        this.cancelled = cancelled;
        this.reservations = reservations;
    }

    public ProcessingResult onOrderCreated(OrderCreated event) {
        try {
            return tx.execute(status -> {
                processed.lockOrder(event.orderId().toString());
                if (processed.insertIfAbsent(event.eventId()) == 0) {
                    return ProcessingResult.duplicate();
                }
                if (cancelled.existsById(event.orderId())) {
                    return ProcessingResult.ignored("order was cancelled before stock was reserved");
                }
                reservations.reserve(event.orderId(), event.items().stream()
                        .map(i -> new ReservationItem(i.productId(), i.quantity()))
                        .toList());
                return ProcessingResult.reserved();
            });
        } catch (InsufficientStockException | StockNotFoundException e) {
            // The failed reservation rolled everything back, including the dedupe row.
            // Record the event now so a redelivery is not re-evaluated against new stock levels.
            tx.executeWithoutResult(status -> processed.insertIfAbsent(event.eventId()));
            return ProcessingResult.rejected(e.getMessage());
        }
    }

    public void onOrderCancelled(OrderCancelled event) {
        tx.executeWithoutResult(status -> {
            processed.lockOrder(event.orderId().toString());
            if (processed.insertIfAbsent(event.eventId()) == 0) {
                return;
            }
            cancelled.insertIfAbsent(event.orderId());
            reservations.release(event.orderId());
        });
    }
}