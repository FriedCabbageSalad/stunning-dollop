package com.example.platform.inventory_service.stock;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "reservations")
public class Reservation {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false)
    private UUID orderId;

    @Column(nullable = false)
    private String productId;

    @Column(nullable = false)
    private int quantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReservationStatus status;

    @Column(nullable = false)
    private Instant createdAt;

    protected Reservation() {
    }

    public static Reservation create(UUID orderId, String productId, int quantity) {
        Reservation r = new Reservation();
        r.orderId = orderId;
        r.productId = productId;
        r.quantity = quantity;
        r.status = ReservationStatus.RESERVED;
        r.createdAt = Instant.now();
        return r;
    }

    public void markReleased() {
        this.status = ReservationStatus.RELEASED;
    }

    public UUID getId() { return id; }
    public UUID getOrderId() { return orderId; }
    public String getProductId() { return productId; }
    public int getQuantity() { return quantity; }
    public ReservationStatus getStatus() { return status; }
    public Instant getCreatedAt() { return createdAt; }
}