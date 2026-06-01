package com.relationalledger.ledger.transaction;

import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * The idempotency brain. Decides whether a request creates a new transaction
 * or matches one that already exists.
 *
 * <p>{@code @Service} marks this as a Spring-managed bean. {@code @RequiredArgsConstructor}
 * (Lombok) generates a constructor taking the {@code final} fields, and Spring
 * passes the {@link TransactionRepository} into it automatically — that's
 * "dependency injection": you never call {@code new TransactionService(...)} yourself.
 */
@Service
@RequiredArgsConstructor
public class TransactionService {

    private final TransactionRepository repository;

    /**
     * Idempotent create. There is intentionally NO {@code @Transactional} wrapping
     * the whole method — each repository call runs in its own short transaction.
     * That matters for the race path below: when the INSERT is rejected, only
     * <em>that</em> transaction is rolled back, leaving us free to run a fresh
     * SELECT afterward. (One big transaction would be "aborted" by the failed
     * INSERT and refuse any further query until rolled back.)
     */
    public TransactionResult createOrGet(String idempotencyKey, CreateTransactionRequest request) {

        // 1. Fast path: the common case is a client retrying a request we already
        //    completed. A cheap SELECT answers that without provoking an error.
        Optional<Transaction> existing = repository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return TransactionResult.existing(existing.get());
        }

        // 2. Build the new row and attempt to insert it.
        Transaction toSave = Transaction.builder()
                .idempotencyKey(idempotencyKey)
                .amount(request.amount())
                .sourceAccount(request.sourceAccount())
                .destinationAccount(request.destinationAccount())
                .status(TransactionStatus.COMPLETED)
                .build();

        try {
            // saveAndFlush (not save) forces the INSERT to hit Postgres NOW, so a
            // constraint violation is thrown here where we can catch it — rather
            // than later when the transaction commits, outside this try/catch.
            Transaction saved = repository.saveAndFlush(toSave);
            return TransactionResult.created(saved);

        } catch (DataIntegrityViolationException race) {
            // 3. Race condition: between our SELECT in step 1 and this INSERT,
            //    a concurrent request inserted the SAME idempotency_key first.
            //    Postgres's UNIQUE constraint rejected our INSERT — exactly the
            //    guarantee we want. The other request is the "winner"; re-read it
            //    and return it as the existing transaction.
            return repository.findByIdempotencyKey(idempotencyKey)
                    .map(TransactionResult::existing)
                    // If it's somehow not findable, the error wasn't our unique
                    // constraint — rethrow rather than hide a real problem.
                    .orElseThrow(() -> race);
        }
    }
}
