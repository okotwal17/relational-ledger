package com.relationalledger.ledger.transaction;

/**
 * Lifecycle of a transaction.
 *
 * <p>FastAPI analogy: this is just a Python {@code enum.Enum}. We store the
 * name ("PENDING") as text in the DB rather than an integer — see the
 * {@code @Enumerated(EnumType.STRING)} annotation on the entity field.
 */
public enum TransactionStatus {
    PENDING,
    COMPLETED,
    FAILED
}
