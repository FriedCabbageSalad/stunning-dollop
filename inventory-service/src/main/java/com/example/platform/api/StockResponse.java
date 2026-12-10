package com.example.platform.inventory_service.api;

import com.example.platform.inventory_service.stock.StockItem;

public record StockResponse(String productId, int availableQuantity) {

    public static StockResponse from(StockItem item) {
        return new StockResponse(item.getProductId(), item.getAvailableQuantity());
    }
}