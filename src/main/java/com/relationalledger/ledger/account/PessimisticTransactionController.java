package com.relationalledger.ledger.account;

import com.relationalledger.ledger.transaction.CreateTransactionRequest;
import com.relationalledger.ledger.transaction.TransactionResponse;
import com.relationalledger.ledger.transaction.TransactionResult;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * v2 of the transaction endpoint. Same request/response shape as v1, but backed
 * by the pessimistic-locking service. Exposed at a different path so both
 * strategies can run side by side for comparison.
 */
@RestController
@RequestMapping("/api/v2/transactions")
@RequiredArgsConstructor
public class PessimisticTransactionController {

    private final PessimisticTransactionService service;

    @PostMapping
    public ResponseEntity<TransactionResponse> create(
            @RequestHeader("Idempotency-Key") String idempotencyKey,
            @RequestBody CreateTransactionRequest request) {

        TransactionResult result = service.createOrGet(idempotencyKey, request);

        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.CONFLICT;
        return ResponseEntity.status(status)
                .body(TransactionResponse.from(result.transaction()));
    }
}
