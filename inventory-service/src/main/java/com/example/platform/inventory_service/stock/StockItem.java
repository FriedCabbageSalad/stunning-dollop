package com.example.platform.inventory_service.stock;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "stock_items")
public class StockItem {

    @Id
    private String productId;

    @Column(nullable = false)
    private int availableQuantity;

    @Version
    private Long version;

    protected StockItem() {
    }

    public StockItem(String productId, int availableQuantity) {
        if (availableQuantity < 0) {
            throw new IllegalArgumentException("Stock cannot be negative");
        }
        this.productId = productId;
        this.availableQuantity = availableQuantity;
    }

    public void reserve(int quantity) {
        if (quantity > availableQuantity) {
            throw new InsufficientStockException(productId, quantity, availableQuantity);
        }
        availableQuantity -= quantity;
    }

    public void release(int quantity) {
        availableQuantity += quantity;
    }

    public void setAvailableQuantity(int availableQuantity) {
        if (availableQuantity < 0) {
            throw new IllegalArgumentException("Stock cannot be negative");
        }
        this.availableQuantity = availableQuantity;
    }

    public String getProductId() { return productId; }
    public int getAvailableQuantity() { return availableQuantity; }
    public Long getVersion() { return version; }
}