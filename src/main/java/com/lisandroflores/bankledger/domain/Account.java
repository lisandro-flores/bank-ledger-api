package com.lisandroflores.bankledger.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;

import com.lisandroflores.bankledger.exception.InsufficientFundsException;
import com.lisandroflores.bankledger.exception.InvalidTransferException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "accounts")
public class Account {

	@Id
	@Column(nullable = false, updatable = false)
	private UUID id;

	@Column(name = "account_number", nullable = false, unique = true, updatable = false, length = 32)
	private String accountNumber;

	@Column(name = "owner_name", nullable = false, length = 120)
	private String ownerName;

	@Column(nullable = false, precision = 19, scale = 2)
	private BigDecimal balance;

	@Column(nullable = false, updatable = false, length = 3)
	private String currency;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private AccountStatus status;

	@Version
	@Column(nullable = false)
	private long version;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	protected Account() {
		// Required by JPA
	}

	public Account(String accountNumber, String ownerName, BigDecimal initialBalance, String currency) {
		this.id = UUID.randomUUID();
		this.accountNumber = accountNumber;
		this.ownerName = ownerName;
		this.balance = normalizeAmount(initialBalance);
		this.currency = currency.toUpperCase();
		this.status = AccountStatus.ACTIVE;
	}

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		this.createdAt = now;
		this.updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		this.updatedAt = Instant.now();
	}

	public void debit(BigDecimal rawAmount) {
		ensureActive();
		BigDecimal amount = validatePositiveAmount(rawAmount);
		if (this.balance.compareTo(amount) < 0) {
			throw new InsufficientFundsException(
					"Insufficient funds in account " + this.accountNumber
							+ ". Available: " + this.balance + ", requested: " + amount);
		}
		this.balance = this.balance.subtract(amount);
	}

	public void credit(BigDecimal rawAmount) {
		ensureActive();
		BigDecimal amount = validatePositiveAmount(rawAmount);
		this.balance = this.balance.add(amount);
	}

	public void freeze() {
		this.status = AccountStatus.FROZEN;
	}

	public void activate() {
		this.status = AccountStatus.ACTIVE;
	}

	private void ensureActive() {
		if (this.status != AccountStatus.ACTIVE) {
			throw new InvalidTransferException("Account " + this.accountNumber + " is not active");
		}
	}

	public static BigDecimal normalizeAmount(BigDecimal amount) {
		if (amount == null) {
			return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_EVEN);
		}
		return amount.setScale(2, RoundingMode.HALF_EVEN);
	}

	private static BigDecimal validatePositiveAmount(BigDecimal rawAmount) {
		BigDecimal normalized = normalizeAmount(rawAmount);
		if (normalized.compareTo(BigDecimal.ZERO) <= 0) {
			throw new InvalidTransferException("Amount must be greater than zero");
		}
		return normalized;
	}

	public UUID getId() {
		return id;
	}

	public String getAccountNumber() {
		return accountNumber;
	}

	public String getOwnerName() {
		return ownerName;
	}

	public BigDecimal getBalance() {
		return balance;
	}

	public String getCurrency() {
		return currency;
	}

	public AccountStatus getStatus() {
		return status;
	}

	public long getVersion() {
		return version;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}

	public Instant getUpdatedAt() {
		return updatedAt;
	}
}
