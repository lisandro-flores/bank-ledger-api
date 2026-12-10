package com.lisandroflores.bankledger.dto;

import java.math.BigDecimal;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CreateAccountRequest(
		@NotBlank(message = "Owner name is required")
		@Size(max = 120, message = "Owner name must be at most 120 characters")
		String ownerName,

		@NotBlank(message = "Currency is required")
		@Pattern(regexp = "^[A-Za-z]{3}$", message = "Currency must be a 3-letter ISO code (e.g. MXN, USD)")
		String currency,

		@NotNull(message = "Initial balance is required")
		@DecimalMin(value = "0.00", message = "Initial balance cannot be negative")
		@Digits(integer = 17, fraction = 2, message = "Initial balance must have at most 2 decimal places")
		BigDecimal initialBalance
) {
}
