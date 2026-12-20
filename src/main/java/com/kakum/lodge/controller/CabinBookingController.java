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
                    so back-to-back stays are allowed. A stay may cover at most 90 nights by default
                    (configurable via booking.max-stay-nights).

                    The Idempotency-Key header is required and must be a canonical UUID
                    (xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx). Retrying the same request with the same key
                    and identical raw payload (including cabinId) replays the original 201 response with
                    the same booking id and body, without creating a duplicate. Reusing a key with a
                    different request returns 409 Conflict. If the booking created by that key has since
                    been deleted, replaying the key returns 409 Conflict instead of a 201 pointing at a
                    missing resource. A failed attempt stores no idempotency record, so the same key can
                    be retried and re-evaluated.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "201",
                    description = "Booking created, or original response replayed for an identical retry",
                    headers = @Header(name = "Location", description = "Canonical URI of the booking (/api/bookings/{id})",
                            schema = @Schema(type = "string", example = "/api/bookings/3")),
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = BookingResponse.class))),
            @ApiResponse(responseCode = "400",
                    description = "Invalid input, missing/blank Idempotency-Key, non-UUID Idempotency-Key, invalid date range, stay longer than the configured maximum (90 nights by default), or guest count exceeds cabin capacity",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "404",
                    description = "Cabin not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "405",
                    description = "Method not allowed",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "409",
                    description = "Requested dates overlap an existing booking for the cabin, Idempotency-Key was already used with a different request, or the booking created by that key has since been deleted",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "415",
                    description = "Unsupported media type; request body must be application/json",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @PostMapping
    public ResponseEntity<BookingResponse> book(
            @Parameter(description = "Cabin identifier", required = true, example = "3")
            @PathVariable Long cabinId,
            @Parameter(description = "Client-generated UUID idempotency key. Reuse the same key when retrying the same request.",
                    required = true, example = "b0f1c2d3-4e5f-4a7b-8c9d-0e1f2a3b4c5d",
                    schema = @Schema(type = "string", format = "uuid",
                            pattern = "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"))
            // Bound as optional so a missing header reaches BookingService and returns
            // the standard 400 ApiError with fields["Idempotency-Key"].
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
