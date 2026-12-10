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
import com.lisandroflores.bankledger.exception.InsufficientFundsException;
import com.lisandroflores.bankledger.exception.InvalidTransferException;
import com.lisandroflores.bankledger.repository.AccountRepository;
import com.lisandroflores.bankledger.repository.LedgerTransactionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

	@Mock
	private AccountRepository accountRepository;

	@Mock
	private LedgerTransactionRepository ledgerTransactionRepository;

	private TransferService transferService;

	@BeforeEach
	void setUp() {
		transferService = new TransferService(accountRepository, ledgerTransactionRepository);
	}

	@Test
	void transfersFundsAndLocksAccountsInCanonicalOrder() {
		Account first = new Account("ACC-A", "Alice", new BigDecimal("500.00"), "MXN");
		Account second = new Account("ACC-B", "Bob", new BigDecimal("100.00"), "MXN");

		// Force sourceId > targetId to verify deterministic canonical lock order
		Account source = first.getId().compareTo(second.getId()) > 0 ? first : second;
		Account target = source == first ? second : first;
		source.credit(new BigDecimal("400.00"));
		BigDecimal initialSourceBalance = source.getBalance();
		BigDecimal initialTargetBalance = target.getBalance();

		TransferRequest request = new TransferRequest(
				"tx-key-001",
				source.getId(),
				target.getId(),
				new BigDecimal("125.50"),
				"Rent payment");

		when(ledgerTransactionRepository.findByIdempotencyKey("tx-key-001")).thenReturn(Optional.empty());
		when(accountRepository.findByIdForUpdate(target.getId())).thenReturn(Optional.of(target));
		when(accountRepository.findByIdForUpdate(source.getId())).thenReturn(Optional.of(source));
		when(ledgerTransactionRepository.save(any(LedgerTransaction.class)))
				.thenAnswer(invocation -> invocation.getArgument(0));

		TransactionResponse response = transferService.transfer(request);

		assertThat(response.type()).isEqualTo(TransactionType.TRANSFER);
		assertThat(response.amount()).isEqualByComparingTo("125.50");
		assertThat(response.sourceAccountId()).isEqualTo(source.getId());
		assertThat(response.targetAccountId()).isEqualTo(target.getId());
		assertThat(source.getBalance()).isEqualByComparingTo(initialSourceBalance.subtract(new BigDecimal("125.50")));
		assertThat(target.getBalance()).isEqualByComparingTo(initialTargetBalance.add(new BigDecimal("125.50")));

		InOrder order = inOrder(accountRepository);
		order.verify(accountRepository).findByIdForUpdate(target.getId());
		order.verify(accountRepository).findByIdForUpdate(source.getId());
	}

	@Test
	void returnsExistingTransactionOnIdempotentReplay() {
		UUID sourceId = UUID.randomUUID();
		UUID targetId = UUID.randomUUID();
		LedgerTransaction existing = LedgerTransaction.transfer(
				"tx-key-replay", sourceId, targetId, new BigDecimal("75.00"), "MXN", "Invoice");

		when(ledgerTransactionRepository.findByIdempotencyKey("tx-key-replay")).thenReturn(Optional.of(existing));

		TransferRequest request = new TransferRequest(
				"tx-key-replay", sourceId, targetId, new BigDecimal("75.00"), "Invoice");

		TransactionResponse response = transferService.transfer(request);

		assertThat(response.id()).isEqualTo(existing.getId());
		verify(accountRepository, never()).findByIdForUpdate(any());
		verify(ledgerTransactionRepository, never()).save(any());
	}

	@Test
	void throwsConflictWhenIdempotencyKeyReusedWithDifferentAmount() {
		UUID sourceId = UUID.randomUUID();
		UUID targetId = UUID.randomUUID();
		LedgerTransaction existing = LedgerTransaction.transfer(
				"tx-key-dup", sourceId, targetId, new BigDecimal("75.00"), "MXN", "Invoice");

		when(ledgerTransactionRepository.findByIdempotencyKey("tx-key-dup")).thenReturn(Optional.of(existing));

		TransferRequest request = new TransferRequest(
				"tx-key-dup", sourceId, targetId, new BigDecimal("99.00"), "Modified");

		assertThatThrownBy(() -> transferService.transfer(request))
				.isInstanceOf(DuplicateIdempotencyKeyException.class);
	}

	@Test
	void rejectsTransferToSameAccount() {
		UUID sameId = UUID.randomUUID();
		TransferRequest request = new TransferRequest(
				"tx-self", sameId, sameId, new BigDecimal("10.00"), "Self");

		assertThatThrownBy(() -> transferService.transfer(request))
				.isInstanceOf(InvalidTransferException.class)
				.hasMessageContaining("must be different");
	}

	@Test
	void rejectsCurrencyMismatch() {
		Account mxnAccount = new Account("ACC-MXN", "Alice", new BigDecimal("300.00"), "MXN");
		Account usdAccount = new Account("ACC-USD", "Bob", new BigDecimal("100.00"), "USD");

		when(ledgerTransactionRepository.findByIdempotencyKey("tx-currency")).thenReturn(Optional.empty());
		when(accountRepository.findByIdForUpdate(mxnAccount.getId())).thenReturn(Optional.of(mxnAccount));
		when(accountRepository.findByIdForUpdate(usdAccount.getId())).thenReturn(Optional.of(usdAccount));

		TransferRequest request = new TransferRequest(
				"tx-currency", mxnAccount.getId(), usdAccount.getId(), new BigDecimal("50.00"), "FX");

		assertThatThrownBy(() -> transferService.transfer(request))
				.isInstanceOf(InvalidTransferException.class)
				.hasMessageContaining("Currency mismatch");
		verify(ledgerTransactionRepository, never()).save(any());
	}

	@Test
	void rejectsInsufficientFundsWithoutSavingLedger() {
		Account source = new Account("ACC-LOW", "Alice", new BigDecimal("20.00"), "MXN");
		Account target = new Account("ACC-DST", "Bob", new BigDecimal("100.00"), "MXN");

		when(ledgerTransactionRepository.findByIdempotencyKey("tx-low")).thenReturn(Optional.empty());
		when(accountRepository.findByIdForUpdate(source.getId())).thenReturn(Optional.of(source));
		when(accountRepository.findByIdForUpdate(target.getId())).thenReturn(Optional.of(target));

		TransferRequest request = new TransferRequest(
				"tx-low", source.getId(), target.getId(), new BigDecimal("50.00"), "Too much");

		assertThatThrownBy(() -> transferService.transfer(request))
				.isInstanceOf(InsufficientFundsException.class);
		verify(ledgerTransactionRepository, never()).save(any());
	}

	@Test
	void throwsNotFoundWhenAccountDoesNotExist() {
		UUID missingId = UUID.randomUUID();
		UUID otherId = UUID.randomUUID();
		UUID firstId = missingId.compareTo(otherId) < 0 ? missingId : otherId;

		when(ledgerTransactionRepository.findByIdempotencyKey("tx-missing")).thenReturn(Optional.empty());
		when(accountRepository.findByIdForUpdate(firstId)).thenReturn(Optional.empty());

		TransferRequest request = new TransferRequest(
				"tx-missing", missingId, otherId, new BigDecimal("10.00"), "Missing");

		assertThatThrownBy(() -> transferService.transfer(request))
				.isInstanceOf(AccountNotFoundException.class);
	}
}
