package com.relationalledger.ledger.account;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Thrown when the source account doesn't have enough balance for a transfer.
 * Maps to HTTP 422 Unprocessable Entity (the request was well-formed, but the
 * money isn't there).
 */
@ResponseStatus(HttpStatus.UNPROCESSABLE_ENTITY)
public class InsufficientFundsException extends RuntimeException {
    public InsufficientFundsException(String accountId) {
        super("Insufficient funds in account: " + accountId);
    }
}
