package com.relationalledger.ledger.account;

import com.relationalledger.ledger.transaction.CreateTransactionRequest;
import com.relationalledger.ledger.transaction.Transaction;
import com.relationalledger.ledger.transaction.TransactionRepository;
import com.relationalledger.ledger.transaction.TransactionResult;
import com.relationalledger.ledger.transaction.TransactionStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Pessimistic (v2) implementation: prevents races by LOCKING the involved
 * account rows up front, so concurrent transfers take turns. This is the
 * alternative to v1's "try the insert and react to the unique-constraint error".
 */
@Service
@RequiredArgsConstructor
public class PessimisticTransactionService {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;

    /**
     * {@code @Transactional} makes the whole method one database transaction.
     * That matters: the {@code FOR UPDATE} locks we take below are held until
     * this method returns (commit) or throws (rollback). Without it, each
     * query would be its own transaction and the locks would vanish instantly.
     */
    @Transactional
    public TransactionResult createOrGet(String idempotencyKey, CreateTransactionRequest request) {

        // 1. Lock BOTH accounts before doing anything.
        //    Deadlock avoidance: if request A transfers alice->bob while request B
        //    transfers bob->alice, and each locked "its source first", A could hold
        //    alice waiting for bob while B holds bob waiting for alice — a deadlock.
        //    We avoid it by always locking in the SAME global order (sorted by id),
        //    regardless of which is source vs destination.
        String src = request.sourceAccount();
        String dst = request.destinationAccount();
        String firstId = src.compareTo(dst) <= 0 ? src : dst;
        String secondId = src.compareTo(dst) <= 0 ? dst : src;

        Account first = lockOrThrow(firstId);
        Account second = lockOrThrow(secondId);

        // Re-identify which locked row is the source and which is the destination.
        Account source = src.equals(firstId) ? first : second;
        Account destination = dst.equals(firstId) ? first : second;

        // 2. Idempotency check — safe now, because we hold the account locks, so no
        //    concurrent request for these accounts can be inserting at the same time.
        //    A repeat of an already-processed key returns the original WITHOUT moving
        //    money again.
        Optional<Transaction> existing = transactionRepository.findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            return TransactionResult.existing(existing.get());
        }

        // 3. Funds check.
        if (source.getBalance().compareTo(request.amount()) < 0) {
            throw new InsufficientFundsException(source.getId());
        }

        // 4. Move the money. These are MANAGED entities (loaded inside the
        //    transaction), so we don't call save() on them — Hibernate's "dirty
        //    checking" notices the changed balances and issues UPDATE statements
        //    automatically when the transaction commits.
        source.setBalance(source.getBalance().subtract(request.amount()));
        destination.setBalance(destination.getBalance().add(request.amount()));

        // 5. Record the transaction (a brand-new entity DOES need save()).
        Transaction tx = Transaction.builder()
                .idempotencyKey(idempotencyKey)
                .amount(request.amount())
                .sourceAccount(src)
                .destinationAccount(dst)
                .status(TransactionStatus.COMPLETED)
                .build();
        Transaction saved = transactionRepository.save(tx);

        return TransactionResult.created(saved);
        // On return, the transaction commits: balance UPDATEs + the INSERT are
        // flushed together, and the account locks are released.
    }

    private Account lockOrThrow(String accountId) {
        return accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new AccountNotFoundException(accountId));
    }
}
