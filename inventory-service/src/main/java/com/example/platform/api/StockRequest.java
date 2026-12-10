package com.example.platform.inventory_service.api;

import jakarta.validation.constraints.PositiveOrZero;

public record StockRequest(@PositiveOrZero int availableQuantity) {
}