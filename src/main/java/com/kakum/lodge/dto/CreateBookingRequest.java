package com.kakum.lodge.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;

@Schema(description = "Request to book a cabin for a date range")
public record CreateBookingRequest(
        @Schema(description = "Check-in date (inclusive), ISO-8601 yyyy-MM-dd", example = "2027-01-08")
        @NotNull LocalDate checkIn,
        @Schema(description = "Check-out date (exclusive), must be after check-in and within the configured maximum stay (90 nights by default)", example = "2027-01-11")
        @NotNull LocalDate checkOut,
        @Schema(description = "Number of guests, at least 1 and no more than the cabin sleeps", example = "5")
        @NotNull @Min(1) Integer guests,
        @Schema(description = "Guest full name, at most 100 characters", example = "Nana Asante")
        @NotBlank @Size(max = 100, message = "must be at most 100 characters") String guestName,
        @Schema(description = "Guest phone number: 7 to 15 digits, optionally prefixed with +", example = "0277001122")
        @NotBlank
        @Pattern(regexp = "^\\+?[0-9]{7,15}$", message = "must be 7 to 15 digits, optionally starting with +")
        String phone) {
}
