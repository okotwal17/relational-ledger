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
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Load test: drives 10,000 transaction requests through the API — a mix of
 * unique idempotency keys and deliberate duplicate "retries" — and proves the
 * system wrote exactly one row per unique key (zero double-writes), while
 * reporting end-to-end throughput.
 *
 * <p>This is the realistic-scale version of {@link ConcurrentIdempotencyTest}:
 * instead of 50 copies of one key, it's thousands of distinct payments with
 * retries sprinkled throughout, all fired concurrently.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class LoadTest extends AbstractIntegrationTest {

    private static final int TOTAL_REQUESTS = 10_000;
    private static final int UNIQUE_KEYS = 7_000;            // distinct payments
    private static final int DUPLICATES = TOTAL_REQUESTS - UNIQUE_KEYS; // injected retries (3,000)
    private static final int THREADS = 64;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private TransactionRepository transactionRepository;

    @Test
    void processesTenThousandRequests_withZeroDoubleWrites() throws Exception {
        String runPrefix = "load-" + UUID.randomUUID() + "-";

        // 1. Build the workload: every unique key once, plus DUPLICATES extra
        //    copies of randomly chosen keys, then shuffle so retries are
        //    interleaved with (and sometimes race) their originals.
        List<String> keys = new ArrayList<>(TOTAL_REQUESTS);
        for (int i = 0; i < UNIQUE_KEYS; i++) {
            keys.add(runPrefix + i);
        }
        for (int i = 0; i < DUPLICATES; i++) {
            keys.add(runPrefix + (int) (Math.random() * UNIQUE_KEYS));
        }
        Collections.shuffle(keys);

        CreateTransactionRequest body =
                new CreateTransactionRequest(new BigDecimal("10.00"), "acct_alice", "acct_bob");

        // 2. Fire all 10,000 concurrently across a thread pool.
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        AtomicInteger created = new AtomicInteger();
        AtomicInteger conflict = new AtomicInteger();
        AtomicInteger other = new AtomicInteger();

        long startNanos = System.nanoTime();
        List<Future<?>> futures = new ArrayList<>(TOTAL_REQUESTS);
        for (String key : keys) {
            futures.add(pool.submit(() -> {
                int code = post(key, body);
                if (code == 201) created.incrementAndGet();
                else if (code == 409) conflict.incrementAndGet();
                else other.incrementAndGet();
            }));
        }
        for (Future<?> f : futures) {
            f.get();
        }
        long elapsedMillis = (System.nanoTime() - startNanos) / 1_000_000;
        pool.shutdown();

        long rowsWritten = transactionRepository.countByIdempotencyKeyStartingWith(runPrefix);
        double throughput = TOTAL_REQUESTS / (elapsedMillis / 1000.0);

        System.out.printf(
                "%n[LOAD] %,d requests (%,d unique + %,d duplicate retries) | "
                        + "201=%,d 409=%,d other=%,d | rows written=%,d | %d ms | %.0f req/s%n",
                TOTAL_REQUESTS, UNIQUE_KEYS, DUPLICATES,
                created.get(), conflict.get(), other.get(), rowsWritten, elapsedMillis, throughput);

        // 3. The guarantee: one row per unique key — no duplicate ever persisted.
        assertThat(rowsWritten).as("rows written must equal unique keys (zero double-writes)")
                .isEqualTo(UNIQUE_KEYS);
        assertThat(created.get()).as("201s must equal unique keys").isEqualTo(UNIQUE_KEYS);
        assertThat(conflict.get()).as("409s must equal duplicate retries").isEqualTo(DUPLICATES);
        assertThat(other.get()).as("no unexpected responses").isZero();
    }

    private int post(String idempotencyKey, CreateTransactionRequest body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Idempotency-Key", idempotencyKey);
        ResponseEntity<String> response = restTemplate.exchange(
                "/api/v1/transactions", HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
        return response.getStatusCode().value();
    }
}
