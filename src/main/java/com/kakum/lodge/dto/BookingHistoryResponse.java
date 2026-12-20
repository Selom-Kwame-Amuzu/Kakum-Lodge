package com.kakum.lodge.dto;

import com.kakum.lodge.model.BookingEventType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "One append-only booking history event with the booking and pricing snapshot taken at the time")
public record BookingHistoryResponse(
        @Schema(description = "History event identifier, increasing in append order", example = "1") Long eventId,
        @Schema(description = "Identifier of the booking this event belongs to", example = "3") Long bookingId,
        @Schema(description = "Kind of mutation recorded", example = "CREATED") BookingEventType type,
        @Schema(description = "Time the event was recorded", example = "2026-12-20T12:00:00Z") Instant occurredAt,
        @Schema(description = "Full booking snapshot at the time of the event") BookingResponse booking,
        @Schema(description = "Immutable pricing snapshot at the time of the event; null when the cabin is gone or the stay exceeds the pricing limit",
                nullable = true)
        PriceQuoteResponse priceQuote) {
}
