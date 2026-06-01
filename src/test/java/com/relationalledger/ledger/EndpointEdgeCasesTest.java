package com.relationalledger.ledger;

import com.relationalledger.ledger.account.AccountRepository;
import com.relationalledger.ledger.transaction.CreateTransactionRequest;
import com.relationalledger.ledger.transaction.TransactionRepository;
import com.relationalledger.ledger.transaction.TransactionResponse;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Edge-case / behavior tests for both endpoints (single-threaded, unlike the
 * concurrency suite). Covers headers, distinct keys, idempotent retries, and
 * the v2 validation paths (unknown account, insufficient funds).
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EndpointEdgeCasesTest extends AbstractIntegrationTest {

    private static final String V1 = "/api/v1/transactions";
    private static final String V2 = "/api/v2/transactions";

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private AccountRepository accountRepository;

    // ---------- v1 (unique-constraint strategy) ----------

    @Test
    void v1_missingIdempotencyKeyHeader_returns400() {
        ResponseEntity<String> response = postWithoutKey(V1, transfer("10.00"));
        assertThat(response.getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void v1_differentKeys_createDistinctTransactions() {
        String keyA = newKey();
        String keyB = newKey();

        ResponseEntity<TransactionResponse> a = post(V1, keyA, transfer("10.00"));
        ResponseEntity<TransactionResponse> b = post(V1, keyB, transfer("10.00"));

        assertThat(a.getStatusCode().value()).isEqualTo(201);
        assertThat(b.getStatusCode().value()).isEqualTo(201);
        assertThat(a.getBody().id()).isNotEqualTo(b.getBody().id());
        assertThat(transactionRepository.countByIdempotencyKey(keyA)).isEqualTo(1);
        assertThat(transactionRepository.countByIdempotencyKey(keyB)).isEqualTo(1);
    }

    @Test
    void v1_retrySameKey_returns409WithTheOriginalTransaction() {
        String key = newKey();

        ResponseEntity<TransactionResponse> first = post(V1, key, transfer("10.00"));
        ResponseEntity<TransactionResponse> retry = post(V1, key, transfer("10.00"));

        assertThat(first.getStatusCode().value()).isEqualTo(201);
        assertThat(retry.getStatusCode().value()).isEqualTo(409);
        // The 409 echoes the ORIGINAL transaction, not a new one.
        assertThat(retry.getBody().id()).isEqualTo(first.getBody().id());
        assertThat(transactionRepository.countByIdempotencyKey(key)).isEqualTo(1);
    }

    // ---------- v2 (pessimistic-lock strategy) ----------

    @Test
    void v2_missingIdempotencyKeyHeader_returns400() {
        ResponseEntity<String> response = postWithoutKey(V2, transfer("10.00"));
        assertThat(response.getStatusCode().value()).isEqualTo(400);
    }

    @Test
    void v2_unknownSourceAccount_returns404() {
        CreateTransactionRequest body =
                new CreateTransactionRequest(new BigDecimal("10.00"), "acct_does_not_exist", "acct_bob");
        ResponseEntity<String> response = postRaw(V2, newKey(), body);
        assertThat(response.getStatusCode().value()).isEqualTo(404);
    }

    @Test
    void v2_insufficientFunds_returns422() {
        // Far more than any seeded balance, so this fails regardless of test order.
        CreateTransactionRequest body =
                new CreateTransactionRequest(new BigDecimal("100000000.00"), "acct_alice", "acct_bob");
        ResponseEntity<String> response = postRaw(V2, newKey(), body);
        assertThat(response.getStatusCode().value()).isEqualTo(422);
    }

    @Test
    void v2_idempotentRetry_doesNotDoubleDebit() {
        String key = newKey();
        BigDecimal amount = new BigDecimal("30.00");
        BigDecimal before = balanceOf("acct_alice");

        ResponseEntity<TransactionResponse> first = post(V2, key, transferTo("acct_alice", "acct_carol", amount));
        ResponseEntity<TransactionResponse> retry = post(V2, key, transferTo("acct_alice", "acct_carol", amount));

        assertThat(first.getStatusCode().value()).isEqualTo(201);
        assertThat(retry.getStatusCode().value()).isEqualTo(409);

        BigDecimal after = balanceOf("acct_alice");
        // Debited exactly once, despite two identical requests.
        assertThat(before.subtract(after)).isEqualByComparingTo(amount);
    }

    // ---------- helpers ----------

    private String newKey() {
        return "edge-" + UUID.randomUUID();
    }

    private CreateTransactionRequest transfer(String amount) {
        return new CreateTransactionRequest(new BigDecimal(amount), "acct_alice", "acct_bob");
    }

    private CreateTransactionRequest transferTo(String src, String dst, BigDecimal amount) {
        return new CreateTransactionRequest(amount, src, dst);
    }

    private BigDecimal balanceOf(String accountId) {
        return accountRepository.findById(accountId).orElseThrow().getBalance();
    }

    private ResponseEntity<TransactionResponse> post(String path, String key, CreateTransactionRequest body) {
        return restTemplate.exchange(path, HttpMethod.POST, entity(body, key), TransactionResponse.class);
    }

    private ResponseEntity<String> postRaw(String path, String key, CreateTransactionRequest body) {
        return restTemplate.exchange(path, HttpMethod.POST, entity(body, key), String.class);
    }

    private ResponseEntity<String> postWithoutKey(String path, CreateTransactionRequest body) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        return restTemplate.exchange(path, HttpMethod.POST, new HttpEntity<>(body, headers), String.class);
    }

    private HttpEntity<CreateTransactionRequest> entity(CreateTransactionRequest body, String key) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("Idempotency-Key", key);
        return new HttpEntity<>(body, headers);
    }
}
