package com.example.platform.order_service.messaging;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, UUID> {

    /** Returns 1 if the event id was new, 0 if it had already been recorded. */
    @Modifying
    @Query(value = "INSERT INTO processed_events (event_id, processed_at) VALUES (:id, now()) "
            + "ON CONFLICT (event_id) DO NOTHING", nativeQuery = true)
    int insertIfAbsent(@Param("id") UUID id);

}