package com.example.platform.inventory_service.stock;

public class StockNotFoundException extends RuntimeException {

    public StockNotFoundException(String productId) {
        super("No stock record for product " + productId);
    }
}