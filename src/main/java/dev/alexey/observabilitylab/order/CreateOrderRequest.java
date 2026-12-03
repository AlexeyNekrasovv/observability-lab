package dev.alexey.observabilitylab.order;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;

public record CreateOrderRequest(
        @NotBlank(message = "item обязателен") String item,
        @Min(1) @Max(1000) int quantity,
        @NotNull @DecimalMin(value = "0.01", message = "amount должен быть > 0") BigDecimal amount) {
}
