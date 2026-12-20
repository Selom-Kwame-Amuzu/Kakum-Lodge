package com.kakum.lodge.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Schema(description = "Price quote for a cabin stay over a date range")
public record PriceQuoteResponse(
        @Schema(description = "Cabin identifier", example = "3") Long cabinId,
        @Schema(description = "Check-in date (inclusive)", example = "2027-01-08") LocalDate from,
        @Schema(description = "Check-out date (exclusive)", example = "2027-01-11") LocalDate to,
        @Schema(description = "Number of nights in the stay", example = "3") int nights,
        @Schema(description = "Total price for the stay", example = "3600.00") BigDecimal total,
        @Schema(description = "Per-night rate breakdown") List<NightlyRateResponse> nightlyRates) {
    public PriceQuoteResponse {
        nightlyRates = List.copyOf(nightlyRates);
    }
}
