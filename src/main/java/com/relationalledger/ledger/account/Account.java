package com.relationalledger.ledger.account;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A money-holding account. In the pessimistic (v2) flow we lock the row for an
 * account with {@code SELECT ... FOR UPDATE} before touching its balance, so two
 * concurrent transfers involving the same account take turns instead of racing.
 *
 * <p>Unlike {@link com.relationalledger.ledger.transaction.Transaction}, the id
 * here is a "natural key" — a human-meaningful string like {@code "acct_alice"}
 * that <em>we</em> assign, not a generated UUID. So there's no {@code @GeneratedValue}.
 */
@Entity
@Table(name = "accounts")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Account {

    @Id
    private String id;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal balance;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
