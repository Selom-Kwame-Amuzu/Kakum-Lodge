package com.kakum.lodge.service;

import com.kakum.lodge.dto.NightlyRateResponse;
import com.kakum.lodge.dto.PriceQuoteResponse;
import com.kakum.lodge.exception.NotFoundException;
import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.PriceQuote;
import com.kakum.lodge.repository.CabinRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/**
 * Read-only pricing service backing the quote endpoint. Kept separate from
 * {@link BookingService} so quoting does not depend on booking or idempotency
 * concerns, while still using the same {@link BookingPricing} seam.
 */
@Service
public class QuoteService {

    private final CabinRepository cabins;
    private final BookingPricing pricing;
    private final StayValidator stayValidator;

    public QuoteService(CabinRepository cabins, BookingPricing pricing, StayValidator stayValidator) {
        this.cabins = cabins;
        this.pricing = pricing;
        this.stayValidator = stayValidator;
    }

    public PriceQuoteResponse quote(Long cabinId, LocalDate from, LocalDate to) {
        Cabin cabin = cabins.findById(cabinId)
                .orElseThrow(() -> new NotFoundException("Cabin " + cabinId + " not found"));
        stayValidator.validateStay(from, to, "from", "to");
        PriceQuote quote = pricing.quote(cabin, from, to);
        List<NightlyRateResponse> rates = quote.nightlyRates().stream()
                .map(n -> new NightlyRateResponse(n.date(), n.rate()))
                .toList();
        return new PriceQuoteResponse(cabin.getId(), from, to, quote.nights(), quote.total(), rates);
    }
}
