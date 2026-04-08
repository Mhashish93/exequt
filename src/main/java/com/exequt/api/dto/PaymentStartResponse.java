package com.exequt.api.dto;

import java.util.UUID;

public record PaymentStartResponse(UUID paymentAttemptId, UUID orderId, String orderStatus) {
}
