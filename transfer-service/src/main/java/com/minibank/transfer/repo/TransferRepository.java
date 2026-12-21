package com.minibank.transfer.repo;

import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.domain.TransferStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;
import java.util.UUID;

public interface TransferRepository extends JpaRepository<Transfer, UUID> {
    Optional<Transfer> findByIdempotencyKey(String idempotencyKey);

    long countByStatus(TransferStatus status);
}