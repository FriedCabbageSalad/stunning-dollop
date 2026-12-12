package com.example.platform.events;

import java.util.UUID;

public record OrderCancelled(UUID eventId, UUID orderId) {
}