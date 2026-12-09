package com.example.platform.order_service.order;

import static org.assertj.core.api.Assertions.assertThat;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.api.Test;
import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Stream;

public class OrderStatusTransitionTest {

    private static final OrderStatus PENDING = OrderStatus.PENDING;
    private static final OrderStatus CONFIRMED = OrderStatus.CONFIRMED;
    private static final OrderStatus CANCELLED = OrderStatus.CANCELLED;

    @ParameterizedTest
    @MethodSource("transitionData")
    void testCanTransitionTo(OrderStatus from, OrderStatus to) {
        assertThat(from.canTransitionTo(to)).as("%s -> %s", from, to).isEqualTo(allowedTransition(from, to));
    }

    private static boolean allowedTransition(OrderStatus from, OrderStatus to) {
        return (from == PENDING && to == CONFIRMED) ||
               (from == PENDING && to == CANCELLED) ||
               (from == CONFIRMED && to == CANCELLED);
    }

    private static Stream<Arguments> transitionData() {
        return Stream.of(
            Arguments.of(PENDING, PENDING),
            Arguments.of(PENDING, CONFIRMED),
            Arguments.of(PENDING, CANCELLED),
            Arguments.of(CONFIRMED, PENDING),
            Arguments.of(CONFIRMED, CONFIRMED),
            Arguments.of(CONFIRMED, CANCELLED),
            Arguments.of(CANCELLED, PENDING),
            Arguments.of(CANCELLED, CONFIRMED),
            Arguments.of(CANCELLED, CANCELLED)
        );
    }

    @Test
    void testOrderCreation() {
        Order order = Order.create("c1",
            List.of(
                new OrderItem("a", 2, BigDecimal.valueOf(10.00)),
                new OrderItem("b", 3, BigDecimal.valueOf(1.50))
            )
        );
        assertThat(order.getTotalAmount()).isEqualByComparingTo("24.50");
    }
}