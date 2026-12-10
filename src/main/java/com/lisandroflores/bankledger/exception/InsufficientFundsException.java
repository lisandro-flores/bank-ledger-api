package com.lisandroflores.bankledger.exception;

public class InsufficientFundsException extends RuntimeException {

	public InsufficientFundsException(String message) {
		super(message);
	}
}
