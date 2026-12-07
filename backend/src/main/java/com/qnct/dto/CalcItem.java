package com.qnct.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

import java.math.BigDecimal;

/**
 * 单条活动数据：通用排放因子法（AD × EF）或燃料燃烧四参数法
 * （AD × NCV × CC × OF × 44/12）。燃烧三参数必须同时提供。
 */
public record CalcItem(
        @NotBlank String activityType,
        @NotBlank String activityName,
        @NotNull @Positive BigDecimal quantity,
        String unit,
        @PositiveOrZero BigDecimal factorValue,
        String scope,
        @Positive BigDecimal ncv,
        @Positive BigDecimal carbonContent,
        @PositiveOrZero BigDecimal oxidationRate) {

    public CalcItem(String activityType, String activityName, BigDecimal quantity, String unit,
                    BigDecimal factorValue, String scope) {
        this(activityType, activityName, quantity, unit, factorValue, scope, null, null, null);
    }

    public boolean fuelCombustion() {
        return ncv != null || carbonContent != null || oxidationRate != null;
    }
}
