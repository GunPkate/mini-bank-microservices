package com.minibank.transfer.idempotency;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class RedisIdempotencyStore implements IdempotencyStore {

    private static final String PREFIX = "idem:";

    private final StringRedisTemplate redis;
    private final Duration ttl;

    public RedisIdempotencyStore(StringRedisTemplate redis,
                                 @Value("${transfer.idempotency.ttl:PT24H}") Duration ttl) {
        this.redis = redis;
        this.ttl = ttl;
    }

    @Override
    public boolean tryAcquire(String key) {
        // SET idem:<key> IN_PROGRESS NX EX <ttl>: atomic, so only one caller can win
        Boolean acquired = redis.opsForValue().setIfAbsent(PREFIX + key, "IN_PROGRESS", ttl);
        return Boolean.TRUE.equals(acquired);
    }

    @Override
    public void release(String key) {
        redis.delete(PREFIX + key);
    }
}