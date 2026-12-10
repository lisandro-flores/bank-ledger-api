package com.lisandroflores.bankledger.dto;

import java.math.BigDecimal;
import java.util.UUID;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TransferRequest(
		@NotBlank(message = "Idempotency key is required")
		@Size(max = 64, message = "Idempotency key must be at most 64 characters")
		String idempotencyKey,

		@NotNull(message = "Source account ID is required")
		UUID sourceAccountId,

		@NotNull(message = "Target account ID is required")
		UUID targetAccountId,

		@NotNull(message = "Amount is required")
		@DecimalMin(value = "0.01", message = "Transfer amount must be at least 0.01")
		@Digits(integer = 17, fraction = 2, message = "Amount must have at most 2 decimal places")
		BigDecimal amount,

		@Size(max = 255, message = "Description must be at most 255 characters")
		String description
) {
}
