package com.minibank.transfer.service;

import com.minibank.transfer.client.AccountClient;
import com.minibank.transfer.client.AccountTransferResult;
import com.minibank.transfer.domain.Transfer;
import com.minibank.transfer.exception.IdempotencyKeyReusedException;
import com.minibank.transfer.exception.RequestInProgressException;
import com.minibank.transfer.exception.TransferNotFoundException;
import com.minibank.transfer.idempotency.IdempotencyStore;
import com.minibank.transfer.observability.TransferMetrics;
import com.minibank.transfer.outbox.OutboxWriter;
import com.minibank.transfer.repo.TransferRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionOperations;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;

@Service
public class TransferService {

    private final TransferRepository repository;
    private final IdempotencyStore idempotencyStore;
    private final AccountClient accountClient;
    private final OutboxWriter outboxWriter;
    private final TransactionOperations tx;
    private final TransferMetrics metrics;
    private final Clock clock;

    public TransferService(TransferRepository repository, IdempotencyStore idempotencyStore,
                           AccountClient accountClient, OutboxWriter outboxWriter,
                           TransactionOperations tx, TransferMetrics metrics, Clock clock) {
        this.repository = repository;
        this.idempotencyStore = idempotencyStore;
        this.accountClient = accountClient;
        this.outboxWriter = outboxWriter;
        this.tx = tx;
        this.metrics = metrics;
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

        // 3. Record the transfer as PENDING before calling out (its own commit, no transaction spans HTTP)
        Transfer transfer;
        try {
            transfer = repository.save(Transfer.initiate(key, from, to, amount, clock));
        } catch (RuntimeException e) {
            idempotencyStore.release(key);     // nothing saved, so the client may retry with the same key
            throw e;
        }
        // From here on the PENDING row protects against duplicates, so the key is never released

        // 4. Ask account-service to move the money (outside any transaction: no DB locks held during HTTP)
        AccountTransferResult result = accountClient.transfer(transfer.getId(), from, to, amount);
        applyOutcome(transfer, result);

        // 5. Status and event in ONE transaction (transactional outbox): both are saved or neither is
        Transfer saved = tx.execute(status -> {
            Transfer s = repository.save(transfer);
            outboxWriter.transferStatusChanged(s);
            return s;
        });
        metrics.outcome(saved);
        return saved;
    }

    public Transfer getTransfer(UUID id) {
        return repository.findById(id).orElseThrow(() -> new TransferNotFoundException(id));
    }

    private void applyOutcome(Transfer transfer, AccountTransferResult result) {
        switch (result.getOutcome()) {
            case COMPLETED:
                transfer.markCompleted(clock);
                break;
            case REJECTED:
                transfer.markFailed(result.getCode(), clock);
                break;
            default:
                // money may have moved: keep the record and reconcile later, never retry blindly
                transfer.markUnknown(clock);
                break;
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