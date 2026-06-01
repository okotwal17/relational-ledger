package com.relationalledger.ledger.transaction;

import java.math.BigDecimal;

/**
 * The JSON body a client POSTs to create a transaction.
 *
 * <p>A Java {@code record} is an immutable data carrier — declaring the fields
 * here auto-generates the constructor, accessors, {@code equals}, etc. Spring
 * deserializes the incoming JSON into one of these (like a Pydantic request model,
 * but without validation rules — we can add those later).
 *
 * <p>Note the idempotency key is NOT in the body — it arrives in the
 * {@code Idempotency-Key} HTTP header instead (see the controller).
 */
public record CreateTransactionRequest(
        BigDecimal amount,
        String sourceAccount,
        String destinationAccount
) {
}
