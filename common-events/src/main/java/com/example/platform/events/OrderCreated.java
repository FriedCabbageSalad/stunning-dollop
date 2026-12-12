package com.example.platform.events;

import java.util.List;
import java.util.UUID;

public record OrderCreated(UUID eventId, UUID orderId, List<Item> items) {

    public record Item(String productId, int quantity) {
    }
}