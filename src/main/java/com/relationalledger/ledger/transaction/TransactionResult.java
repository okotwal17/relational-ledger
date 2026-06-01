package com.relationalledger.ledger.transaction;

/**
 * What the service hands back to the controller: the transaction plus whether
 * it was freshly created (→ HTTP 201) or already existed (→ HTTP 409).
 *
 * <p>This keeps the service free of any HTTP knowledge — it reports a fact
 * ("created" vs "existing") and lets the controller translate that into a
 * status code.
 */
public record TransactionResult(Transaction transaction, boolean created) {

    public static TransactionResult created(Transaction transaction) {
        return new TransactionResult(transaction, true);
    }

    public static TransactionResult existing(Transaction transaction) {
        return new TransactionResult(transaction, false);
    }
}
