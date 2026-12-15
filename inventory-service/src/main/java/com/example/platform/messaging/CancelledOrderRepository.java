package com.example.platform.inventory_service.messaging;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface CancelledOrderRepository extends JpaRepository<CancelledOrder, UUID> {

    @Modifying
    @Query(value = "INSERT INTO cancelled_orders (order_id, cancelled_at) VALUES (:id, now()) "
            + "ON CONFLICT (order_id) DO NOTHING", nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id);
}