package com.kakum.lodge.service;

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
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class BookingService {

    private static final int MAX_IDEMPOTENCY_KEY_LENGTH = 128;

    private final BookingRepository bookings;
    private final CabinRepository cabins;
    private final IdempotencyRepository idempotency;
    private final BookingHistoryRepository history;
    private final BookingPricing pricing;
    private final ConcurrentHashMap<Long, Object> cabinLocks = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Object> keyLocks = new ConcurrentHashMap<>();

    public BookingService(BookingRepository bookings, CabinRepository cabins,
                          IdempotencyRepository idempotency, BookingHistoryRepository history,
                          BookingPricing pricing) {
        this.bookings = bookings;
        this.cabins = cabins;
        this.idempotency = idempotency;
        this.history = history;
        this.pricing = pricing;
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
            recordHistory(saved, BookingEventType.CREATED);
            return toResponse(saved);
        }
    }

    public BookingResponse update(Long id, BookingRequest r) {
        Booking existing = find(id);
        Long oldCabinId = existing.getCabinId();
        Long newCabinId = r.cabinId();
        if (oldCabinId.equals(newCabinId)) {
            synchronized (cabinLock(newCabinId)) {
                return doUpdate(id, r);
            }
        }
        Long first = Long.compare(oldCabinId, newCabinId) <= 0 ? oldCabinId : newCabinId;
        Long second = Long.compare(oldCabinId, newCabinId) <= 0 ? newCabinId : oldCabinId;
        synchronized (cabinLock(first)) {
            synchronized (cabinLock(second)) {
                return doUpdate(id, r);
            }
        }
    }

    private BookingResponse doUpdate(Long id, BookingRequest r) {
        find(id);
        checkRequest(r);
        Booking saved = bookings.save(new Booking(id, r.cabinId(), r.checkIn(), r.checkOut(),
                r.guests(), r.guestName(), r.phone()));
        recordHistory(saved, BookingEventType.UPDATED);
        return toResponse(saved);
    }

    public void delete(Long id) {
        Booking existing = find(id);
        synchronized (cabinLock(existing.getCabinId())) {
            Booking current = find(id);
            bookings.deleteById(id);
            recordHistory(current, BookingEventType.DELETED);
        }
    }

    /**
     * Retry-safe booking creation for the guest-facing endpoint.
     * Idempotency lookup and completion plus overlap detection and insert run
     * atomically in the service layer, never in the controller.
     */
    public BookingResponse book(Long cabinId, String idempotencyKey, CreateBookingRequest r) {
        validateIdempotencyKey(idempotencyKey);
        RequestFingerprint fingerprint = new RequestFingerprint(cabinId, r.checkIn(), r.checkOut(),
                r.guests(), r.guestName(), r.phone());

        synchronized (keyLock(idempotencyKey)) {
            Optional<IdempotencyRecord> existing = idempotency.find(idempotencyKey);
            if (existing.isPresent()) {
                IdempotencyRecord record = existing.get();
                if (!record.fingerprint().equals(fingerprint)) {
                    throw new ConflictException("Idempotency-Key has already been used with a different request");
                }
                return toResponse(record.booking());
            }

            synchronized (cabinLock(cabinId)) {
                Cabin cabin = cabins.findById(cabinId)
                        .orElseThrow(() -> new NotFoundException("Cabin " + cabinId + " not found"));
                if (!r.checkOut().isAfter(r.checkIn())) {
                    throw new BadRequestException("Check-out must be after check-in",
                            Map.of("checkOut", "must be after check-in"));
                }
                if (r.guests() > cabin.getSleeps()) {
                    throw new BadRequestException("Guests exceed cabin capacity",
                            Map.of("guests", "must not exceed " + cabin.getSleeps()));
                }
                if (bookings.existsOverlap(cabinId, r.checkIn(), r.checkOut(), null)) {
                    throw new ConflictException("Cabin " + cabinId + " is already booked for the requested dates");
                }

                Booking saved = bookings.save(new Booking(null, cabinId, r.checkIn(), r.checkOut(),
                        r.guests(), r.guestName(), r.phone()));
                recordHistory(saved, BookingEventType.CREATED);
                idempotency.save(idempotencyKey, new IdempotencyRecord(fingerprint, saved));
                return toResponse(saved);
            }
        }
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
        if (!to.isAfter(from)) {
            throw new BadRequestException("Check-out must be after check-in",
                    Map.of("to", "must be after from"));
        }
        PriceQuote quote = pricing.quote(cabin, from, to);
        List<NightlyRateResponse> rates = quote.nightlyRates().stream()
                .map(n -> new NightlyRateResponse(n.date(), n.rate()))
                .toList();
        return new PriceQuoteResponse(cabin.getId(), from, to, quote.nights(), quote.total(), rates);
    }

    private void validateIdempotencyKey(String key) {
        if (key == null || key.isBlank()) {
            throw new BadRequestException("Invalid Idempotency-Key header",
                    Map.of("Idempotency-Key", "must not be blank"));
        }
        if (key.length() > MAX_IDEMPOTENCY_KEY_LENGTH) {
            throw new BadRequestException("Invalid Idempotency-Key header",
                    Map.of("Idempotency-Key", "must be at most " + MAX_IDEMPOTENCY_KEY_LENGTH + " characters"));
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
        return cabinLocks.computeIfAbsent(cabinId, id -> new Object());
    }

    private Object keyLock(String key) {
        return keyLocks.computeIfAbsent(key, k -> new Object());
    }

    private void recordHistory(Booking booking, BookingEventType type) {
        PriceQuote quote = null;
        Optional<Cabin> cabin = cabins.findById(booking.getCabinId());
        if (cabin.isPresent() && booking.getCheckOut().isAfter(booking.getCheckIn())) {
            quote = pricing.quote(cabin.get(), booking.getCheckIn(), booking.getCheckOut());
        }
        history.append(new BookingHistoryEvent(null, booking.getId(), type, Instant.now(), booking, quote));
    }

    static BookingResponse toResponse(Booking b) {
        return new BookingResponse(b.getId(), b.getCabinId(), b.getCheckIn(), b.getCheckOut(),
                b.getGuests(), b.getGuestName(), b.getPhone());
    }
}
