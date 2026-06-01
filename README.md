# Relational Ledger

**Preventing duplicate payments with the database — no Redis, no queues, just PostgreSQL done right.**

## The problem

When someone taps "Pay" twice, or their phone retries a request after a flaky network, your backend can receive the **same payment request multiple times**. If you're not careful, you charge them twice. This is one of the most common and costly bugs in fintech.

The fix is **idempotency**: the client attaches a unique `Idempotency-Key` to each payment. No matter how many times that exact request arrives, the money should move **exactly once**.

This project implements that guarantee and — the interesting part — does it **two different ways**, then proves both are correct under heavy concurrent load and measures the performance tradeoff between them.

## The two strategies

Both answer the same question — *"how do we make sure 50 simultaneous copies of the same request only create one transaction?"* — with opposite philosophies:

| | **Strategy 1 — Unique Constraint** (`/api/v1`) | **Strategy 2 — Pessimistic Lock** (`/api/v2`) |
|---|---|---|
| Idea | *Optimistic*: let all requests try to insert, and let the database reject the duplicates | *Pessimistic*: lock the account first, so requests take turns and never collide |
| Mechanism | A `UNIQUE` constraint on the idempotency key; the loser's insert is rejected and caught | `SELECT ... FOR UPDATE` row lock held for the whole transaction |
| Best when | Collisions are rare (just handle the occasional reject) | You must read-then-write safely (e.g. moving account balances) |

Strategy 2 also actually **moves money between accounts**, which is the real-world reason to hold a lock.

## Proof it works (and the tradeoff)

An automated test fires **50 identical requests simultaneously** at each endpoint and checks the outcome. Real measured results:

```
Strategy 1 (unique constraint): 1 success, 49 rejected, 1 row in DB, ~32 ms
Strategy 2 (pessimistic lock):  1 success, 49 rejected, 1 row in DB, ~280 ms
```

Both are **100% correct** — exactly one transaction, every duplicate cleanly refused. The latency gap is the lesson: the optimistic approach is ~8× faster because nobody waits, while the locking approach is slower because requests queue up one behind another — the price of its stronger guarantee.

## Tech stack

Java 21 · Spring Boot · Spring Data JPA · PostgreSQL · Docker · JUnit 5 · Testcontainers

## API

`POST /api/v1/transactions` (unique-constraint) and `POST /api/v2/transactions` (pessimistic-lock) — same shape:

```bash
curl -X POST http://localhost:8080/api/v1/transactions \
  -H "Content-Type: application/json" \
  -H "Idempotency-Key: order-12345" \
  -d '{"amount": 49.99, "sourceAccount": "acct_alice", "destinationAccount": "acct_bob"}'
```

- First time a key is seen → **201 Created** with the new transaction
- Any repeat of that key → **409 Conflict** with the original transaction (never a second charge)
- Missing `Idempotency-Key` header → **400**; unknown account (v2) → **404**; insufficient funds (v2) → **422**

## Running it locally

Requires Docker and JDK 21.

```bash
# 1. Set up local credentials (one time)
cp .env.example .env

# 2. Start PostgreSQL
docker compose up -d

# 3. Run the app  (http://localhost:8080)
./mvnw spring-boot:run
```

A few demo accounts (`acct_alice`, `acct_bob`, `acct_carol`, each funded with 1000.00) are created automatically on startup.

## Running the tests

```bash
./mvnw test
```

The tests spin up their own throwaway PostgreSQL via Testcontainers, so they're fully self-contained and never touch your local database. They cover the 50-thread concurrency proof for both strategies plus edge cases (missing headers, distinct keys, idempotent retries, unknown accounts, insufficient funds).
