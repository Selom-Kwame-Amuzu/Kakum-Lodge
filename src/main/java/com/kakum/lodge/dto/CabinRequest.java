package com.kakum.lodge.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

public record CabinRequest(
        @NotBlank @Size(max = 100, message = "must be at most 100 characters") String name,
        @Min(1) int sleeps,
        @NotNull @DecimalMin("0.00") BigDecimal nightlyRate) {
}
