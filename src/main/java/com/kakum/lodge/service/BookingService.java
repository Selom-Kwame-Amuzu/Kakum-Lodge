package com.kakum.lodge.service;

import com.kakum.lodge.dto.BookingHistoryResponse;
import com.kakum.lodge.dto.BookingRequest;
import com.kakum.lodge.dto.BookingResponse;
import com.kakum.lodge.dto.CreateBookingRequest;
import com.kakum.lodge.dto.NightlyRateResponse;
import com.kakum.lodge.dto.PriceQuoteResponse;
import com.kakum.lodge.exception.BadRequestException;
import com.kakum.lodge.exception.ConflictException;
import com.kakum.lodge.exception.NotFoundException;
import com.kakum.lodge.model.Booking;
import com.kakum.lodge.model.BookingEventType;
import com.kakum.lodge.model.BookingHistoryEvent;
import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.IdempotencyRecord;
import com.kakum.lodge.model.PriceQuote;
import com.kakum.lodge.model.RequestFingerprint;
import com.kakum.lodge.repository.BookingHistoryRepository;
import com.kakum.lodge.repository.BookingRepository;
import com.kakum.lodge.repository.CabinRepository;
import com.kakum.lodge.repository.IdempotencyRepository;
import jakarta.annotation.PostConstruct;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Service
public class BookingService {

    /**
     * Fixed-size lock stripes bound memory use regardless of how many distinct
     * idempotency keys or cabin ids have ever been seen.
     */
    private static final int LOCK_STRIPES = 64;

    private final BookingRepository bookings;
    private final CabinRepository cabins;
    private final IdempotencyRepository idempotency;
    private final BookingHistoryRepository history;
    private final BookingPricing pricing;
    private final Object[] keyLocks = new Object[LOCK_STRIPES];
    private final Object[] cabinLocks = new Object[LOCK_STRIPES];

    public BookingService(BookingRepository bookings, CabinRepository cabins,
                          IdempotencyRepository idempotency, BookingHistoryRepository history,
                          BookingPricing pricing) {
        this.bookings = bookings;
        this.cabins = cabins;
        this.idempotency = idempotency;
        this.history = history;
        this.pricing = pricing;
        for (int i = 0; i < LOCK_STRIPES; i++) {
            keyLocks[i] = new Object();
            cabinLocks[i] = new Object();
        }
    }

    /**
     * Records a CREATED event for the bookings that were seeded at startup so
     * that the seeded stays are reconstructable through the history endpoint too.
     */
    @PostConstruct
    void backfillSeedHistory() {
        for (Booking booking : bookings.findAll()) {
            if (history.findByBookingId(booking.getId()).isEmpty()) {
                recordHistory(booking, BookingEventType.CREATED);
            }
        }
    }

    public List<BookingResponse> list(Long cabinId) {
        List<Booking> found = cabinId == null ? bookings.findAll() : bookings.findByCabinId(cabinId);
        return found.stream().map(BookingService::toResponse).toList();
    }

    public BookingResponse get(Long id) { return toResponse(find(id)); }

    public BookingResponse create(BookingRequest r) {
        synchronized (cabinLock(r.cabinId())) {
            checkRequest(r);
            Booking saved = bookings.save(new Booking(null, r.cabinId(), r.checkIn(), r.checkOut(),
                    r.guests(), r.guestName(), r.phone()));
            try {
                recordHistory(saved, BookingEventType.CREATED);
            } catch (RuntimeException ex) {
                bookings.deleteById(saved.getId());
                throw ex;
            }
            return toResponse(saved);
        }
    }

    public BookingResponse update(Long id, BookingRequest r) {
        while (true) {
            Booking existing = find(id);
            Long oldCabinId = existing.getCabinId();
            Object[] locks = cabinLocksFor(oldCabinId, r.cabinId());
            synchronized (locks[0]) {
                if (locks.length == 1) {
                    Booking current = bookings.findById(id).orElse(null);
                    if (current == null) {
                        throw new NotFoundException("Booking " + id + " not found");
                    }
                    if (!current.getCabinId().equals(oldCabinId)) {
                        continue; // The booking moved before we held its lock; re-read and retry.
                    }
                    return doUpdate(id, r, current);
                }
                synchronized (locks[1]) {
                    Booking current = bookings.findById(id).orElse(null);
                    if (current == null) {
                        throw new NotFoundException("Booking " + id + " not found");
                    }
                    if (!current.getCabinId().equals(oldCabinId)) {
                        continue;
                    }
                    return doUpdate(id, r, current);
                }
            }
        }
    }

    private BookingResponse doUpdate(Long id, BookingRequest r, Booking previous) {
        checkRequest(r);
        Booking saved = bookings.save(new Booking(id, r.cabinId(), r.checkIn(), r.checkOut(),
                r.guests(), r.guestName(), r.phone()));
        try {
            recordHistory(saved, BookingEventType.UPDATED);
        } catch (RuntimeException ex) {
            bookings.save(previous);
            throw ex;
        }
        return toResponse(saved);
    }

    public void delete(Long id) {
        while (true) {
            Booking existing = find(id);
            Long cabinId = existing.getCabinId();
            synchronized (cabinLock(cabinId)) {
                Booking current = bookings.findById(id).orElse(null);
                if (current == null) {
                    throw new NotFoundException("Booking " + id + " not found");
                }
                if (!current.getCabinId().equals(cabinId)) {
                    continue; // The booking moved before we held its lock; re-read and retry.
                }
                bookings.deleteById(id);
                try {
                    recordHistory(current, BookingEventType.DELETED);
                } catch (RuntimeException ex) {
                    bookings.save(current);
                    throw ex;
                }
                return;
            }
        }
    }

    /**
     * Retry-safe booking creation for the guest-facing endpoint.
     * Idempotency lookup and completion, overlap detection, insert, and history
     * appends run inside one critical section in the service layer, never in the
     * controller. Writes are rolled back if history/idempotency persistence fails.
     */
    public BookingResponse book(Long cabinId, String idempotencyKey, CreateBookingRequest r) {
        String key = validateAndNormalizeIdempotencyKey(idempotencyKey);
        RequestFingerprint fingerprint = new RequestFingerprint(cabinId, r.checkIn(), r.checkOut(),
                r.guests(), r.guestName(), r.phone());

        synchronized (keyLock(key)) {
            Optional<IdempotencyRecord> existing = idempotency.find(key);
            if (existing.isPresent()) {
                IdempotencyRecord record = existing.get();
                if (!record.fingerprint().equals(fingerprint)) {
                    throw new ConflictException("Idempotency-Key has already been used with a different request");
                }
                if (bookings.findById(record.booking().getId()).isEmpty()) {
                    throw new ConflictException("The booking created by this Idempotency-Key no longer exists");
                }
                return toResponse(record.booking());
            }

            synchronized (cabinLock(cabinId)) {
                Cabin cabin = cabins.findById(cabinId)
                        .orElseThrow(() -> new NotFoundException("Cabin " + cabinId + " not found"));
                validateStay(r.checkIn(), r.checkOut(), "checkOut");
                if (r.guests() > cabin.getSleeps()) {
                    throw new BadRequestException("Guests exceed cabin capacity",
                            Map.of("guests", "must not exceed " + cabin.getSleeps()));
                }
                if (bookings.existsOverlap(cabinId, r.checkIn(), r.checkOut(), null)) {
                    throw new ConflictException("Cabin " + cabinId + " is already booked for the requested dates");
                }

                // Price the stay before any write so a pricing failure cannot leave
                // a persisted booking behind.
                PriceQuote quote = pricing.quote(cabin, r.checkIn(), r.checkOut());

                Booking saved = bookings.save(new Booking(null, cabinId, r.checkIn(), r.checkOut(),
                        r.guests(), r.guestName(), r.phone()));
                try {
                    idempotency.save(key, new IdempotencyRecord(fingerprint, saved));
                    recordHistory(saved, BookingEventType.CREATED, quote);
                } catch (RuntimeException ex) {
                    // Roll back both writes so a failure after save never leaves a
                    // booking without its idempotency record and history event.
                    idempotency.delete(key);
                    bookings.deleteById(saved.getId());
                    throw ex;
                }
                return toResponse(saved);
            }
        }
    }

    /**
     * Exposes the append-only history for a booking, including deleted bookings
     * whose history must survive the hard delete of the current booking row.
     */
    public List<BookingHistoryResponse> history(Long bookingId) {
        List<BookingHistoryEvent> events = history.findByBookingId(bookingId);
        if (events.isEmpty() && bookings.findById(bookingId).isEmpty()) {
            throw new NotFoundException("Booking " + bookingId + " not found");
        }
        return events.stream().map(BookingService::toHistoryResponse).toList();
    }

    /**
     * Calculates a price quote for a stay without creating a booking.
     * Uses the same BookingPricing abstraction as booking creation.
     */
    public PriceQuoteResponse quote(Long cabinId, LocalDate from, LocalDate to) {
        Cabin cabin = cabins.findById(cabinId)
                .orElseThrow(() -> new NotFoundException("Cabin " + cabinId + " not found"));
        Map<String, String> fields = new LinkedHashMap<>();
        if (from == null) {
            fields.put("from", "must not be null");
        }
        if (to == null) {
            fields.put("to", "must not be null");
        }
        if (!fields.isEmpty()) {
            throw new BadRequestException("Invalid quote request", fields);
        }
        validateStay(from, to, "to");
        PriceQuote quote = pricing.quote(cabin, from, to);
        List<NightlyRateResponse> rates = quote.nightlyRates().stream()
                .map(n -> new NightlyRateResponse(n.date(), n.rate()))
                .toList();
        return new PriceQuoteResponse(cabin.getId(), from, to, quote.nights(), quote.total(), rates);
    }

    private String validateAndNormalizeIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            throw new BadRequestException("Invalid Idempotency-Key header",
                    Map.of("Idempotency-Key", "must not be blank"));
        }
        try {
            UUID uuid = UUID.fromString(key);
            if (!uuid.toString().equalsIgnoreCase(key)) {
                throw new IllegalArgumentException("not a canonical UUID");
            }
            return uuid.toString();
        } catch (IllegalArgumentException ex) {
            throw new BadRequestException("Invalid Idempotency-Key header",
                    Map.of("Idempotency-Key", "must be a valid UUID (xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx)"));
        }
    }

    private void validateStay(LocalDate checkIn, LocalDate checkOut, String checkOutField) {
        if (!checkOut.isAfter(checkIn)) {
            throw new BadRequestException("Check-out must be after check-in",
                    Map.of(checkOutField, "must be after check-in"));
        }
        if (ChronoUnit.DAYS.between(checkIn, checkOut) > BookingPricing.MAX_STAY_NIGHTS) {
            throw new BadRequestException("Stay exceeds the maximum length",
                    Map.of(checkOutField, "stay must be at most " + BookingPricing.MAX_STAY_NIGHTS + " nights"));
        }
    }

    private void checkRequest(BookingRequest r) {
        if (!cabins.existsById(r.cabinId())) {
            throw new NotFoundException("Cabin " + r.cabinId() + " not found");
        }
        if (!r.checkOut().isAfter(r.checkIn())) {
            throw new BadRequestException("Check-out must be after check-in",
                    Map.of("checkOut", "must be after check-in"));
        }
    }

    private Booking find(Long id) {
        return bookings.findById(id).orElseThrow(() -> new NotFoundException("Booking " + id + " not found"));
    }

    private Object cabinLock(Long cabinId) {
        return cabinLocks[stripeIndex(cabinId)];
    }

    private Object keyLock(String key) {
        return keyLocks[Math.floorMod(key.hashCode(), LOCK_STRIPES)];
    }

    private Object[] cabinLocksFor(Long first, Long second) {
        int i = stripeIndex(first);
        int j = stripeIndex(second);
        if (i == j) {
            return new Object[]{cabinLocks[i]};
        }
        return i < j ? new Object[]{cabinLocks[i], cabinLocks[j]}
                : new Object[]{cabinLocks[j], cabinLocks[i]};
    }

    private static int stripeIndex(long value) {
        return (int) Math.floorMod(value, (long) LOCK_STRIPES);
    }

    private void recordHistory(Booking booking, BookingEventType type) {
        recordHistory(booking, type, snapshotQuote(booking));
    }

    private void recordHistory(Booking booking, BookingEventType type, PriceQuote quote) {
        history.append(new BookingHistoryEvent(null, booking.getId(), type, Instant.now(), booking, quote));
    }

    private PriceQuote snapshotQuote(Booking booking) {
        Optional<Cabin> cabin = cabins.findById(booking.getCabinId());
        if (cabin.isEmpty() || !booking.getCheckOut().isAfter(booking.getCheckIn())) {
            return null;
        }
        long nights = ChronoUnit.DAYS.between(booking.getCheckIn(), booking.getCheckOut());
        if (nights > BookingPricing.MAX_STAY_NIGHTS) {
            // Legacy endpoints intentionally accept long stays; skip the snapshot
            // rather than materialising an unbounded nightly breakdown.
            return null;
        }
        return pricing.quote(cabin.get(), booking.getCheckIn(), booking.getCheckOut());
    }

    static BookingResponse toResponse(Booking b) {
        return new BookingResponse(b.getId(), b.getCabinId(), b.getCheckIn(), b.getCheckOut(),
                b.getGuests(), b.getGuestName(), b.getPhone());
    }

    static BookingHistoryResponse toHistoryResponse(BookingHistoryEvent event) {
        Booking b = event.booking();
        PriceQuoteResponse quote = null;
        if (event.priceQuote() != null) {
            PriceQuote q = event.priceQuote();
            List<NightlyRateResponse> rates = q.nightlyRates().stream()
                    .map(n -> new NightlyRateResponse(n.date(), n.rate()))
                    .toList();
            quote = new PriceQuoteResponse(b.getCabinId(), b.getCheckIn(), b.getCheckOut(),
                    q.nights(), q.total(), rates);
        }
        return new BookingHistoryResponse(event.id(), event.bookingId(), event.type(),
                event.occurredAt(), toResponse(b), quote);
    }
}
