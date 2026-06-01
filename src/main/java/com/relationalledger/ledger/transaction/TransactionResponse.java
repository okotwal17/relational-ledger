package com.relationalledger.ledger.transaction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * The JSON we send back to the client.
 *
 * <p>We deliberately return this instead of the {@link Transaction} entity
 * directly, so the database object and the public API shape can evolve
 * independently (and we never accidentally expose internal fields).
 *
 * <p>{@code from(...)} is a factory that copies an entity into a response.
 */
public record TransactionResponse(
        UUID id,
        String idempotencyKey,
        BigDecimal amount,
        String sourceAccount,
        String destinationAccount,
        TransactionStatus status,
        Instant createdAt
) {
    public static TransactionResponse from(Transaction t) {
        return new TransactionResponse(
                t.getId(),
                t.getIdempotencyKey(),
                t.getAmount(),
                t.getSourceAccount(),
                t.getDestinationAccount(),
                t.getStatus(),
                t.getCreatedAt()
        );
    }
}
