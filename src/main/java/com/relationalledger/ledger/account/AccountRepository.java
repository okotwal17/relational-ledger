package com.relationalledger.ledger.account;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface AccountRepository extends JpaRepository<Account, String> {

    /**
     * Loads an account AND takes a pessimistic write lock on its row.
     *
     * <p>{@code @Lock(PESSIMISTIC_WRITE)} is what turns the plain {@code SELECT}
     * below into a row-locking select. On PostgreSQL, Hibernate 6 renders this
     * as:
     * <pre>SELECT ... FROM accounts WHERE id = ? FOR NO KEY UPDATE</pre>
     * (a deliberately lighter variant of {@code FOR UPDATE} — it still blocks
     * other writers/lockers of this row, which is all we need, but doesn't lock
     * the row against foreign-key references). Either way, any other transaction
     * that tries to write-lock the same row must WAIT until this transaction
     * commits or rolls back. That waiting is the whole point: it serializes
     * access so two transfers can't read-modify-write the same balance at once.
     *
     * <p>(If you ever need the literal {@code FOR UPDATE} keyword instead, use a
     * native query: {@code @Query(value = "SELECT * FROM accounts WHERE id = :id FOR UPDATE", nativeQuery = true)}.)
     *
     * <p>The lock lives only for the duration of the surrounding database
     * transaction — which is why the service method that calls this MUST be
     * {@code @Transactional} (otherwise the lock would be released immediately
     * and protect nothing).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Account a where a.id = :id")
    Optional<Account> findByIdForUpdate(@Param("id") String id);
}
