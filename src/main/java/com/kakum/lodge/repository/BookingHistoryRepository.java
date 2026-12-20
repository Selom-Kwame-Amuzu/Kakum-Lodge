package com.kakum.lodge.repository;

import com.kakum.lodge.model.BookingHistoryEvent;
import org.springframework.stereotype.Repository;

import java.util.Comparator;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicLong;

@Repository
public class BookingHistoryRepository {

    private final List<BookingHistoryEvent> events = new CopyOnWriteArrayList<>();
    private final AtomicLong sequence = new AtomicLong();

    /**
     * Assigns the next event id and appends the event in one synchronized step so
     * ids stay in append order even when bookings mutate concurrently.
     */
    public synchronized BookingHistoryEvent append(BookingHistoryEvent event) {
        long id = sequence.incrementAndGet();
        BookingHistoryEvent saved = new BookingHistoryEvent(id, event.bookingId(), event.type(),
                event.occurredAt(), event.booking(), event.priceQuote());
        events.add(saved);
        return saved;
    }

    public List<BookingHistoryEvent> findByBookingId(Long bookingId) {
        return events.stream()
                .filter(e -> e.bookingId().equals(bookingId))
                .sorted(Comparator.comparing(BookingHistoryEvent::id))
                .toList();
    }

    public List<BookingHistoryEvent> findAll() {
        return events.stream()
                .sorted(Comparator.comparing(BookingHistoryEvent::id))
                .toList();
    }

    /**
     * Clears all events and restarts event ids at 1. Used by tests between cases.
     */
    public synchronized void clear() {
        events.clear();
        sequence.set(0);
    }
}
