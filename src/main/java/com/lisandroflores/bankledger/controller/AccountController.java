package com.lisandroflores.bankledger.controller;

import java.util.UUID;

import com.lisandroflores.bankledger.dto.AccountResponse;
import com.lisandroflores.bankledger.dto.CreateAccountRequest;
import com.lisandroflores.bankledger.dto.DepositRequest;
import com.lisandroflores.bankledger.dto.TransactionResponse;
import com.lisandroflores.bankledger.service.AccountService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/accounts")
public class AccountController {

	private final AccountService accountService;

	public AccountController(AccountService accountService) {
		this.accountService = accountService;
	}

	@PostMapping
	public ResponseEntity<AccountResponse> createAccount(@Valid @RequestBody CreateAccountRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(accountService.createAccount(request));
	}

	@GetMapping
	public ResponseEntity<Page<AccountResponse>> listAccounts(@PageableDefault(size = 20) Pageable pageable) {
		return ResponseEntity.ok(accountService.listAccounts(pageable));
	}

	@GetMapping("/{accountId}")
	public ResponseEntity<AccountResponse> getAccount(@PathVariable UUID accountId) {
		return ResponseEntity.ok(accountService.getAccount(accountId));
	}

	@PostMapping("/{accountId}/deposits")
	public ResponseEntity<TransactionResponse> deposit(
			@PathVariable UUID accountId,
			@Valid @RequestBody DepositRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(accountService.deposit(accountId, request));
	}

	@GetMapping("/{accountId}/transactions")
	public ResponseEntity<Page<TransactionResponse>> getAccountTransactions(
			@PathVariable UUID accountId,
			@PageableDefault(size = 20) Pageable pageable) {
		return ResponseEntity.ok(accountService.getAccountTransactions(accountId, pageable));
	}

	@PatchMapping("/{accountId}/freeze")
	public ResponseEntity<AccountResponse> freezeAccount(@PathVariable UUID accountId) {
		return ResponseEntity.ok(accountService.freezeAccount(accountId));
	}
}
