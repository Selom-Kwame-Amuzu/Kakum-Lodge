package com.kakum.lodge.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Business limits that can be tuned through {@code application.properties}
 * without rebuilding the application.
 */
@Component
@ConfigurationProperties(prefix = "booking")
public class BookingProperties {

    /**
     * Maximum number of nights a single stay or price quote may cover.
     * Keeps pricing work bounded and prevents a request from allocating an
     * arbitrarily large nightly breakdown.
     */
    private int maxStayNights = 90;

    public int getMaxStayNights() {
        return maxStayNights;
    }

    public void setMaxStayNights(int maxStayNights) {
        this.maxStayNights = maxStayNights;
    }
}
