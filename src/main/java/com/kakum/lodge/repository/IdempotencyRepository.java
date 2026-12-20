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

    public void save(String key, IdempotencyRecord record) {
        store.put(key, record);
    }

    public void delete(String key) {
        store.remove(key);
    }
}
