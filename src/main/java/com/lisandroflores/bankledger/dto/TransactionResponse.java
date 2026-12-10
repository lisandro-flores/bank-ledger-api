package com.lisandroflores.bankledger.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.lisandroflores.bankledger.domain.LedgerTransaction;
import com.lisandroflores.bankledger.domain.TransactionType;

public record TransactionResponse(
		UUID id,
		String idempotencyKey,
		TransactionType type,
		UUID sourceAccountId,
		UUID targetAccountId,
		BigDecimal amount,
		String currency,
		String description,
		Instant createdAt
) {

	public static TransactionResponse from(LedgerTransaction tx) {
		return new TransactionResponse(
				tx.getId(),
				tx.getIdempotencyKey(),
				tx.getType(),
				tx.getSourceAccountId(),
				tx.getTargetAccountId(),
				tx.getAmount(),
				tx.getCurrency(),
				tx.getDescription(),
				tx.getCreatedAt()
		);
	}
}
