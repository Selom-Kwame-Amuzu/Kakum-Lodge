package com.kakum.lodge.model;

import java.time.LocalDate;

public record RequestFingerprint(Long cabinId, LocalDate checkIn, LocalDate checkOut,
                                 Integer guests, String guestName, String phone) {
}
