package com.example.platform.inventory_service.stock;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class StockItemTest {

    @Test
    void reserveReducesAvailableQuantity() {
        StockItem item = new StockItem("A", 5);
        item.reserve(2);
        assertThat(item.getAvailableQuantity()).isEqualTo(3);
    }

    @Test
    void reservingExactlyTheAvailableQuantityLeavesZero() {
        StockItem item = new StockItem("A", 5);
        item.reserve(5);
        assertThat(item.getAvailableQuantity()).isZero();
    }

    @Test
    void reservingMoreThanAvailableThrowsAndLeavesStockUnchanged() {
        StockItem item = new StockItem("A", 5);
        assertThatThrownBy(() -> item.reserve(6))
                .isInstanceOf(InsufficientStockException.class);
        assertThat(item.getAvailableQuantity()).isEqualTo(5);
    }

    @Test
    void releaseAddsQuantityBack() {
        StockItem item = new StockItem("A", 1);
        item.release(4);
        assertThat(item.getAvailableQuantity()).isEqualTo(5);
    }

    @Test
    void negativeInitialStockIsRejected() {
        assertThatThrownBy(() -> new StockItem("A", -1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}