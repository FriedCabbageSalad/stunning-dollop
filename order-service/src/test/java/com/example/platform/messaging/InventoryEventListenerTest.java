package com.example.platform.order_service.messaging;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.example.platform.events.StockRejected;
import com.example.platform.events.StockReserved;
import com.example.platform.order_service.api.OrderService;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class InventoryEventListenerTest {

    private final OrderService orders = mock(OrderService.class);
    private final InventoryEventListener listener = new InventoryEventListener(orders);

    @Test
    void reservedEventConfirmsTheOrder() {
        UUID eventId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();

        listener.onReserved(new StockReserved(eventId, orderId));

        verify(orders).confirm(eventId, orderId);
    }

    @Test
    void rejectedEventCancelsTheOrder() {
        UUID eventId = UUID.randomUUID();
        UUID orderId = UUID.randomUUID();

        listener.onRejected(new StockRejected(eventId, orderId, "no stock"));

        verify(orders).reject(eventId, orderId);
    }
}