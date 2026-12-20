package com.kakum.lodge.controller;

import com.kakum.lodge.dto.BookingResponse;
import com.kakum.lodge.dto.CreateBookingRequest;
import com.kakum.lodge.service.BookingService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/cabins/{cabinId}/bookings")
public class CabinBookingController {

    private final BookingService service;

    public CabinBookingController(BookingService service) { this.service = service; }

    @PostMapping
    public ResponseEntity<BookingResponse> book(
            @PathVariable Long cabinId,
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
