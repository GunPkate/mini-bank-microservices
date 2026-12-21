# Event contract: `transfer-events`

Published by **transfer-service** (transactional outbox, see `outbox/`), consumed by **notification-service**.

| Property | Value |
| --- | --- |
| Topic | `transfer-events` (3 partitions) |
| Key | transfer id (UUID): all events of one transfer go to one partition, in order |
| Value | JSON (below), UTF-8 |
| Headers | `eventId`, `eventType` (so consumers can route without parsing) |
| Delivery | **At least once.** The same event can arrive twice: deduplicate by `eventId` |

## Event types

| `eventType` | When | `status` |
| --- | --- | --- |
| `TransferCompleted` | account-service confirmed the money moved | `COMPLETED` |
| `TransferFailed` | Refused, money did not move (`failureCode` says why) | `FAILED` |
| `TransferUnknown` | No reliable answer (timeout, 5xx). A later `TransferCompleted` or `TransferFailed` resolves it | `UNKNOWN` |

## Payload (schemaVersion 1)

```json
{
  "schemaVersion": 1,
  "eventId": "8f0c2b0e-6a4e-4f7f-9a51-1c3a2f0d9e11",
  "eventType": "TransferFailed",
  "transferId": "1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed",
  "fromAccountNo": "1000000008",
  "toAccountNo": "1000000016",
  "amount": "300.00",
  "status": "FAILED",
  "failureCode": "INSUFFICIENT_FUNDS",
  "occurredAt": "2026-12-21T01:00:00Z"
}
```

- `amount` is a **string** with two decimals: no floating-point rounding in any consumer language.
- `failureCode` is omitted when there is none.
- `occurredAt` is ISO-8601 UTC.

## Evolution rules

- Adding an optional field is compatible: consumers must ignore unknown fields.
- Removing or renaming a field, or changing its type, is breaking: bump `schemaVersion` and keep publishing the old version until all consumers have moved.
