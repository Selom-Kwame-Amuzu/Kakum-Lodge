package com.kakum.lodge.model;

import java.math.BigDecimal;

public class Cabin {
    private final Long id;
    private final String name;
    private final int sleeps;
    private final BigDecimal nightlyRate;

    public Cabin(Long id, String name, int sleeps, BigDecimal nightlyRate) {
        this.id = id;
        this.name = name;
        this.sleeps = sleeps;
        this.nightlyRate = nightlyRate;
    }

    /**
     * Creates a cabin that has not been assigned an identifier yet.
     */
    public static Cabin unsaved(String name, int sleeps, BigDecimal nightlyRate) {
        return new Cabin(null, name, sleeps, nightlyRate);
    }

    public Long getId() { return id; }
    public String getName() { return name; }
    public int getSleeps() { return sleeps; }
    public BigDecimal getNightlyRate() { return nightlyRate; }
}
