package com.example.platform.order_service.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record OrderItemRequest(
        @NotBlank String productId,
        @Positive int quantity,
        @NotNull @Positive BigDecimal unitPrice) {
}