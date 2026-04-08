package com.exequt.api.controller;

import com.exequt.infrastructure.mock.MockPaymentProvider;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

/**
 * Dev-only endpoints that trigger mock payment outcomes.
 * In a production deployment these would be disabled or protected.
 */
@RestController
@RequestMapping("/internal/mock/payments")
public class MockPaymentController {

    private final MockPaymentProvider mockPaymentProvider;

    public MockPaymentController(MockPaymentProvider mockPaymentProvider) {
        this.mockPaymentProvider = mockPaymentProvider;
    }

    @PostMapping("/{attemptId}/confirm")
    public ResponseEntity<Void> confirmPayment(@PathVariable UUID attemptId) {
        mockPaymentProvider.simulateWebhook(attemptId, "CONFIRMED");
        return ResponseEntity.ok().build();
    }

    @PostMapping("/{attemptId}/fail")
    public ResponseEntity<Void> failPayment(@PathVariable UUID attemptId) {
        mockPaymentProvider.simulateWebhook(attemptId, "FAILED");
        return ResponseEntity.ok().build();
    }
}
