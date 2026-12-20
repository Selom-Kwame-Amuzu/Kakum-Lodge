package com.kakum.lodge.controller;

import com.kakum.lodge.dto.BookingResponse;
import com.kakum.lodge.dto.CreateBookingRequest;
import com.kakum.lodge.service.BookingService;
import com.kakum.lodge.web.GlobalExceptionHandler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@Tag(name = "Cabin bookings", description = "Retry-safe booking creation for a cabin")
@RestController
@RequestMapping("/api/cabins/{cabinId}/bookings")
public class CabinBookingController {

    private final BookingService service;

    public CabinBookingController(BookingService service) { this.service = service; }

    @Operation(
            summary = "Book a cabin",
            description = """
                    Creates a booking for the given cabin when the requested dates do not overlap an
                    existing booking for that cabin. Dates use half-open intervals [checkIn, checkOut),
                    so back-to-back stays are allowed.

                    The Idempotency-Key header is required. Retrying the same request with the same key
                    and identical payload (including cabinId) replays the original 201 response with the
                    same booking id and Location, without creating a duplicate. Reusing a key with a
                    different request returns 409 Conflict. A failed attempt does not consume the key, so
                    a retry is evaluated again.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201",
                    description = "Booking created, or original response replayed for an identical retry",
                    headers = @Header(name = "Location", description = "Canonical URI of the booking (/api/bookings/{id})"),
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = BookingResponse.class))),
            @ApiResponse(responseCode = "400",
                    description = "Invalid input or missing/blank/overlong Idempotency-Key, invalid date range, or guest count exceeds cabin capacity",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "404",
                    description = "Cabin not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "409",
                    description = "Requested dates overlap an existing booking for the cabin, or Idempotency-Key was already used with a different request",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @PostMapping
    public ResponseEntity<BookingResponse> book(
            @Parameter(description = "Cabin identifier", required = true, example = "3")
            @PathVariable Long cabinId,
            @Parameter(description = "Client-generated idempotency key (1-128 characters). Reuse the same key when retrying the same request.",
                    required = true, example = "b0f1c2d3-4e5f-6a7b-8c9d-0e1f2a3b4c5d")
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
            @Valid @RequestBody CreateBookingRequest request) {
        BookingResponse created = service.book(cabinId, idempotencyKey, request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/bookings/{id}")
                .buildAndExpand(created.id())
                .toUri();
        return ResponseEntity.created(location).body(created);
    }
}
