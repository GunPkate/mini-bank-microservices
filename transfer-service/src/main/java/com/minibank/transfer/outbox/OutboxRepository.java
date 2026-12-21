package com.minibank.transfer.outbox;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface OutboxRepository extends JpaRepository<OutboxEvent, UUID> {

    /**
     * Locks the next unpublished events, oldest first. SKIP LOCKED lets several transfer-service
     * instances run the relay at the same time: each one takes different rows, nobody waits.
     * Must be called inside a transaction (the locks are held until it commits).
     */
    @Query(value = "SELECT * FROM outbox_event WHERE published_at IS NULL "
            + "ORDER BY created_at LIMIT :limit FOR UPDATE SKIP LOCKED", nativeQuery = true)
    List<OutboxEvent> lockNextUnpublished(@Param("limit") int limit);

    long countByPublishedAtIsNull();
}
