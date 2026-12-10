package com.example.platform.inventory_service.stock;

public class InsufficientStockException extends RuntimeException {

    public InsufficientStockException(String productId, int requested, int available) {
        super("Insufficient stock for " + productId
                + ": requested " + requested + ", available " + available);
    }
}