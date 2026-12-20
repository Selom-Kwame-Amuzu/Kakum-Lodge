package com.kakum.lodge.model;

import java.math.BigDecimal;
import java.util.List;

public record PriceQuote(BigDecimal total, int nights, List<NightlyRate> nightlyRates) {
    public PriceQuote {
        nightlyRates = List.copyOf(nightlyRates);
    }
}
