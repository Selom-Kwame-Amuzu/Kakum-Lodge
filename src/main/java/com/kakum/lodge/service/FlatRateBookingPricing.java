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

    @Override
    public PriceQuote quote(Cabin cabin, LocalDate checkIn, LocalDate checkOut) {
        long nights = ChronoUnit.DAYS.between(checkIn, checkOut);
        if (nights <= 0) {
            throw new IllegalArgumentException("Check-out must be after check-in");
        }
        if (nights > MAX_STAY_NIGHTS) {
            throw new IllegalArgumentException("Stay must be at most " + MAX_STAY_NIGHTS + " nights");
        }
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
