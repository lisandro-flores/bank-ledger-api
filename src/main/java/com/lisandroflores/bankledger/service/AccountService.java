package com.lisandroflores.bankledger.service;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import com.lisandroflores.bankledger.domain.Account;
import com.lisandroflores.bankledger.domain.LedgerTransaction;
import com.lisandroflores.bankledger.domain.TransactionType;
import com.lisandroflores.bankledger.dto.AccountResponse;
import com.lisandroflores.bankledger.dto.CreateAccountRequest;
import com.lisandroflores.bankledger.dto.DepositRequest;
import com.lisandroflores.bankledger.dto.TransactionResponse;
import com.lisandroflores.bankledger.exception.AccountNotFoundException;
import com.lisandroflores.bankledger.exception.DuplicateIdempotencyKeyException;
import com.lisandroflores.bankledger.repository.AccountRepository;
import com.lisandroflores.bankledger.repository.LedgerTransactionRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

	private final AccountRepository accountRepository;
	private final LedgerTransactionRepository ledgerTransactionRepository;

	public AccountService(
			AccountRepository accountRepository,
			LedgerTransactionRepository ledgerTransactionRepository) {
		this.accountRepository = accountRepository;
		this.ledgerTransactionRepository = ledgerTransactionRepository;
	}

	@Transactional
	public AccountResponse createAccount(CreateAccountRequest request) {
		String accountNumber = generateUniqueAccountNumber();
		Account account = new Account(
				accountNumber,
				request.ownerName().trim(),
				request.initialBalance(),
				request.currency().trim().toUpperCase());
		Account saved = accountRepository.save(account);
		return AccountResponse.from(saved);
	}

	@Transactional(readOnly = true)
	public AccountResponse getAccount(UUID accountId) {
		Account account = accountRepository.findById(accountId)
				.orElseThrow(() -> new AccountNotFoundException(accountId));
		return AccountResponse.from(account);
	}

	@Transactional(readOnly = true)
	public Page<AccountResponse> listAccounts(Pageable pageable) {
		return accountRepository.findAll(pageable).map(AccountResponse::from);
	}

	@Transactional(readOnly = true)
	public Page<TransactionResponse> getAccountTransactions(UUID accountId, Pageable pageable) {
		if (!accountRepository.existsById(accountId)) {
			throw new AccountNotFoundException(accountId);
		}
		return ledgerTransactionRepository.findByAccountId(accountId, pageable)
				.map(TransactionResponse::from);
	}

	@Transactional
	public TransactionResponse deposit(UUID accountId, DepositRequest request) {
		BigDecimal normalizedAmount = Account.normalizeAmount(request.amount());
		Optional<LedgerTransaction> existing = ledgerTransactionRepository.findByIdempotencyKey(request.idempotencyKey());
		if (existing.isPresent()) {
			return verifyIdempotentDeposit(existing.get(), accountId, normalizedAmount);
		}

		Account account = accountRepository.findByIdForUpdate(accountId)
				.orElseThrow(() -> new AccountNotFoundException(accountId));

		account.credit(normalizedAmount);
		accountRepository.save(account);

		LedgerTransaction tx = LedgerTransaction.deposit(
				request.idempotencyKey(),
				account.getId(),
				normalizedAmount,
				account.getCurrency(),
				request.description());
		LedgerTransaction savedTx = ledgerTransactionRepository.save(tx);
		return TransactionResponse.from(savedTx);
	}

	@Transactional
	public AccountResponse freezeAccount(UUID accountId) {
		Account account = accountRepository.findByIdForUpdate(accountId)
				.orElseThrow(() -> new AccountNotFoundException(accountId));
		account.freeze();
		return AccountResponse.from(accountRepository.save(account));
	}

	private TransactionResponse verifyIdempotentDeposit(
			LedgerTransaction existing,
			UUID accountId,
			BigDecimal normalizedAmount) {
		boolean matches = existing.getType() == TransactionType.DEPOSIT
				&& accountId.equals(existing.getTargetAccountId())
				&& existing.getAmount().compareTo(normalizedAmount) == 0;
		if (!matches) {
			throw new DuplicateIdempotencyKeyException(existing.getIdempotencyKey());
		}
		return TransactionResponse.from(existing);
	}

	private String generateUniqueAccountNumber() {
		String candidate;
		do {
			candidate = "ACC-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12).toUpperCase();
		} while (accountRepository.existsByAccountNumber(candidate));
		return candidate;
	}
}
