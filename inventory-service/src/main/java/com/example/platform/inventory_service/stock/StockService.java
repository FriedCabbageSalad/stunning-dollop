package com.example.platform.inventory_service.stock;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StockService {

    private final StockItemRepository repository;

    public StockService(StockItemRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public StockItem get(String productId) {
        return repository.findById(productId)
                .orElseThrow(() -> new StockNotFoundException(productId));
    }

    @Transactional
    public StockItem set(String productId, int quantity) {
        StockItem item = repository.findByIdForUpdate(productId)
                .orElseGet(() -> new StockItem(productId, 0));
        item.setAvailableQuantity(quantity);
        return repository.save(item);
    }
}