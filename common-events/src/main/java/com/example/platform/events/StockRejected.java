package com.example.platform.events;

import java.util.UUID;

public record StockRejected(UUID eventId, UUID orderId, String reason) {
}