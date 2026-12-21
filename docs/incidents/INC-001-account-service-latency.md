# INC-001: account-service answers late, transfers end in UNKNOWN

A reproducible incident for practice and for the interview question *"Tell me about a production issue you fixed."*
Severity: high (customer money state unclear). Status: fixed in v0.6.0.

## 1. Reproduce it (about 5 minutes)

```bash
docker compose up -d --build                                   # whole stack, incl. Prometheus + Grafana
docker compose -f docker-compose.yml -f docker-compose.chaos.yml up -d account-service
docker compose logs account-service | grep "CHAOS ENABLED"     # account-service now answers transfers 6 s late
```

Run the Postman collection (or several transfers) and watch:

- Grafana http://localhost:3000, dashboard **mini-bank overview**
- Prometheus http://localhost:9090/alerts

## 2. Symptoms

| Signal | What you see |
| --- | --- |
| API | `POST /v1/transfers` takes 5 s and returns **202** with `"status":"UNKNOWN"` |
| Dashboard | "UNKNOWN transfers" turns red; account-service p95 latency jumps to ~5 s |
| After 5 calls | Circuit breaker **OPEN**: new transfers fail fast with `FAILED / ACCOUNT_SERVICE_CIRCUIT_OPEN` (no 5 s wait) |
| Alerts | `TransfersWithUnknownOutcome`, `AccountServiceSlow`, then `AccountServiceCircuitOpen` |
| Balances | `GET /v1/accounts/{a}` shows the money **did** move, but transfer-service says UNKNOWN |
| Notifications | Customer got "Transfer is being processed" (TRANSFER_PENDING) |

## 3. Diagnosis (how you would find it)

1. **Alert → dashboard**: UNKNOWN count and account-service latency rise together; failures are timeouts, not business errors.
2. **Logs by correlation id**: take `X-Correlation-Id` from a slow response, then

   ```bash
   docker compose logs transfer-service account-service | grep <correlation-id>
   ```

   transfer-service logs `No response from account-service ... ReadTimeout` at +5 s; account-service logged the transfer as done in milliseconds. So the **work succeeded, the answer was late**.
3. **Database**: the transfer is `UNKNOWN` in `transfer_db`, but a `posted_transfer` row with the same reference exists in `account_db`:

   ```sql
   -- transfer_db
   SELECT id, status, updated_at FROM transfer WHERE status = 'UNKNOWN';
   -- account_db
   SELECT * FROM posted_transfer WHERE reference = '<transfer id>';
   ```

## 4. Root cause

account-service committed the balance change, then responded after transfer-service's 5 s read timeout. transfer-service correctly recorded `UNKNOWN` (a timeout is not a failure), but **nothing resolved UNKNOWN afterwards**, and a blind retry was not safe: before v0.6.0 account-service had no idempotency, so a retry would have moved the money **twice**.

## 5. Mitigation during the incident

- The circuit breaker already limited the damage: after 5 timeouts, transfers failed fast with a clear code instead of piling up 5 s requests (no thread exhaustion, no retry storm).
- Restore account-service latency: `docker compose up -d account-service` (in real life: find the slow dependency, GC pause, or lock).
- Do **not** retry UNKNOWN transfers by hand without the reference fix.

## 6. Fix (v0.6.0)

| Change | Where | Why |
| --- | --- | --- |
| transfer-service sends its transfer id as `reference` | `AccountClient` | Gives every money movement a stable identity |
| account-service applies a reference at most once (`posted_transfer` PK, checked after the row locks, same transaction) | `AccountService`, V4 | Makes a retry safe: a repeat returns success without moving money |
| `TransferReconciler` every 30 s re-sends UNKNOWN transfers older than 30 s with the same reference | transfer-service | UNKNOWN is resolved automatically: COMPLETED or FAILED, plus the matching event and notification |
| Only definitive answers change the status | `AccountTransferResult.isDefinitive()` | "Circuit open" or another timeout says nothing about the money: stay UNKNOWN |
| `@Version` on `Transfer` (V4) | transfer-service | Two instances reconciling the same transfer: the second update fails instead of writing a duplicate transition |
| `minibank_reconciliation_total{result}` metric | `TransferMetrics` | See that reconciliation is working |

Verify the fix: keep the chaos override on, create a transfer (→ UNKNOWN), switch chaos off, wait about 30 s, then `GET /v1/transfers/{id}` shows `COMPLETED`, the balance moved **once**, and the receiver got a CREDIT notification.

Tests: `IdempotentTransferTest` (same reference twice, in parallel and with a different amount), `TransferReconcilerTest`, `TransferOptimisticLockingTest`, `ChaosLatencyFilterTest`.

## 7. Prevention and follow-ups

- [x] Alert on `minibank_transfers_unknown > 0` for 1 minute: someone looks before customers call.
- [x] Timeouts are explicit (connect 2 s, read 5 s); the circuit breaker opens after 50 % failures in 10 calls.
- [ ] Timeout budget: account-service's own DB statement timeout should be below the caller's 5 s read timeout.
- [ ] Reconciliation older than N hours → page a human (manual case), instead of retrying forever.
- [ ] Customer ownership check on accounts (see README, Security).

## 8. How to tell it in an interview (STAR)

- **Situation**: payments between two services; under load, the downstream answered after our timeout.
- **Task**: transfers stuck in an unknown state; customers saw "processing" while their balance had changed.
- **Action**: used the dashboard and correlation id logs to show "success, late answer", not "failure". The fix was not a longer timeout: I made the downstream idempotent with a reference, then added an automatic reconciler that retries with the same reference, plus optimistic locking for multi-instance safety and an alert on the UNKNOWN count.
- **Result**: no double debits, UNKNOWN cleared automatically within about a minute, and the alert and runbook turned it into a 5-minute routine.
