package com.kakum.lodge.controller;

import com.kakum.lodge.dto.PriceQuoteResponse;
import com.kakum.lodge.service.QuoteService;
import com.kakum.lodge.web.GlobalExceptionHandler;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@Tag(name = "Cabin quotes", description = "Price quotes for a cabin stay")
@RestController
@RequestMapping("/api/cabins/{cabinId}/quote")
public class CabinQuoteController {

    private final QuoteService service;

    public CabinQuoteController(QuoteService service) { this.service = service; }

    @Operation(
            summary = "Quote the price of a cabin stay",
            description = """
                    Calculates the total price and per-night breakdown for a stay at the given cabin
                    over the half-open date range [from, to). A quote may cover at most 90 nights by
                    default (configurable via booking.max-stay-nights). No booking is created and
                    availability is not checked. Pricing uses the same BookingPricing rules as booking
                    creation, so seasonal rates will be reflected here automatically once implemented.
                    """)
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Price quote calculated",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = PriceQuoteResponse.class))),
            @ApiResponse(responseCode = "400", description = "Missing or invalid from/to dates, non-numeric cabin id, to is not after from, or the range is longer than the configured maximum stay (90 nights by default)",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class))),
            @ApiResponse(responseCode = "404", description = "Cabin not found",
                    content = @Content(mediaType = "application/json", schema = @Schema(implementation = GlobalExceptionHandler.ApiError.class)))
    })
    @GetMapping
    public PriceQuoteResponse quote(
            @Parameter(description = "Cabin identifier", required = true, example = "3")
            @PathVariable Long cabinId,
            @Parameter(description = "Check-in date (inclusive), ISO-8601 yyyy-MM-dd", required = true, example = "2027-01-08")
            @RequestParam(required = false) LocalDate from,
            @Parameter(description = "Check-out date (exclusive), must be after from", required = true, example = "2027-01-11")
            @RequestParam(required = false) LocalDate to) {
        return service.quote(cabinId, from, to);
    }
}
