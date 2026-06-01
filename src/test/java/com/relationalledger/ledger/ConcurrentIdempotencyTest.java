package com.relationalledger.ledger;

import com.relationalledger.ledger.transaction.CreateTransactionRequest;
import com.relationalledger.ledger.transaction.TransactionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Concurrency integration tests: fire many duplicate POSTs with the SAME
 * idempotency key, all at once, and prove the system never writes more than one
 * transaction — for BOTH strategies (v1 unique-constraint, v2 pessimistic lock).
 *
 * <p>{@code @SpringBootTest(webEnvironment = RANDOM_PORT)} boots the real app on
 * a random port so we can hit it over HTTP like a real client.
 *
 * <p>The disposable PostgreSQL comes from {@link AbstractIntegrationTest}.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class ConcurrentIdempotencyTest extends AbstractIntegrationTest {

    private static final int CONCURRENT_REQUESTS = 50;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private TransactionRepository transactionRepository;

    @Test
    void v1_uniqueConstraint_writesExactlyOneUnderConcurrency() throws Exception {
        runStrategy("v1 (unique constraint)", "/api/v1/transactions");
    }

    @Test
    void v2_pessimisticLock_writesExactlyOneUnderConcurrency() throws Exception {
        runStrategy("v2 (pessimistic lock)", "/api/v2/transactions");
    }

    /**
     * Fires {@link #CONCURRENT_REQUESTS} identical POSTs at {@code path} with one
     * shared idempotency key, then asserts the outcome and prints latency.
     */
    private void runStrategy(String label, String path) throws Exception {
        String idempotencyKey = "concurrency-" + UUID.randomUUID();
        // Accounts acct_alice / acct_bob are seeded on startup; v1 ignores whether
        // they exist, v2 requires them — using real accounts works for both.
        CreateTransactionRequest body =
                new CreateTransactionRequest(new BigDecimal("25.00"), "acct_alice", "acct_bob");

        ExecutorService pool = Executors.newFixedThreadPool(CONCURRENT_REQUESTS);
        CountDownLatch ready = new CountDownLatch(CONCURRENT_REQUESTS); // counts threads parked at the gate
        CountDownLatch fire = new CountDownLatch(1);                    // the starting gun

        List<Future<Integer>> futures = new ArrayList<>();
        for (int i = 0; i < CONCURRENT_REQUESTS; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();   // "I'm ready"
                fire.await();        // wait for the starting gun so all 50 launch together
                return post(path, idempotencyKey, body);
            }));
        }

        ready.await();                       // wait until all 50 threads are parked at fire.await()
        long startNanos = System.nanoTime();
        fire.countDown();                    // release all 50 at the same instant

        int created = 0, conflict = 0, other = 0;
        for (Future<Integer> f : futures) {
            int code = f.get();
            if (code == 201) created++;
            else if (code == 409) conflict++;
            else other++;
        }
        long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000;
        pool.shutdown();

        long rowsInDb = transactionRepository.countByIdempotencyKey(idempotencyKey);

        System.out.printf(
                "%n[%s] %d concurrent duplicate requests -> 201=%d, 409=%d, other=%d | rows in DB=%d | latency=%d ms%n",
                label, CONCURRENT_REQUESTS, created, conflict, other, rowsInDb, elapsedMillis);

        // The whole point: exactly one transaction exists, one request created it,
        // every other request was told 409, and nothing errored out.
        assertThat(rowsInDb).as("rows written for the shared key").isEqualTo(1);
        assertThat(created).as("requests that got 201 Created").isEqualTo(1);
        assertThat(conflict).as("requests that got 409 Conflict").isEqualTo(CONCURRENT_REQUESTS - 1);
        assertThat(other).as("unexpected status codes").isZero();
    }

    private int post(String path, String idempotencyKey, CreateTransactionRequest body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Idempotency-Key", idempotencyKey);
        ResponseEntity<String> response =
                restTemplate.exchange(path, HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
        return response.getStatusCode().value();
    }
}
