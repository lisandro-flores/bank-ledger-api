package com.lisandroflores.bankledger.service;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import com.lisandroflores.bankledger.domain.Account;
import com.lisandroflores.bankledger.domain.LedgerTransaction;
import com.lisandroflores.bankledger.domain.TransactionType;
import com.lisandroflores.bankledger.dto.TransactionResponse;
import com.lisandroflores.bankledger.dto.TransferRequest;
import com.lisandroflores.bankledger.exception.AccountNotFoundException;
import com.lisandroflores.bankledger.exception.DuplicateIdempotencyKeyException;
import com.lisandroflores.bankledger.exception.InvalidTransferException;
import com.lisandroflores.bankledger.repository.AccountRepository;
import com.lisandroflores.bankledger.repository.LedgerTransactionRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransferService {

	private final AccountRepository accountRepository;
	private final LedgerTransactionRepository ledgerTransactionRepository;

	public TransferService(
			AccountRepository accountRepository,
			LedgerTransactionRepository ledgerTransactionRepository) {
		this.accountRepository = accountRepository;
		this.ledgerTransactionRepository = ledgerTransactionRepository;
	}

	@Transactional
	public TransactionResponse transfer(TransferRequest request) {
		UUID sourceId = request.sourceAccountId();
		UUID targetId = request.targetAccountId();
		if (sourceId.equals(targetId)) {
			throw new InvalidTransferException("Source and target accounts must be different");
		}

		BigDecimal normalizedAmount = Account.normalizeAmount(request.amount());
		Optional<LedgerTransaction> existing = ledgerTransactionRepository.findByIdempotencyKey(request.idempotencyKey());
		if (existing.isPresent()) {
			return verifyIdempotentTransfer(existing.get(), sourceId, targetId, normalizedAmount);
		}

		AccountPair lockedAccounts = lockAccountsInCanonicalOrder(sourceId, targetId);
		Account sourceAccount = lockedAccounts.source();
		Account targetAccount = lockedAccounts.target();

		if (!sourceAccount.getCurrency().equals(targetAccount.getCurrency())) {
			throw new InvalidTransferException(
					"Currency mismatch between source (" + sourceAccount.getCurrency()
							+ ") and target (" + targetAccount.getCurrency() + ") accounts");
		}

		sourceAccount.debit(normalizedAmount);
		targetAccount.credit(normalizedAmount);

		accountRepository.save(sourceAccount);
		accountRepository.save(targetAccount);

		LedgerTransaction tx = LedgerTransaction.transfer(
				request.idempotencyKey(),
				sourceAccount.getId(),
				targetAccount.getId(),
				normalizedAmount,
				sourceAccount.getCurrency(),
				request.description());
		LedgerTransaction savedTx = ledgerTransactionRepository.save(tx);
		return TransactionResponse.from(savedTx);
	}

	private AccountPair lockAccountsInCanonicalOrder(UUID sourceId, UUID targetId) {
		// Lock in deterministic UUID order to prevent deadlocks on opposite concurrent transfers (A->B and B->A)
		boolean sourceFirst = sourceId.compareTo(targetId) < 0;
		UUID firstId = sourceFirst ? sourceId : targetId;
		UUID secondId = sourceFirst ? targetId : sourceId;

		Account firstAccount = accountRepository.findByIdForUpdate(firstId)
				.orElseThrow(() -> new AccountNotFoundException(firstId));
		Account secondAccount = accountRepository.findByIdForUpdate(secondId)
				.orElseThrow(() -> new AccountNotFoundException(secondId));

		return sourceFirst
				? new AccountPair(firstAccount, secondAccount)
				: new AccountPair(secondAccount, firstAccount);
	}

	private TransactionResponse verifyIdempotentTransfer(
			LedgerTransaction existing,
			UUID sourceId,
			UUID targetId,
			BigDecimal normalizedAmount) {
		boolean matches = existing.getType() == TransactionType.TRANSFER
				&& sourceId.equals(existing.getSourceAccountId())
				&& targetId.equals(existing.getTargetAccountId())
				&& existing.getAmount().compareTo(normalizedAmount) == 0;
		if (!matches) {
			throw new DuplicateIdempotencyKeyException(existing.getIdempotencyKey());
		}
		return TransactionResponse.from(existing);
	}

	private record AccountPair(Account source, Account target) {
	}
}
