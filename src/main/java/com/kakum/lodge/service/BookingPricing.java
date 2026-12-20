package com.kakum.lodge.service;

import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.PriceQuote;

import java.time.LocalDate;

public interface BookingPricing {

    /**
     * Maximum number of nights a single stay or price quote may cover.
     * Keeps pricing work bounded and prevents a request from allocating an
     * arbitrarily large nightly breakdown.
     */
    int MAX_STAY_NIGHTS = 90;

    PriceQuote quote(Cabin cabin, LocalDate checkIn, LocalDate checkOut);
}
