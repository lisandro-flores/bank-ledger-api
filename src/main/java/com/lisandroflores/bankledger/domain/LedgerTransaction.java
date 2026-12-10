package com.lisandroflores.bankledger.domain;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(
		name = "ledger_transactions",
		indexes = {
				@Index(name = "idx_ledger_source_account", columnList = "source_account_id"),
				@Index(name = "idx_ledger_target_account", columnList = "target_account_id"),
				@Index(name = "idx_ledger_created_at", columnList = "created_at")
		}
)
public class LedgerTransaction {

	@Id
	@Column(nullable = false, updatable = false)
	private UUID id;

	@Column(name = "idempotency_key", nullable = false, unique = true, updatable = false, length = 64)
	private String idempotencyKey;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, updatable = false, length = 16)
	private TransactionType type;

	@Column(name = "source_account_id", updatable = false)
	private UUID sourceAccountId;

	@Column(name = "target_account_id", nullable = false, updatable = false)
	private UUID targetAccountId;

	@Column(nullable = false, updatable = false, precision = 19, scale = 2)
	private BigDecimal amount;

	@Column(nullable = false, updatable = false, length = 3)
	private String currency;

	@Column(updatable = false, length = 255)
	private String description;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	protected LedgerTransaction() {
		// Required by JPA
	}

	private LedgerTransaction(
			String idempotencyKey,
			TransactionType type,
			UUID sourceAccountId,
			UUID targetAccountId,
			BigDecimal amount,
			String currency,
			String description) {
		this.id = UUID.randomUUID();
		this.idempotencyKey = idempotencyKey;
		this.type = type;
		this.sourceAccountId = sourceAccountId;
		this.targetAccountId = targetAccountId;
		this.amount = Account.normalizeAmount(amount);
		this.currency = currency.toUpperCase();
		this.description = description;
	}

	public static LedgerTransaction deposit(
			String idempotencyKey,
			UUID targetAccountId,
			BigDecimal amount,
			String currency,
			String description) {
		return new LedgerTransaction(
				idempotencyKey,
				TransactionType.DEPOSIT,
				null,
				targetAccountId,
				amount,
				currency,
				description);
	}

	public static LedgerTransaction transfer(
			String idempotencyKey,
			UUID sourceAccountId,
			UUID targetAccountId,
			BigDecimal amount,
			String currency,
			String description) {
		return new LedgerTransaction(
				idempotencyKey,
				TransactionType.TRANSFER,
				sourceAccountId,
				targetAccountId,
				amount,
				currency,
				description);
	}

	@PrePersist
	void onCreate() {
		this.createdAt = Instant.now();
	}

	public UUID getId() {
		return id;
	}

	public String getIdempotencyKey() {
		return idempotencyKey;
	}

	public TransactionType getType() {
		return type;
	}

	public UUID getSourceAccountId() {
		return sourceAccountId;
	}

	public UUID getTargetAccountId() {
		return targetAccountId;
	}

	public BigDecimal getAmount() {
		return amount;
	}

	public String getCurrency() {
		return currency;
	}

	public String getDescription() {
		return description;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
