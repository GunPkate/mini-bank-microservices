package com.minibank.transfer.idempotency;

public interface IdempotencyStore {

    /** Atomically claims the key. Returns false if another request already holds it. */
    boolean tryAcquire(String key);

    /** Frees the key, e.g. when the request failed before anything was saved. */
    void release(String key);
}