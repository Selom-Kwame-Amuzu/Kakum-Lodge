package com.kakum.lodge.service;

import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.PriceQuote;

import java.time.LocalDate;

public interface BookingPricing {

    /**
     * Prices a stay over the half-open range {@code [checkIn, checkOut)}.
     * Implementations validate dates through {@link StayValidator}, so invalid
     * ranges or stays beyond the configured maximum raise a domain
     * {@code BadRequestException} with field-level detail.
     */
    PriceQuote quote(Cabin cabin, LocalDate checkIn, LocalDate checkOut);
}
