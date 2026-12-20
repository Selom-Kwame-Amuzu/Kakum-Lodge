package com.kakum.lodge;

import com.kakum.lodge.repository.BookingHistoryRepository;
import com.kakum.lodge.repository.BookingRepository;
import com.kakum.lodge.repository.CabinRepository;
import com.kakum.lodge.repository.IdempotencyRepository;
import com.kakum.lodge.service.BookingService;
import org.springframework.stereotype.Component;

/**
 * Resets the in-memory stores to their seed state between test cases. This
 * replaces {@code @DirtiesContext(AFTER_EACH_TEST_METHOD)} so the Spring
 * context is built once for the suite while each test still starts clean.
 */
@Component
public class TestStateReset {

    private final CabinRepository cabins;
    private final BookingRepository bookings;
    private final IdempotencyRepository idempotency;
    private final BookingHistoryRepository history;
    private final BookingService bookingService;

    public TestStateReset(CabinRepository cabins, BookingRepository bookings,
                          IdempotencyRepository idempotency, BookingHistoryRepository history,
                          BookingService bookingService) {
        this.cabins = cabins;
        this.bookings = bookings;
        this.idempotency = idempotency;
        this.history = history;
        this.bookingService = bookingService;
    }

    public void reset() {
        cabins.resetToSeed();
        bookings.resetToSeed();
        idempotency.clear();
        history.clear();
        bookingService.backfillSeedHistory();
    }
}
