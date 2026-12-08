package com.example.platform.order_service.order;

public class IllegalStateTransitionException extends RuntimeException {

    public IllegalStateTransitionException(OrderStatus from, OrderStatus to) {
        super("Cannot transition order from " + from + " to " + to);
    }
}