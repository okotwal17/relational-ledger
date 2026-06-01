package com.relationalledger.ledger.transaction;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * HTTP entry point. Pure translation between HTTP and the service — no business
 * logic lives here.
 *
 * <p>{@code @RestController} = this class handles web requests and its return
 * values become the JSON response body (≈ a FastAPI router). {@code @RequestMapping}
 * sets the shared URL prefix for every method in the class.
 */
@RestController
@RequestMapping("/api/v1/transactions")
@RequiredArgsConstructor
public class TransactionController {

    private final TransactionService service;

    /**
     * POST /api/v1/transactions
     *
     * <ul>
     *   <li>{@code @PostMapping} → handle HTTP POST at the class's path
     *       (≈ {@code @app.post("/api/v1/transactions")}).</li>
     *   <li>{@code @RequestHeader("Idempotency-Key")} → pull that header into the
     *       parameter. It's required by default, so a missing header yields an
     *       automatic 400 before this method even runs.</li>
     *   <li>{@code @RequestBody} → deserialize the JSON body into the request record.</li>
     * </ul>
     *
     * Returns 201 Created for a new transaction, or 409 Conflict (with the
     * original transaction) when the idempotency key was already used.
     */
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
