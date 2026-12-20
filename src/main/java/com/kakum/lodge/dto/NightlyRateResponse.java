package com.kakum.lodge.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.LocalDate;

@Schema(description = "Nightly rate for one date of a stay")
public record NightlyRateResponse(
        @Schema(description = "Night date", example = "2027-01-08") LocalDate date,
        @Schema(description = "Nightly rate applied to this date", example = "1200.00") BigDecimal rate) {
}
