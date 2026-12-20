package com.kakum.lodge.service;

import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.PriceQuote;

import java.time.LocalDate;

public interface BookingPricing {
    PriceQuote quote(Cabin cabin, LocalDate checkIn, LocalDate checkOut);
}
