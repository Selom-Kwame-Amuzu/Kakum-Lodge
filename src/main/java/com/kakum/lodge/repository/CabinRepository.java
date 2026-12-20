package com.kakum.lodge.repository;

import com.kakum.lodge.config.SeedProperties;
import com.kakum.lodge.model.Cabin;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Repository
public class CabinRepository {

    private final Map<Long, Cabin> store = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();
    private final SeedProperties seedProperties;

    public CabinRepository(SeedProperties seedProperties) {
        this.seedProperties = seedProperties;
        seed();
    }

    private void seed() {
        for (SeedProperties.CabinSeed cabin : seedProperties.getCabins()) {
            save(Cabin.unsaved(cabin.getName(), cabin.getSleeps(), cabin.getNightlyRate()));
        }
    }

    /**
     * Restores the store to the configured seed data with fresh identifiers.
     * Used by tests so each case starts from the same state without rebuilding
     * the Spring context.
     */
    public synchronized void resetToSeed() {
        store.clear();
        sequence.set(0);
        seed();
    }

    public List<Cabin> findAll() {
        return store.values().stream().sorted(Comparator.comparing(Cabin::getId)).toList();
    }

    public Optional<Cabin> findById(Long id) { return Optional.ofNullable(store.get(id)); }

    public boolean existsById(Long id) { return store.containsKey(id); }

    public synchronized Cabin save(Cabin c) {
        Long id = c.getId() != null ? c.getId() : sequence.incrementAndGet();
        Cabin saved = new Cabin(id, c.getName(), c.getSleeps(), c.getNightlyRate());
        store.put(id, saved);
        return saved;
    }

    public synchronized void deleteById(Long id) { store.remove(id); }
}
