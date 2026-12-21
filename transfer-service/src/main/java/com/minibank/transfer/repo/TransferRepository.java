package com.minibank.transfer.repo;

import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.domain.TransferStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TransferRepository extends JpaRepository<Transfer, UUID> {
    Optional<Transfer> findByIdempotencyKey(String idempotencyKey);

    long countByStatus(TransferStatus status);

    /** Oldest first, bounded: one reconciliation run never loads an unbounded backlog. */
    List<Transfer> findTop50ByStatusAndUpdatedAtBeforeOrderByUpdatedAtAsc(TransferStatus status, Instant before);
}