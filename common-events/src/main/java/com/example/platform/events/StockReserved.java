package com.example.platform.events;

import java.util.UUID;

public record StockReserved(UUID eventId, UUID orderId) {
}