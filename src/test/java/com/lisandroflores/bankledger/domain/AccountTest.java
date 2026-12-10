package com.lisandroflores.bankledger.domain;

import java.math.BigDecimal;

import com.lisandroflores.bankledger.exception.InsufficientFundsException;
import com.lisandroflores.bankledger.exception.InvalidTransferException;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AccountTest {

	@Test
	void createsActiveAccountWithNormalizedBalanceAndUppercaseCurrency() {
		Account account = new Account("ACC-1001", "Lisandro Flores", new BigDecimal("150.5"), "mxn");

		assertThat(account.getId()).isNotNull();
		assertThat(account.getBalance()).isEqualByComparingTo("150.50");
		assertThat(account.getCurrency()).isEqualTo("MXN");
		assertThat(account.getStatus()).isEqualTo(AccountStatus.ACTIVE);
	}

	@Test
	void normalizesNullBalanceToZero() {
		Account account = new Account("ACC-1002", "Maria Lopez", null, "USD");
		assertThat(account.getBalance()).isEqualByComparingTo("0.00");
	}

	@Test
	void creditsAndDebitsBalanceAccurately() {
		Account account = new Account("ACC-1003", "Carlos Ruiz", new BigDecimal("100.00"), "MXN");

		account.credit(new BigDecimal("49.95"));
		assertThat(account.getBalance()).isEqualByComparingTo("149.95");

		account.debit(new BigDecimal("25.45"));
		assertThat(account.getBalance()).isEqualByComparingTo("124.50");
	}

	@Test
	void throwsInsufficientFundsWhenDebitExceedsBalance() {
		Account account = new Account("ACC-1004", "Ana Diaz", new BigDecimal("50.00"), "MXN");

		assertThatThrownBy(() -> account.debit(new BigDecimal("50.01")))
				.isInstanceOf(InsufficientFundsException.class)
				.hasMessageContaining("Insufficient funds");
		assertThat(account.getBalance()).isEqualByComparingTo("50.00");
	}

	@Test
	void rejectsNonPositiveAmountsOnDebitAndCredit() {
		Account account = new Account("ACC-1005", "Luis Perez", new BigDecimal("100.00"), "MXN");

		assertThatThrownBy(() -> account.debit(BigDecimal.ZERO))
				.isInstanceOf(InvalidTransferException.class);
		assertThatThrownBy(() -> account.credit(new BigDecimal("-10.00")))
				.isInstanceOf(InvalidTransferException.class);
	}

	@Test
	void blocksOperationsWhileFrozenAndAllowsAfterReactivation() {
		Account account = new Account("ACC-1006", "Sofia Gomez", new BigDecimal("200.00"), "MXN");
		account.freeze();

		assertThat(account.getStatus()).isEqualTo(AccountStatus.FROZEN);
		assertThatThrownBy(() -> account.debit(new BigDecimal("10.00")))
				.isInstanceOf(InvalidTransferException.class)
				.hasMessageContaining("not active");
		assertThatThrownBy(() -> account.credit(new BigDecimal("10.00")))
				.isInstanceOf(InvalidTransferException.class);

		account.activate();
		account.credit(new BigDecimal("10.00"));
		assertThat(account.getBalance()).isEqualByComparingTo("210.00");
	}
}
