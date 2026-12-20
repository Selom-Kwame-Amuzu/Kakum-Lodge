package com.kakum.lodge.model;

import java.math.BigDecimal;
import java.time.LocalDate;

public record NightlyRate(LocalDate date, BigDecimal rate) {
}
