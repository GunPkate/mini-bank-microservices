package com.minibank.transfer.service;

import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.exception.IdempotencyKeyReusedException;
import com.minibank.transfer.exception.RequestInProgressException;
import com.minibank.transfer.idempotency.IdempotencyStore;
import com.minibank.transfer.repo.TransferRepository;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Optional;

@Service
public class TransferService {

    private final TransferRepository repository;
    private final IdempotencyStore idempotencyStore;
    private final Clock clock;

    public TransferService(TransferRepository repository, IdempotencyStore idempotencyStore, Clock clock) {
        this.repository = repository;
        this.idempotencyStore = idempotencyStore;
        this.clock = clock;
    }

    public Transfer createTransfer(String key, String from, String to, BigDecimal amount) {
        // 1. Already processed? Return the same result (or reject a different body)
        Optional<Transfer> existing = repository.findByIdempotencyKey(key);
        if (existing.isPresent()) {
            return sameRequestOrThrow(existing.get(), key, from, to, amount);
        }

        // 2. Claim the key; only one concurrent request can win
        if (!idempotencyStore.tryAcquire(key)) {
            throw new RequestInProgressException(key);
        }

        try {
            Transfer transfer = Transfer.initiate(key, from, to, amount, clock);
            return repository.save(transfer);
            // Step 5: call account-service here, then markCompleted / markFailed
        } catch (RuntimeException e) {
            idempotencyStore.release(key);     // nothing saved, so the client may retry with the same key
            throw e;
        }
    }

    private Transfer sameRequestOrThrow(Transfer t, String key, String from, String to, BigDecimal amount) {
        boolean same = t.getFromAccount().equals(from)
                && t.getToAccount().equals(to)
                && t.getAmount().compareTo(amount) == 0;
        if (!same) {
            throw new IdempotencyKeyReusedException(key);
        }
        return t;
    }
}