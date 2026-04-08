package com.exequt.domain.exception;

import java.util.UUID;

public class PaymentAttemptNotFoundException extends RuntimeException {

    public PaymentAttemptNotFoundException(UUID attemptId) {
        super("Payment attempt not found: " + attemptId);
    }
}
