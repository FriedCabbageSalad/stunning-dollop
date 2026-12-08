package com.example.platform.order_service.api;

import com.example.platform.order_service.order.Order;
import com.example.platform.order_service.order.OrderItem;
import com.example.platform.order_service.order.OrderRepository;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private final OrderRepository repository;

    public OrderService(OrderRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public Order create(CreateOrderRequest request) {
        var items = request.items().stream()
                .map(i -> new OrderItem(i.productId(), i.quantity(), i.unitPrice()))
                .toList();
        return repository.save(Order.create(request.customerId(), items));
    }

    @Transactional(readOnly = true)
    public Order get(UUID id) {
        return repository.findById(id).orElseThrow(() -> new OrderNotFoundException(id));
    }

    @Transactional
    public Order cancel(UUID id) {
        Order order = get(id);
        order.cancel();
        return order;
    }
}