package com.kakum.lodge.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

@Schema(description = "Booking representation returned by create, read, and update endpoints")
public record BookingResponse(
        @Schema(description = "Booking identifier", example = "3") Long id,
        @Schema(description = "Cabin identifier", example = "3") Long cabinId,
        @Schema(description = "Check-in date (inclusive)", example = "2027-01-08") LocalDate checkIn,
        @Schema(description = "Check-out date (exclusive)", example = "2027-01-11") LocalDate checkOut,
        @Schema(description = "Number of guests", example = "5") int guests,
        @Schema(description = "Guest full name", example = "Nana Asante") String guestName,
        @Schema(description = "Guest phone number", example = "0277001122") String phone) {
}
