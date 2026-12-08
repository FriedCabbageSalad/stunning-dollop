package com.example.platform.order_service.order;

import jakarta.persistence.Embeddable;
import java.math.BigDecimal;

@Embeddable
public record OrderItem(String productId, int quantity, BigDecimal unitPrice) {

    public BigDecimal lineTotal() {
        return unitPrice.multiply(BigDecimal.valueOf(quantity));
    }
}