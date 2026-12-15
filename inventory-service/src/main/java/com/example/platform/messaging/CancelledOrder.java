package com.example.platform.inventory_service.messaging;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "cancelled_orders")
public class CancelledOrder {

    @Id
    private UUID orderId;

    private Instant cancelledAt;

    protected CancelledOrder() {
    }
}