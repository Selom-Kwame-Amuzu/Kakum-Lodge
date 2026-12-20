package com.kakum.lodge.model;

import java.time.Instant;

public record BookingHistoryEvent(Long id, Long bookingId, BookingEventType type, Instant occurredAt,
                                  Booking booking, PriceQuote priceQuote) {
}
