package com.relationalledger.ledger.account;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.ResponseStatus;

/**
 * Thrown when a transfer references an account that doesn't exist.
 *
 * <p>{@code @ResponseStatus(NOT_FOUND)} tells Spring: whenever this exception
 * escapes a controller, turn it into an HTTP 404. That keeps the service layer
 * HTTP-free — it just throws a meaningful domain exception, and Spring maps it.
 */
@ResponseStatus(HttpStatus.NOT_FOUND)
public class AccountNotFoundException extends RuntimeException {
    public AccountNotFoundException(String accountId) {
        super("Account not found: " + accountId);
    }
}
