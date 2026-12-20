package com.kakum.lodge.service;

import com.kakum.lodge.model.Cabin;
import com.kakum.lodge.model.NightlyRate;
import com.kakum.lodge.model.PriceQuote;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;

@Service
public class FlatRateBookingPricing implements BookingPricing {

    private final StayValidator stayValidator;

    public FlatRateBookingPricing(StayValidator stayValidator) {
        this.stayValidator = stayValidator;
    }

    @Override
    public PriceQuote quote(Cabin cabin, LocalDate checkIn, LocalDate checkOut) {
        // Validate before computing nights so null dates are reported as a 400
        // with field detail rather than surfacing as a NullPointerException.
        stayValidator.validateStay(checkIn, checkOut, "checkIn", "checkOut");
        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        BigDecimal rate = cabin.getNightlyRate();
        List<NightlyRate> breakdown = new ArrayList<>((int) nights);
        BigDecimal total = BigDecimal.ZERO;
        for (LocalDate date = checkIn; date.isBefore(checkOut); date = date.plusDays(1)) {
            breakdown.add(new NightlyRate(date, rate));
            total = total.add(rate);
        }
        return new PriceQuote(total, Math.toIntExact(nights), breakdown);
    }
}
