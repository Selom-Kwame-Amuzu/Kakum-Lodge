package com.kakum.lodge.model;

public record IdempotencyRecord(RequestFingerprint fingerprint, Booking booking) {
}
