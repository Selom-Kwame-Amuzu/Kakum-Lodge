package com.kakum.lodge.service;

import com.kakum.lodge.config.BookingProperties;
import com.kakum.lodge.exception.BadRequestException;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Central place for stay-date rules shared by pricing, quotes, and booking
 * creation. Raises {@link BadRequestException} with field-level detail so the
 * web layer returns a 400 {@code ApiError} instead of a generic runtime error.
 */
@Component
public class StayValidator {

    private final BookingProperties properties;

    public StayValidator(BookingProperties properties) {
        this.properties = properties;
    }

    public int maxStayNights() {
        return properties.getMaxStayNights();
    }

    public void validateStay(LocalDate checkIn, LocalDate checkOut, String checkOutField) {
        validateStay(checkIn, checkOut, "checkIn", checkOutField);
    }

    /**
     * Validates a half-open stay {@code [checkIn, checkOut)}.
     *
     * @param checkInField  request field name used when {@code checkIn} is null
     * @param checkOutField request field name used for {@code checkOut} errors
     */
    public void validateStay(LocalDate checkIn, LocalDate checkOut, String checkInField, String checkOutField) {
        Map<String, String> fields = new LinkedHashMap<>();
        if (checkIn == null) {
            fields.put(checkInField, "must not be null");
        }
        if (checkOut == null) {
            fields.put(checkOutField, "must not be null");
        }
        if (!fields.isEmpty()) {
            throw new BadRequestException("Invalid stay dates", fields);
        }
        if (!checkOut.isAfter(checkIn)) {
            throw new BadRequestException("Check-out must be after check-in",
                    Map.of(checkOutField, "must be after check-in"));
        }
        int maxNights = properties.getMaxStayNights();
        if (ChronoUnit.DAYS.between(checkIn, checkOut) > maxNights) {
            throw new BadRequestException("Stay exceeds the maximum length",
                    Map.of(checkOutField, "stay must be at most " + maxNights + " nights"));
        }
    }
}
