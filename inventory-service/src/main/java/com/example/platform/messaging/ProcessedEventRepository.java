package com.example.platform.inventory_service.messaging;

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

    /** Transaction-scoped lock: handlers for the same order run one at a time. */
    @Query(value = "SELECT 1 FROM (SELECT pg_advisory_xact_lock(hashtext(:key))) AS locked",
            nativeQuery = true)
    int lockOrder(@Param("key") String key);
}