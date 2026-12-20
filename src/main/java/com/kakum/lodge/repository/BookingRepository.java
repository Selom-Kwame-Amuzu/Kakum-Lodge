package com.kakum.lodge.repository;

import com.kakum.lodge.config.SeedProperties;
import com.kakum.lodge.model.Booking;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

@Repository
public class BookingRepository {

    private final Map<Long, Booking> store = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();
    private final SeedProperties seedProperties;

    public BookingRepository(SeedProperties seedProperties) {
        this.seedProperties = seedProperties;
        seed();
    }

    private void seed() {
        for (SeedProperties.BookingSeed booking : seedProperties.getBookings()) {
            save(Booking.unsaved(booking.getCabinId(), booking.getCheckIn(), booking.getCheckOut(),
                    booking.getGuests(), booking.getGuestName(), booking.getPhone()));
        }
    }

    /**
     * Restores the store to the configured seed data with fresh identifiers.
     */
    public synchronized void resetToSeed() {
        store.clear();
        sequence.set(0);
        seed();
    }

    public List<Booking> findAll() {
        return store.values().stream().sorted(Comparator.comparing(Booking::getId)).toList();
    }

    /**
     * In-memory scan of all bookings for a cabin. A real datastore would replace
     * this with a query backed by an index on {@code (cabin_id, check_in, check_out)}.
     */
    public List<Booking> findByCabinId(Long cabinId) {
        return findAll().stream().filter(b -> b.getCabinId().equals(cabinId)).toList();
    }

    public Optional<Booking> findById(Long id) { return Optional.ofNullable(store.get(id)); }

    /**
     * Overlap check for half-open intervals {@code [checkIn, checkOut)}.
     * A real datastore would enforce this with a range/exclusion constraint
     * rather than a scan; in memory the scan is kept as the storage seam.
     */
    public boolean existsOverlap(Long cabinId, LocalDate checkIn, LocalDate checkOut, Long excludeBookingId) {
        return store.values().stream()
                .filter(b -> b.getCabinId().equals(cabinId))
                .filter(b -> excludeBookingId == null || !b.getId().equals(excludeBookingId))
                .anyMatch(b -> checkIn.isBefore(b.getCheckOut()) && b.getCheckIn().isBefore(checkOut));
    }

    /**
     * Atomically checks for an overlapping booking and inserts the new booking.
     * Returns empty without writing when an overlap exists, closing the
     * check-then-act gap that a separate {@code existsOverlap} plus {@code save}
     * pair would leave under concurrency.
     */
    public synchronized Optional<Booking> saveIfNoOverlap(Booking booking) {
        if (existsOverlap(booking.getCabinId(), booking.getCheckIn(), booking.getCheckOut(), booking.getId())) {
            return Optional.empty();
        }
        return Optional.of(save(booking));
    }

    public synchronized Booking save(Booking b) {
        Long id = b.getId() != null ? b.getId() : sequence.incrementAndGet();
        Booking saved = new Booking(id, b.getCabinId(), b.getCheckIn(), b.getCheckOut(),
                b.getGuests(), b.getGuestName(), b.getPhone());
        store.put(id, saved);
        return saved;
    }

    public synchronized void deleteById(Long id) { store.remove(id); }
}
