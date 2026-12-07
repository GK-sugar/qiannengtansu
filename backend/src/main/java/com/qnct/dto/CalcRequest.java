package com.qnct.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.math.BigDecimal;
import java.util.List;

public record CalcRequest(
        @NotBlank String period,
        @NotNull @Positive BigDecimal output,
        String outputUnit,
        @NotEmpty @Valid List<CalcItem> items) {
}
