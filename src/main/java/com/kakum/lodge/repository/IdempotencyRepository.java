package com.kakum.lodge.repository;

import com.kakum.lodge.model.IdempotencyRecord;
import org.springframework.stereotype.Repository;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Repository
public class IdempotencyRepository {

    private final Map<String, IdempotencyRecord> store = new ConcurrentHashMap<>();

    public Optional<IdempotencyRecord> find(String key) {
        return Optional.ofNullable(store.get(key));
    }

    /**
     * Atomically stores the record only when the key is unused.
     *
     * @return empty when the new record was stored, or the already-present record
     *         when another request won the key first
     */
    public Optional<IdempotencyRecord> saveIfAbsent(String key, IdempotencyRecord record) {
        return Optional.ofNullable(store.putIfAbsent(key, record));
    }

    /**
     * Removes the key only if it still points at the given record, so a rollback
     * cannot delete a different request's winning record.
     */
    public void deleteIfSame(String key, IdempotencyRecord expected) {
        store.remove(key, expected);
    }

    public void clear() {
        store.clear();
    }
}
