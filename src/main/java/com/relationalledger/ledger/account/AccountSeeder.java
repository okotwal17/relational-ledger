package com.relationalledger.ledger.account;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/**
 * Seeds a few demo accounts on startup so the v2 endpoint has rows to lock.
 *
 * <p>{@code CommandLineRunner} is a Spring hook: any bean implementing it has
 * its {@code run(...)} called once, right after the app finishes starting.
 * We only insert an account if it isn't already there, so restarting the app
 * doesn't wipe or duplicate balances.
 */
@Component
@RequiredArgsConstructor
public class AccountSeeder implements CommandLineRunner {

    private final AccountRepository accounts;

    @Override
    public void run(String... args) {
        seed("acct_alice");
        seed("acct_bob");
        seed("acct_carol");
    }

    private void seed(String id) {
        if (!accounts.existsById(id)) {
            accounts.save(Account.builder()
                    .id(id)
                    .balance(new BigDecimal("1000.00"))
                    .build());
        }
    }
}
