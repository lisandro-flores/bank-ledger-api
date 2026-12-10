package com.lisandroflores.bankledger.exception;

public class DuplicateIdempotencyKeyException extends RuntimeException {

	public DuplicateIdempotencyKeyException(String idempotencyKey) {
		super("Idempotency key already used with different request parameters: " + idempotencyKey);
	}
}
