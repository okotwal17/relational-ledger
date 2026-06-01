package com.relationalledger.ledger.transaction;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * A money movement between two accounts, keyed by an idempotency key so the
 * same logical request can be retried without double-charging.
 *
 * <p>FastAPI analogy: this whole class is a SQLAlchemy model (a subclass of
 * your declarative {@code Base}). {@code @Entity} ≈ {@code class Transaction(Base)},
 * {@code @Table} ≈ {@code __tablename__}, each {@code @Column} ≈ a
 * {@code Column(...)} attribute. Lombok's {@code @Getter}/{@code @Setter} mean we
 * don't hand-write accessors (Java has no public attributes like Python).
 */
@Entity
@Table(
        name = "transactions",
        // Declares the unique constraint at the DATABASE level (not just in app code).
        // In the generated DDL this becomes:  CONSTRAINT uk_transactions_idempotency_key UNIQUE (idempotency_key)
        // SQLAlchemy equivalent: UniqueConstraint("idempotency_key", name="uk_...") in __table_args__.
        uniqueConstraints = @UniqueConstraint(
                name = "uk_transactions_idempotency_key",
                columnNames = "idempotency_key"
        )
)
@Getter
@Setter
@NoArgsConstructor   // JPA requires a no-arg constructor to instantiate rows it reads back
@AllArgsConstructor
@Builder
public class Transaction {

    /**
     * Primary key. {@code GenerationType.UUID} tells Hibernate to generate a
     * random UUID in the app before insert (≈ {@code default=uuid.uuid4} in SQLAlchemy).
     */
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(updatable = false, nullable = false)
    private UUID id;

    /**
     * The client-supplied dedupe key. {@code nullable = false} ≈ {@code NOT NULL}.
     * Uniqueness is enforced by the table-level constraint above, not here.
     */
    @Column(name = "idempotency_key", nullable = false)
    private String idempotencyKey;

    /**
     * Money. Always {@link BigDecimal} for currency — never {@code double}/{@code float}
     * (binary floats can't represent 0.10 exactly). precision/scale = NUMERIC(19, 2),
     * i.e. up to 17 digits before the decimal point and 2 after.
     */
    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @Column(name = "source_account", nullable = false)
    private String sourceAccount;

    @Column(name = "destination_account", nullable = false)
    private String destinationAccount;

    /**
     * Stored as text ("PENDING") via {@code EnumType.STRING}. The default,
     * {@code ORDINAL}, would store 0/1/2 — fragile if you ever reorder the enum.
     */
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private TransactionStatus status;

    /**
     * Set once by Hibernate on insert ({@code @CreationTimestamp}) and never updated.
     * {@code Instant} is a UTC point in time → maps to Postgres {@code timestamptz}.
     */
    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
