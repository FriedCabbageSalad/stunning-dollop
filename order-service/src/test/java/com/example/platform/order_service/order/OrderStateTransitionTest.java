package com.example.platform.order_service.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;

import com.example.platform.order_service.order.Order;
import com.example.platform.order_service.order.OrderItem;
import com.example.platform.order_service.order.OrderStatus;
import com.example.platform.order_service.order.IllegalStateTransitionException;

public class OrderStateTransitionTest {

    @Test
    public void newOrderIsPending() {
        Order order = Order.create("customerId", List.of(new OrderItem("productId", 1, BigDecimal.valueOf(100))));
        assertThat(order.getStatus()).isEqualTo(OrderStatus.PENDING);
    }

    @Test
    public void confirmFromPendingGivesConfirmed() {
        Order order = Order.create("customerId", List.of(new OrderItem("productId", 1, BigDecimal.valueOf(100))));
        order.confirm();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CONFIRMED);
    }

    @Test
    public void cancelFromPendingGivesCancelled() {
        Order order = Order.create("customerId", List.of(new OrderItem("productId", 1, BigDecimal.valueOf(100))));
        order.cancel();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    public void cancelFromConfirmedGivesCancelled() {
        Order order = Order.create("customerId", List.of(new OrderItem("productId", 1, BigDecimal.valueOf(100))));
        order.confirm();
        order.cancel();
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

    @Test
    public void confirmFromConfirmedThrows() {
        Order order = Order.create("customerId", List.of(new OrderItem("productId", 1, BigDecimal.valueOf(100))));
        order.confirm();
        assertThrows(IllegalStateTransitionException.class, () -> order.confirm());
    }

    @Test
    public void confirmFromCancelledThrows() {
        Order order = Order.create("customerId", List.of(new OrderItem("productId", 1, BigDecimal.valueOf(100))));
        order.cancel();
        assertThrows(IllegalStateTransitionException.class, () -> order.confirm());
    }

    @Test
    public void cancelFromCancelledThrows() {
        Order order = Order.create("customerId", List.of(new OrderItem("productId", 1, BigDecimal.valueOf(100))));
        order.cancel();
        assertThrows(IllegalStateTransitionException.class, () -> order.cancel());
    }

    @Test
    public void statusUnchangedAfterRejectedTransition() {
        Order order = Order.create("customerId", List.of(new OrderItem("productId", 1, BigDecimal.valueOf(100))));
        order.cancel();
        assertThrows(IllegalStateTransitionException.class, () -> order.confirm());
        assertThat(order.getStatus()).isEqualTo(OrderStatus.CANCELLED);
    }

}
