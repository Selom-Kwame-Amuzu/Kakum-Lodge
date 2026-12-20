package com.kakum.lodge.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * Seed data bound from {@code seed.*} properties so demo cabins and bookings
 * live in configuration rather than hardcoded inside the repositories.
 */
@Component
@ConfigurationProperties(prefix = "seed")
public class SeedProperties {

    private List<CabinSeed> cabins = new ArrayList<>();
    private List<BookingSeed> bookings = new ArrayList<>();

    public List<CabinSeed> getCabins() {
        return cabins;
    }

    public void setCabins(List<CabinSeed> cabins) {
        this.cabins = cabins;
    }

    public List<BookingSeed> getBookings() {
        return bookings;
    }

    public void setBookings(List<BookingSeed> bookings) {
        this.bookings = bookings;
    }

    public static class CabinSeed {

        private String name;
        private int sleeps;
        private BigDecimal nightlyRate;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }

        public int getSleeps() {
            return sleeps;
        }

        public void setSleeps(int sleeps) {
            this.sleeps = sleeps;
        }

        public BigDecimal getNightlyRate() {
            return nightlyRate;
        }

        public void setNightlyRate(BigDecimal nightlyRate) {
            this.nightlyRate = nightlyRate;
        }
    }

    public static class BookingSeed {

        private Long cabinId;
        private LocalDate checkIn;
        private LocalDate checkOut;
        private int guests;
        private String guestName;
        private String phone;

        public Long getCabinId() {
            return cabinId;
        }

        public void setCabinId(Long cabinId) {
            this.cabinId = cabinId;
        }

        public LocalDate getCheckIn() {
            return checkIn;
        }

        public void setCheckIn(LocalDate checkIn) {
            this.checkIn = checkIn;
        }

        public LocalDate getCheckOut() {
            return checkOut;
        }

        public void setCheckOut(LocalDate checkOut) {
            this.checkOut = checkOut;
        }

        public int getGuests() {
            return guests;
        }

        public void setGuests(int guests) {
            this.guests = guests;
        }

        public String getGuestName() {
            return guestName;
        }

        public void setGuestName(String guestName) {
            this.guestName = guestName;
        }

        public String getPhone() {
            return phone;
        }

        public void setPhone(String phone) {
            this.phone = phone;
        }
    }
}
