package com.travelplatform.dto.request;

import jakarta.validation.constraints.*;
import java.math.BigDecimal;

public record ActivityRequest(@NotBlank String name, @NotBlank String city, String description,
        @NotNull @Min(15) Integer durationMinutes,
        @NotNull @PositiveOrZero @Digits(integer = 8, fraction = 2) BigDecimal price,
        @NotNull @Pattern(regexp = "[A-Z]{3}") String currency) {}
