package com.qnct.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

public record CalcItem(
        @NotBlank String activityType,
        @NotBlank String activityName,
        @NotNull @Positive BigDecimal quantity,
        String unit,
        @PositiveOrZero BigDecimal factorValue,
        String scope) {
}
