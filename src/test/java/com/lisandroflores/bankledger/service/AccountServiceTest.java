package com.lisandroflores.bankledger.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.lisandroflores.bankledger.domain.Account;
import com.lisandroflores.bankledger.domain.AccountStatus;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

	@Mock
	private AccountRepository accountRepository;

	@Mock
	private LedgerTransactionRepository ledgerTransactionRepository;

	private AccountService accountService;

	@BeforeEach
	void setUp() {
		accountService = new AccountService(accountRepository, ledgerTransactionRepository);
	}

	@Test
	void createsAccountWithTrimmedOwnerAndUppercaseCurrency() {
		when(accountRepository.existsByAccountNumber(anyString())).thenReturn(false);
		when(accountRepository.save(any(Account.class))).thenAnswer(inv -> inv.getArgument(0));

		AccountResponse response = accountService.createAccount(
				new CreateAccountRequest("  Lisandro Flores  ", "mxn", new BigDecimal("250.00")));

		assertThat(response.ownerName()).isEqualTo("Lisandro Flores");
		assertThat(response.currency()).isEqualTo("MXN");
		assertThat(response.balance()).isEqualByComparingTo("250.00");
		assertThat(response.accountNumber()).startsWith("ACC-");
	}

	@Test
	void depositsFundsAndRecordsImmutableLedgerTransaction() {
		Account account = new Account("ACC-DEP", "Alice", new BigDecimal("100.00"), "MXN");
		when(ledgerTransactionRepository.findByIdempotencyKey("dep-1")).thenReturn(Optional.empty());
		when(accountRepository.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
		when(ledgerTransactionRepository.save(any(LedgerTransaction.class))).thenAnswer(inv -> inv.getArgument(0));

		TransactionResponse response = accountService.deposit(
				account.getId(),
				new DepositRequest("dep-1", new BigDecimal("50.25"), "Payroll"));

		assertThat(response.type()).isEqualTo(TransactionType.DEPOSIT);
		assertThat(response.amount()).isEqualByComparingTo("50.25");
		assertThat(account.getBalance()).isEqualByComparingTo("150.25");
	}

	@Test
	void replaysIdempotentDepositAndRejectsMismatchedReuse() {
		UUID accountId = UUID.randomUUID();
		LedgerTransaction existing = LedgerTransaction.deposit(
				"dep-key", accountId, new BigDecimal("40.00"), "MXN", "Cash");

		when(ledgerTransactionRepository.findByIdempotencyKey("dep-key")).thenReturn(Optional.of(existing));

		TransactionResponse replay = accountService.deposit(
				accountId, new DepositRequest("dep-key", new BigDecimal("40.00"), "Cash"));
		assertThat(replay.id()).isEqualTo(existing.getId());
		verify(accountRepository, never()).findByIdForUpdate(any());

		assertThatThrownBy(() -> accountService.deposit(
				accountId, new DepositRequest("dep-key", new BigDecimal("90.00"), "Different")))
				.isInstanceOf(DuplicateIdempotencyKeyException.class);
	}

	@Test
	void throwsNotFoundForUnknownAccountInReadsAndFreeze() {
		UUID missingId = UUID.randomUUID();
		when(accountRepository.findById(missingId)).thenReturn(Optional.empty());
		when(accountRepository.existsById(missingId)).thenReturn(false);
		when(accountRepository.findByIdForUpdate(missingId)).thenReturn(Optional.empty());

		assertThatThrownBy(() -> accountService.getAccount(missingId))
				.isInstanceOf(AccountNotFoundException.class);
		assertThatThrownBy(() -> accountService.getAccountTransactions(missingId, PageRequest.of(0, 10)))
				.isInstanceOf(AccountNotFoundException.class);
		assertThatThrownBy(() -> accountService.freezeAccount(missingId))
				.isInstanceOf(AccountNotFoundException.class);
	}

	@Test
	void listsAccountsAndFreezesActiveAccount() {
		Account account = new Account("ACC-LIST", "Bob", new BigDecimal("10.00"), "USD");
		when(accountRepository.findAll(PageRequest.of(0, 10)))
				.thenReturn(new PageImpl<>(List.of(account)));
		when(accountRepository.findByIdForUpdate(account.getId())).thenReturn(Optional.of(account));
		when(accountRepository.save(account)).thenReturn(account);

		Page<AccountResponse> page = accountService.listAccounts(PageRequest.of(0, 10));
		assertThat(page.getTotalElements()).isEqualTo(1);

		AccountResponse frozen = accountService.freezeAccount(account.getId());
		assertThat(frozen.status()).isEqualTo(AccountStatus.FROZEN);
	}
}
