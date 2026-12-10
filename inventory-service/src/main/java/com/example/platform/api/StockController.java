package com.example.platform.inventory_service.api;

import com.example.platform.inventory_service.stock.StockService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/stock")
public class StockController {

    private final StockService service;

    public StockController(StockService service) {
        this.service = service;
    }

    @PutMapping("/{productId}")
    public StockResponse set(@PathVariable String productId,
                             @Valid @RequestBody StockRequest request) {
        return StockResponse.from(service.set(productId, request.availableQuantity()));
    }

    @GetMapping("/{productId}")
    public StockResponse get(@PathVariable String productId) {
        return StockResponse.from(service.get(productId));
    }
}