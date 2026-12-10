package com.lisandroflores.bankledger.controller;

import com.lisandroflores.bankledger.dto.TransactionResponse;
import com.lisandroflores.bankledger.dto.TransferRequest;
import com.lisandroflores.bankledger.service.TransferService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/transfers")
public class TransferController {

	private final TransferService transferService;

	public TransferController(TransferService transferService) {
		this.transferService = transferService;
	}

	@PostMapping
	public ResponseEntity<TransactionResponse> transfer(@Valid @RequestBody TransferRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED).body(transferService.transfer(request));
	}
}
