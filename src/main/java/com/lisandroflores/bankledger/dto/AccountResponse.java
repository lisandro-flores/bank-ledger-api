package com.lisandroflores.bankledger.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import com.lisandroflores.bankledger.domain.Account;
import com.lisandroflores.bankledger.domain.AccountStatus;

public record AccountResponse(
		UUID id,
		String accountNumber,
		String ownerName,
		BigDecimal balance,
		String currency,
		AccountStatus status,
		Instant createdAt,
		Instant updatedAt
) {

	public static AccountResponse from(Account account) {
		return new AccountResponse(
				account.getId(),
				account.getAccountNumber(),
				account.getOwnerName(),
				account.getBalance(),
				account.getCurrency(),
				account.getStatus(),
				account.getCreatedAt(),
				account.getUpdatedAt()
		);
	}
}
