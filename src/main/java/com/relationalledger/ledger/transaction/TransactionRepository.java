package com.relationalledger.ledger.transaction;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Data-access layer for {@link Transaction} rows.
 *
 * <p>You write an <em>interface</em> with no body — Spring Data generates the
 * implementation at startup. {@code JpaRepository<Transaction, UUID>} already
 * gives you {@code save}, {@code saveAndFlush}, {@code findById}, {@code findAll},
 * {@code delete}, etc. for the {@code Transaction} entity (whose id type is UUID).
 *
 * <p>The method below is a "derived query": Spring parses the <em>name</em>
 * {@code findByIdempotencyKey} and writes the SQL for you —
 * {@code SELECT * FROM transactions WHERE idempotency_key = ?}. {@link Optional}
 * means "maybe a row, maybe nothing" (no row found → empty, not null).
 */
public interface TransactionRepository extends JpaRepository<Transaction, UUID> {

    Optional<Transaction> findByIdempotencyKey(String idempotencyKey);

    /** Counts rows for a key — used by tests to assert exactly one was written. */
    long countByIdempotencyKey(String idempotencyKey);

    /** Counts rows whose key starts with a prefix — used by the load test to
     *  count exactly how many transactions one run actually wrote. */
    long countByIdempotencyKeyStartingWith(String prefix);
}
