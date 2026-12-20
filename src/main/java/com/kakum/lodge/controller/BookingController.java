package com.kakum.lodge.controller;

import com.kakum.lodge.dto.BookingHistoryResponse;
import com.kakum.lodge.dto.BookingRequest;
import com.kakum.lodge.dto.BookingResponse;
import com.kakum.lodge.service.BookingService;
import com.kakum.lodge.web.GlobalExceptionHandler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.headers.Header;
import io.swagger.v3.oas.annotations.media.ArraySchema;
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
import java.util.List;

@Tag(name = "Bookings", description = "Front-desk booking CRUD")
@RestController
@RequestMapping("/api/bookings")
public class BookingController {

    private final BookingService service;

    public BookingController(BookingService service) { this.service = service; }

    @Operation(summary = "List bookings",
            description = "Lists all bookings, or only those for a cabin when cabinId is supplied. An unknown cabinId returns an empty list.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Matching bookings ordered by id",
                    content = @Content(mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = BookingResponse.class)))),
            @ApiResponse(responseCode = "400", description = "cabinId filter is not a number",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @GetMapping
    public List<BookingResponse> list(
            @Parameter(description = "Optional cabin identifier filter", example = "2")
            @RequestParam(required = false) Long cabinId) {
        return service.list(cabinId);
    }

    @Operation(summary = "Fetch a booking by id")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Booking found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = BookingResponse.class))),
            @ApiResponse(responseCode = "400", description = "Booking id is not a number",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Booking not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @GetMapping("/{id}")
    public BookingResponse get(@Parameter(description = "Booking identifier", example = "1") @PathVariable Long id) {
        return service.get(id);
    }

    @Operation(summary = "Fetch the audit history of a booking",
            description = """
                    Returns the append-only CREATED, UPDATED, and DELETED events for a booking in append
                    order, each with the full booking snapshot and the pricing snapshot taken at the time
                    of the mutation. History survives a hard delete of the booking, so the history of a
                    cancelled booking remains readable; an id with neither a booking nor any history
                    returns 404.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "History events for the booking, ordered by event id",
                    content = @Content(mediaType = "application/json",
                            array = @ArraySchema(schema = @Schema(implementation = BookingHistoryResponse.class)))),
            @ApiResponse(responseCode = "400", description = "Booking id is not a number",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Booking not found and no history exists for the id",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @GetMapping("/{id}/history")
    public List<BookingHistoryResponse> history(
            @Parameter(description = "Booking identifier", example = "1") @PathVariable Long id) {
        return service.history(id);
    }

    @Operation(summary = "Create a booking (front-desk CRUD)",
            description = "Existing front-desk booking endpoint. This endpoint does not perform overlap detection or idempotent retry handling; use POST /api/cabins/{cabinId}/bookings for the retry-safe guest flow.")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Booking created",
                    headers = @Header(name = "Location", description = "URI of the created booking (/api/bookings/{id})",
                            schema = @Schema(type = "string", example = "/api/bookings/3")),
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = BookingResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid booking input, non-numeric cabin id, or check-out not after check-in",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Cabin not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @PostMapping
    public ResponseEntity<BookingResponse> create(@Valid @RequestBody BookingRequest request) {
        BookingResponse created = service.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/api/bookings/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @Operation(summary = "Update a booking (front-desk CRUD)",
            description = "Replaces an existing booking. This endpoint does not perform overlap detection.")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Booking updated",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = BookingResponse.class))),
            @ApiResponse(responseCode = "400", description = "Invalid booking input, non-numeric booking id, or check-out not after check-in",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Booking or cabin not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @PutMapping("/{id}")
    public BookingResponse update(@Parameter(description = "Booking identifier", example = "1") @PathVariable Long id,
                                  @Valid @RequestBody BookingRequest request) {
        return service.update(id, request);
    }

    @Operation(summary = "Delete a booking (front-desk CRUD)")
    @ApiResponses({
            @ApiResponse(responseCode = "204", description = "Booking deleted"),
            @ApiResponse(responseCode = "400", description = "Booking id is not a number",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Booking not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@Parameter(description = "Booking identifier", example = "1") @PathVariable Long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
